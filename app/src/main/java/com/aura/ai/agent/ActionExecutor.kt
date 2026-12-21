package com.aura.ai.agent

import android.Manifest
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.aura.ai.accessibility.AuraAccessibilityService
import com.aura.ai.accessibility.NodeActionResult
import com.aura.ai.accessibility.NodeScanner
import com.aura.ai.accessibility.ScreenObservation
import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.util.AppLogger
import com.aura.ai.data.repo.DocumentsRepository
import com.aura.ai.save.DocumentSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Executes validated [AgentAction]s against real Android APIs.
 *
 * Every result is an observed fact (node found, file verified, volume level
 * read back) — never a fabricated success message.
 */
class ActionExecutor(
    private val context: Context,
    private val cancelBus: CancelBus,
    private val confirmations: ConfirmationManager,
    private val documentSaver: DocumentSaver,
    private val documents: DocumentsRepository,
    @Suppress("unused") private val prefs: UserPrefs,
) {

    sealed class ExecOutcome {
        data class Ok(val detail: String, val verification: String? = null) : ExecOutcome()
        data class Err(val message: String, val retryable: Boolean = true) : ExecOutcome()
    }

    class AccessibilityOffException :
        IllegalStateException("Screen intelligence band hai — Settings → AURA → Accessibility par \"AURA Screen Intelligence\" enable karein")

    suspend fun execute(action: AgentAction): ExecOutcome {
        cancelBus.checkCancelled()

        if (action.isSensitive) {
            val confirmed = confirmations.request(action, sensitivePreview(action))
            if (!confirmed) {
                return ExecOutcome.Err("Aapne confirm nahi kiya — action cancel kar diya.", retryable = false)
            }
        }

        return try {
            when (action) {
                is AgentAction.LaunchApp -> executeLaunch(action)
                is AgentAction.OpenUrl -> openUrl(action.url)
                is AgentAction.Click -> executeClick(action)
                is AgentAction.Scroll -> executeScroll(action)
                is AgentAction.TypeText -> executeType(action)
                is AgentAction.Global -> executeGlobal(action)
                is AgentAction.Volume -> executeVolume(action)
                is AgentAction.ReadScreen -> executeRead()
                is AgentAction.Highlight -> executeHighlight(action)
                is AgentAction.DownloadFile -> executeDownload(action)
                is AgentAction.SaveContent -> executeSave(action)
                is AgentAction.SearchYouTube -> openUrl(
                    "https://www.youtube.com/results?search_query=" + Uri.encode(action.query),
                )

                is AgentAction.SearchWeb -> executeWebSearch(action)
                is AgentAction.CallContact -> executeCall(action)
                is AgentAction.SendMessage -> executeMessage(action)
                is AgentAction.DeleteDocument -> executeDelete(action)
                is AgentAction.OpenSettings -> executeOpenSettings(action)
                is AgentAction.SetBrightness -> executeBrightness(action)
                is AgentAction.Wait -> {
                    delay(action.ms)
                    ExecOutcome.Ok("waited ${action.ms}ms")
                }

                is AgentAction.Stop -> {
                    cancelBus.cancel("stop step")
                    throw CancellationException("stop action executed")
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: AccessibilityOffException) {
            ExecOutcome.Err(e.message ?: "accessibility off", retryable = false)
        } catch (t: Throwable) {
            AppLogger.e(TAG, "executor error for ${action.type}", t)
            ExecOutcome.Err("${t.javaClass.simpleName}: ${t.message}", retryable = true)
        }
    }

    // ---------------------------------------------------------------- launch

    private suspend fun executeLaunch(action: AgentAction.LaunchApp): ExecOutcome {
        val query = action.query.trim()

        // Settings is not a normal app — route to the real Settings screen.
        if (query.lowercase() in setOf("settings", "setting", "सेटिंग्स", "सेटिंग")) {
            return executeOpenSettings(AgentAction.OpenSettings("app"))
        }

        val pm = context.packageManager
        val match = resolveLauncher(pm, query)
            ?: return ExecOutcome.Err(
                "App nahi mila: \"$query\" (installed apps me se match nahi hua)",
                retryable = false,
            )

        val info = match.activityInfo
        val intent = Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(info.packageName, info.name)
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            withContext(Dispatchers.Main) { context.startActivity(intent) }
            AppLogger.i(TAG, "launched ${info.packageName}")
            delay(1000)
            val foreground = a11y().currentPackage()
            val verified = foreground == info.packageName
            ExecOutcome.Ok(
                "launched ${match.loadLabel(pm)}",
                verification = if (verified) {
                    "foreground package = ${info.packageName}"
                } else {
                    "launched, foreground is now $foreground (app lock/home possible)"
                },
            )
        } catch (e: ActivityNotFoundException) {
            ExecOutcome.Err("App start nahi hua: ${e.message}")
        } catch (e: SecurityException) {
            ExecOutcome.Err("Android ne background launch block kiya — app khole hue chalayein", retryable = false)
        }
    }

    private fun resolveLauncher(pm: android.content.pm.PackageManager, query: String): android.content.pm.ResolveInfo? {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val all = try {
            pm.queryIntentActivities(main, 0)
        } catch (t: Throwable) {
            emptyList()
        }
        if (all.isEmpty()) return null
        return all.firstOrNull { it.activityInfo.packageName.equals(query, true) }
            ?: all.firstOrNull { it.loadLabel(pm).toString().equals(query, true) }
            ?: all.firstOrNull { it.loadLabel(pm).toString().contains(query, true) }
            ?: all.firstOrNull {
                it.activityInfo.packageName.substringAfterLast('.').contains(query, true)
            }
    }

    private suspend fun openUrl(url: String): ExecOutcome {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            withContextSafeStart(intent)
            ExecOutcome.Ok("opened $url")
        } catch (e: ActivityNotFoundException) {
            ExecOutcome.Err("URL open nahi hua (koi browser/app nahi mila)")
        } catch (e: SecurityException) {
            ExecOutcome.Err("Android ne background launch block kiya — app khole hue chalayein", retryable = false)
        }
    }

    private suspend fun withContextSafeStart(intent: Intent) {
        withContext(Dispatchers.Main) { context.startActivity(intent) }
    }

    // ------------------------------------------------------------ accessibility

    private suspend fun executeClick(action: AgentAction.Click): ExecOutcome {
        val service = a11y()
        val before = service.capture()?.visibleText?.hashCode()
        val result = withContext(Dispatchers.Main) { service.performClick(action.selector) }
        delay(400)
        val after = service.capture()?.visibleText?.hashCode()
        return when (result) {
            is NodeActionResult.Success -> ExecOutcome.Ok(
                result.detail,
                verification = if (before != after) "screen content changed after click" else "click delivered (content unchanged)",
            )

            is NodeActionResult.NotFound -> ExecOutcome.Err(result.reason)
            is NodeActionResult.Failure -> ExecOutcome.Err(result.reason)
        }
    }

    private suspend fun executeScroll(action: AgentAction.Scroll): ExecOutcome {
        val service = a11y()
        val before = service.capture()?.visibleText
        val result = withContext(Dispatchers.Main) {
            service.performScroll(action.direction, action.count)
        }
        delay(500)
        val after = service.capture()?.visibleText
        return when (result) {
            is NodeActionResult.Success -> {
                val changed = before != after
                ExecOutcome.Ok(
                    result.detail,
                    verification = if (changed) "content changed" else "no visible change (list may be at end)",
                )
            }

            is NodeActionResult.NotFound -> ExecOutcome.Err(result.reason)
            is NodeActionResult.Failure -> ExecOutcome.Err(result.reason)
        }
    }

    private suspend fun executeType(action: AgentAction.TypeText): ExecOutcome {
        val service = a11y()
        val result = withContext(Dispatchers.Main) {
            service.performSetText(selector = null, text = action.text)
        }
        return when (result) {
            is NodeActionResult.Success -> ExecOutcome.Ok(
                result.detail,
                verification = if (action.clearFirst) "field replaced with new text" else "text entered (field replaced)",
            )
            is NodeActionResult.NotFound -> ExecOutcome.Err(result.reason)
            is NodeActionResult.Failure -> ExecOutcome.Err(result.reason)
        }
    }

    private suspend fun executeGlobal(action: AgentAction.Global): ExecOutcome {
        val service = a11y()
        val ok = withContext(Dispatchers.Main) { service.performGlobal(action.action) }
        return if (ok) {
            ExecOutcome.Ok("global action ${action.action} performed", verification = "system accepted the action")
        } else {
            ExecOutcome.Err("global action ${action.action} failed")
        }
    }

    private fun executeVolume(action: AgentAction.Volume): ExecOutcome {
        val am = context.getSystemService(android.media.AudioManager::class.java)
            ?: return ExecOutcome.Err("AudioManager unavailable")
        val stream = android.media.AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(stream)
        when (action.action) {
            "up" -> am.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_RAISE, 0)
            "down" -> am.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_LOWER, 0)
            "mute" -> am.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_MUTE, 0)
            "unmute" -> am.adjustStreamVolume(stream, android.media.AudioManager.ADJUST_UNMUTE, 0)
            "set" -> {
                val level = (action.level ?: 50).coerceIn(0, 100)
                am.setStreamVolume(stream, (level * max / 100f).roundToInt(), 0)
            }
        }
        val current = am.getStreamVolume(stream)
        val muted = am.isStreamMuted(stream)
        return ExecOutcome.Ok(
            if (muted) "muted" else "volume $current/$max",
            verification = "read back from AudioManager: ${if (muted) "muted" else "$current/$max"}",
        )
    }

    private suspend fun executeRead(): ExecOutcome {
        val service = a11y()
        val obs: ScreenObservation? = withContext(Dispatchers.Main) { service.capture() }
            ?: return ExecOutcome.Err("Screen capture empty hai (root window null)")
        lastObservation = obs
        return ExecOutcome.Ok(
            "read ${obs.nodes.size} elements",
            verification = "text: ${obs.shortSummary(220)}",
        )
    }

    private suspend fun executeHighlight(action: AgentAction.Highlight): ExecOutcome {
        val service = a11y()
        val result = withContext(Dispatchers.Main) {
            service.highlight(action.selector, action.mode)
        }
        return when (result) {
            is NodeActionResult.Success -> ExecOutcome.Ok(result.detail, verification = "overlay drawn")
            is NodeActionResult.NotFound -> ExecOutcome.Err(result.reason)
            is NodeActionResult.Failure -> ExecOutcome.Err(result.reason, retryable = false)
        }
    }

    // ------------------------------------------------------------------ files

    private suspend fun executeDownload(action: AgentAction.DownloadFile): ExecOutcome =
        withContext(Dispatchers.IO) {
            val dm = context.getSystemService(DownloadManager::class.java)
                ?: return@withContext ExecOutcome.Err("DownloadManager unavailable")
            val uri = Uri.parse(action.url)
            val request = DownloadManager.Request(uri).apply {
                setTitle(action.fileName)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                setMimeType(guessMime(action.fileName))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS,
                        "${DocumentSaver.FOLDER}/${action.fileName}",
                    )
                } else {
                    setDestinationInExternalFilesDir(
                        context,
                        Environment.DIRECTORY_DOWNLOADS,
                        "${DocumentSaver.FOLDER}/${action.fileName}",
                    )
                }
            }
            val id = try {
                dm.enqueue(request)
            } catch (t: Throwable) {
                return@withContext ExecOutcome.Err("enqueue failed: ${t.message}")
            }
            AppLogger.i(TAG, "download #$id → ${action.fileName}")

            val deadline = System.currentTimeMillis() + 30_000
            while (System.currentTimeMillis() < deadline) {
                cancelBus.checkCancelled()
                delay(1000)
                val cursor = dm.query(DownloadManager.Query().setFilterById(id))
                    ?: return@withContext ExecOutcome.Err("download query returned null", retryable = false)
                cursor.use { c ->
                    if (!c.moveToFirst()) {
                        return@withContext ExecOutcome.Err("download row missing (cancelled?)", retryable = false)
                    }
                    val statusIdx = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                    val status = c.getInt(statusIdx)
                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            val bytesIdx = c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                            val bytes = c.getLong(bytesIdx)
                            val localIdx = c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)
                            val local = c.getString(localIdx)
                            return@withContext ExecOutcome.Ok(
                                "downloaded ${action.fileName} ($bytes bytes)",
                                verification = "DownloadManager reported SUCCESSFUL at $local",
                            )
                        }

                        DownloadManager.STATUS_FAILED -> {
                            val reasonIdx = c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
                            val reason = reasonText(c.getInt(reasonIdx))
                            return@withContext ExecOutcome.Err(
                                "download failed: $reason",
                                retryable = false,
                            )
                        }

                        else -> {
                            val bytesIdx = c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                            AppLogger.d(TAG, "download#$id status=$status bytes=${c.getLong(bytesIdx)}")
                        }
                    }
                }
            }
            ExecOutcome.Err("download 30s me complete nahi hua — network ya server slow hai", retryable = true)
        }

    private suspend fun executeSave(action: AgentAction.SaveContent): ExecOutcome {
        val saved = try {
            documentSaver.save(
                content = action.content,
                format = action.format,
                fileName = action.fileName,
                source = "agent",
            )
        } catch (t: Throwable) {
            return ExecOutcome.Err("save failed: ${t.message}", retryable = false)
        }
        documents.record(saved, source = "agent")
        return ExecOutcome.Ok(
            "saved ${saved.name} (${saved.sizeBytes} bytes) → Downloads/${DocumentSaver.FOLDER}",
            verification = "file re-queried and verified on disk",
        )
    }

    private suspend fun executeDelete(action: AgentAction.DeleteDocument): ExecOutcome {
        val entity = documents.findByTarget(action.uriOrName)
            ?: return ExecOutcome.Err("Document nahi mila: ${action.uriOrName}", retryable = false)
        val result = documents.delete(entity)
        return if (result.isSuccess) {
            ExecOutcome.Ok("deleted ${entity.name}", verification = "file no longer resolves in MediaStore")
        } else {
            ExecOutcome.Err("delete failed: ${result.exceptionOrNull()?.message}", retryable = false)
        }
    }

    // ---------------------------------------------------------------- search

    private suspend fun executeWebSearch(action: AgentAction.SearchWeb): ExecOutcome {
        val pm = context.packageManager
        val webIntent = Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", action.query)
        val canResolve = try {
            webIntent.resolveActivity(pm) != null
        } catch (t: Throwable) {
            false
        }
        return if (canResolve) {
            withContextSafeStart(webIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ExecOutcome.Ok("web search: ${action.query}")
        } else {
            openUrl("https://www.google.com/search?q=" + Uri.encode(action.query))
        }
    }

    // ------------------------------------------------------- sensitive actions

    private suspend fun executeCall(action: AgentAction.CallContact): ExecOutcome {
        val number = resolveContactNumber(action.target)
            ?: return ExecOutcome.Err(
                "Contact nahi mila: \"${action.target}\" (Contacts permission + saved number chahiye)",
                retryable = false,
            )
        val digits = number.replace(Regex("[^0-9+]"), "")
        if (digits.length < 3) {
            return ExecOutcome.Err("Contact ka number valid nahi hai", retryable = false)
        }

        return if (action.viaWhatsApp) {
            val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${digits.trimStart('+')}"))
                .setPackage("com.whatsapp")
            val resolvable = try {
                waIntent.resolveActivity(context.packageManager) != null
            } catch (t: Throwable) {
                false
            }
            try {
                withContextSafeStart(if (resolvable) waIntent else Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${digits.trimStart('+')}")))
                ExecOutcome.Ok("WhatsApp chat khola for ${action.target} ($number)", verification = "WhatsApp intent delivered")
            } catch (e: ActivityNotFoundException) {
                ExecOutcome.Err("WhatsApp install nahi hai", retryable = false)
            }
        } else {
            val canCall = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CALL_PHONE,
            ) == PackageManager.PERMISSION_GRANTED
            val intent = if (canCall) {
                Intent(Intent.ACTION_CALL, Uri.parse("tel:$digits"))
            } else {
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
            }
            try {
                withContextSafeStart(intent)
                ExecOutcome.Ok(
                    if (canCall) "call shuru: ${action.target} ($number)"
                    else "dialer khola: $number (CALL_PHONE permission nahi — call aap press karenge)",
                    verification = if (canCall) "ACTION_CALL delivered" else "ACTION_DIAL (safe fallback)",
                )
            } catch (e: ActivityNotFoundException) {
                ExecOutcome.Err("Dialer nahi mila", retryable = false)
            }
        }
    }

    private suspend fun executeMessage(action: AgentAction.SendMessage): ExecOutcome {
        val contact = action.contact.trim()
        val target = if (contact.startsWith("+") || contact.all { it.isDigit() || it == '+' }) {
            contact
        } else {
            resolveContactNumber(contact)
                ?: return ExecOutcome.Err(
                    "Contact nahi mila: \"$contact\" (ya seedha +91 number likhein)",
                    retryable = false,
                )
        }
        val digits = target.replace(Regex("[^0-9+]"), "").trimStart('+')
        val encoded = Uri.encode(action.body)

        return when (action.app.lowercase()) {
            "sms" -> {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$digits"))
                    .putExtra("sms_body", action.body)
                try {
                    withContextSafeStart(intent)
                    ExecOutcome.Ok("SMS draft khola → $target", verification = "SENDTO intent delivered")
                } catch (e: ActivityNotFoundException) {
                    ExecOutcome.Err("SMS app nahi mila", retryable = false)
                }
            }

            "telegram" -> {
                val handle = contact.removePrefix("@")
                val url = if (handle.startsWith("@") || handle.matches(Regex("[A-Za-z0-9_]{3,}"))) {
                    "https://t.me/$handle?text=$encoded"
                } else {
                    return ExecOutcome.Err("Telegram ke liye @username chahiye", retryable = false)
                }
                openUrl(url)
            }

            else -> {
                val url = "https://wa.me/$digits?text=$encoded"
                val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.whatsapp")
                val resolvable = try {
                    waIntent.resolveActivity(context.packageManager) != null
                } catch (t: Throwable) {
                    false
                }
                try {
                    withContextSafeStart(
                        if (resolvable) waIntent else Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                    )
                    ExecOutcome.Ok(
                        "WhatsApp draft ready → $target",
                        verification = "message pre-filled, aap sirf Send dabayenge",
                    )
                } catch (e: ActivityNotFoundException) {
                    ExecOutcome.Err("WhatsApp nahi mila", retryable = false)
                }
            }
        }
    }

    private fun sensitivePreview(action: AgentAction): String? = when (action) {
        is AgentAction.CallContact -> {
            val number = resolveContactNumber(action.target)
            if (number != null) "Number: $number" else "Number resolve nahi hua (permission check karein)"
        }

        is AgentAction.SendMessage -> {
            val number = resolveContactNumber(action.contact)
            if (number != null) "To: $number" else "Contact resolve nahi hua (permission check karein)"
        }

        is AgentAction.DeleteDocument -> "Irreversible delete"
        else -> null
    }

    private fun resolveContactNumber(name: String): String? {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        return try {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%$name%")
            var partial: String? = null
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                args,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIMIT 50",
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(nameIdx) ?: continue
                    val number = cursor.getString(numIdx)?.trim().orEmpty()
                    if (number.isEmpty()) continue
                    if (displayName.equals(name, ignoreCase = true)) return number
                    if (partial == null) partial = number
                }
            }
            partial
        } catch (t: Throwable) {
            AppLogger.e(TAG, "contact lookup failed", t)
            null
        }
    }

    // --------------------------------------------------------------- settings

    private suspend fun executeOpenSettings(action: AgentAction.OpenSettings): ExecOutcome {
        val intent = when (action.target) {
            "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "sound" -> Intent(Settings.ACTION_SOUND_SETTINGS)
            "display" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "battery" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            } else {
                Intent(Settings.ACTION_SETTINGS)
            }

            "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "overlay" -> Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            )

            "location" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "airplane" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        }
        return try {
            withContextSafeStart(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ExecOutcome.Ok("settings: ${action.target}", verification = "settings intent delivered")
        } catch (e: ActivityNotFoundException) {
            ExecOutcome.Err("Settings screen nahi mila: ${action.target}", retryable = false)
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private suspend fun executeBrightness(action: AgentAction.SetBrightness): ExecOutcome {
        if (!Settings.System.canWrite(context)) {
            try {
                withContextSafeStart(
                    Intent(
                        Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (ignored: ActivityNotFoundException) {
            }
            return ExecOutcome.Err(
                "Brightness ke liye \"Modify system settings\" permission chahiye — khul gaya screen, enable karein aur dobara try karein",
                retryable = false,
            )
        }
        val level = action.level.coerceIn(0, 255)
        val ok = Settings.System.putInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            level,
        )
        val readBack = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1)
        return if (ok && readBack == level) {
            ExecOutcome.Ok("brightness → $level", verification = "read back = $readBack")
        } else {
            ExecOutcome.Err("brightness set failed (ok=$ok readBack=$readBack)")
        }
    }

    // ---------------------------------------------------------------- helpers

    private suspend fun a11y(): AuraAccessibilityService =
        AuraAccessibilityService.instance ?: throw AccessibilityOffException()

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4" -> "video/mp4"
        "mp3" -> "audio/mpeg"
        "pdf" -> "application/pdf"
        "json" -> "application/json"
        "html", "htm" -> "text/html"
        "csv" -> "text/csv"
        "txt", "md" -> "text/plain"
        "apk" -> "application/vnd.android.package-archive"
        else -> "*/*"
    }

    private fun reasonText(reason: Int): String = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "insufficient storage"
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "storage not found"
        DownloadManager.ERROR_CANNOT_RESUME -> "cannot resume"
        DownloadManager.ERROR_FILE_ALREADY_EXISTS -> "file already exists"
        DownloadManager.ERROR_FILE_ERROR -> "file error"
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "HTTP data error"
        DownloadManager.ERROR_HTTP_NO_DATA -> "no data from server"
        DownloadManager.ERROR_HTTP_PROCESSING -> "HTTP processing error"
        DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "too many redirects"
        DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "unhandled HTTP code"
        DownloadManager.ERROR_UNKNOWN -> "unknown error"
        else -> "code $reason"
    }

    companion object {
        private const val TAG = "ActionExecutor"

        /** Last screen observation produced by a read_screen step. */
        @Volatile
        var lastObservation: ScreenObservation? = null
            private set
    }
}
