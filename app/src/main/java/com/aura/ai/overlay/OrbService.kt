package com.aura.ai.overlay

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.aura.ai.AuraApp
import com.aura.ai.R
import com.aura.ai.agent.AgentActionReceiver
import com.aura.ai.agent.CancelBus
import com.aura.ai.core.util.AppLogger
import com.aura.ai.di.ServiceLocator
import com.aura.ai.ui.components.EnergyOrb
import com.aura.ai.ui.theme.AuraColors
import com.aura.ai.ui.theme.AuraTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Draggable, expandable floating AI orb.
 *
 * - collapsed: small energy orb (drag anywhere), FLAG_NOT_FOCUSABLE +
 *   FLAG_NOT_TOUCH_MODAL → touches OUTSIDE the visible orb always pass through
 * - expanded: live task status, mic, text command, pause/resume/stop, hide, OFF
 * - foreground service with STOP / PAUSE / RESUME / OPEN notification actions
 */
class OrbService : android.app.Service() {

    private lateinit var windowManager: WindowManager
    private var composeView: AbstractComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var overlayOwner: OverlayLifecycleOwner? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val expanded = MutableStateFlow(false)
    private val hidden = MutableStateFlow(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val specialUseType = when {
                Build.VERSION.SDK_INT >= 34 ->
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                Build.VERSION.SDK_INT >= 29 ->
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                else -> 0
            }
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification("AURA ready"),
                specialUseType,
            )
        } catch (t: Throwable) {
            AppLogger.e(TAG, "startForeground failed", t)
            stopSelf()
            return START_NOT_STICKY
        }
        _running.value = true

        if (composeView == null) {
            scope.launch {
                val settings = ServiceLocator.prefs.current()
                val startX = if (settings.orbX >= 0) settings.orbX else defaultX()
                val startY = if (settings.orbY >= 0) settings.orbY else defaultY()
                mainThread {
                    addOrbView(startX, startY)
                }
            }
        } else if (hidden.value) {
            showOrb()
        }

        observeTaskUpdates()
        return START_NOT_STICKY
    }

    private fun defaultX(): Int {
        val dm = resources.displayMetrics
        return dm.widthPixels - 220
    }

    private fun defaultY(): Int = 260

    // ------------------------------------------------------------- window

    @Suppress("DEPRECATION")
    private fun addOrbView(x: Int, y: Int) {
        if (composeView != null) return
        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        overlayOwner = owner

        val view = object : AbstractComposeView(this) {
            @Composable
            override fun Content() {
                AuraTheme {
                    OrbOverlay(
                        expanded = expanded,
                        hidden = hidden,
                        onToggleExpand = { toggleExpand() },
                        onHide = { hideOrb() },
                        onOff = { shutdownFromUi() },
                        onDrag = { dx, dy -> moveBy(dx, dy) },
                        onDragEnd = { persistPosition() },
                    )
                }
            }
        }
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeViewModelStoreOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }

        try {
            windowManager.addView(view, params)
            composeView = view
            layoutParams = params
            owner.onStart()
            AppLogger.i(TAG, "orb attached at ($x,$y)")
        } catch (t: Throwable) {
            AppLogger.e(TAG, "addView failed", t)
            owner.onDestroy()
            overlayOwner = null
        }
    }

    private fun moveBy(dx: Float, dy: Float) {
        val params = layoutParams ?: return
        val view = composeView ?: return
        params.x += dx.toInt()
        params.y += dy.toInt()
        // keep at least 40px of the orb on screen
        val dm = resources.displayMetrics
        params.x = params.x.coerceIn(-120, dm.widthPixels - 60)
        params.y = params.y.coerceIn(0, dm.heightPixels - 60)
        try {
            windowManager.updateViewLayout(view, params)
        } catch (ignored: Throwable) {
        }
    }

    private fun persistPosition() {
        val params = layoutParams ?: return
        scope.launch { ServiceLocator.prefs.setOrbPosition(params.x, params.y) }
    }

    private fun toggleExpand() {
        val params = layoutParams ?: return
        val view = composeView ?: return
        expanded.value = !expanded.value
        params.flags = if (expanded.value) {
            // focusable so the text command field works; NOT_TOUCH_MODAL keeps
            // the rest of the screen fully interactive.
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        params.width = WindowManager.LayoutParams.WRAP_CONTENT
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
        try {
            windowManager.updateViewLayout(view, params)
        } catch (t: Throwable) {
            AppLogger.w(TAG, "expand failed: ${t.message}")
        }
    }

    private fun hideOrb() {
        val view = composeView ?: return
        try {
            windowManager.removeViewImmediate(view)
        } catch (ignored: Throwable) {
        }
        hidden.value = true
        expanded.value = false
        AppLogger.i(TAG, "orb hidden (notification se wapas la sakte hain)")
    }

    private fun showOrb() {
        val params = layoutParams ?: return
        if (composeView == null) return
        try {
            windowManager.addView(composeView, params)
            hidden.value = false
        } catch (t: Throwable) {
            AppLogger.w(TAG, "show failed: ${t.message}")
        }
    }

    private fun shutdownFromUi() {
        CancelBus.cancel("orb off")
        ServiceLocator.agentEngine.cancel("orb off")
        ServiceLocator.voiceManager.shutdown()
        OrbService.stop(applicationContext)
    }

    // ------------------------------------------------------- notification

    private var lastNotifText: String? = null

    private fun observeTaskUpdates() {
        scope.launch {
            ServiceLocator.agentEngine.current.collect { run ->
                val text = when {
                    run == null -> "AURA ready"
                    else -> "${run.status} · ${run.currentStepIndex?.plus(1) ?: 0}/${run.steps.size} · ${
                        run.steps.firstOrNull { it.status == com.aura.ai.agent.StepStatus.RUNNING }?.label
                            ?: run.instruction.take(30)
                    }"
                }
                if (text != lastNotifText) {
                    lastNotifText = text
                    try {
                        getSystemService(android.app.NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, buildNotification(text))
                    } catch (ignored: Throwable) {
                    }
                }
            }
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 1,
            Intent(this, com.aura.ai.MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getBroadcast(
            this, 2,
            Intent(this, AgentActionReceiver::class.java).setAction(AgentActionReceiver.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val pause = PendingIntent.getBroadcast(
            this, 3,
            Intent(this, AgentActionReceiver::class.java)
                .setAction(if (CancelBus.isPaused) AgentActionReceiver.ACTION_RESUME else AgentActionReceiver.ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val show = PendingIntent.getBroadcast(
            this, 4,
            Intent(this, AgentActionReceiver::class.java).setAction(AgentActionReceiver.ACTION_OPEN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, AuraApp.CHANNEL_ORB)
            .setSmallIcon(R.drawable.ic_stat_aura)
            .setContentTitle("AURA AI")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(null, "STOP", stop).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    null,
                    if (CancelBus.isPaused) "RESUME" else "PAUSE",
                    pause,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(null, "SHOW", show).build(),
            )
            .build()
    }

    override fun onDestroy() {
        _running.value = false
        val view = composeView
        if (view != null) {
            try {
                windowManager.removeViewImmediate(view)
            } catch (ignored: Throwable) {
            }
        }
        overlayOwner?.onDestroy()
        overlayOwner = null
        composeView = null
        layoutParams = null
        scope.cancel()
        AppLogger.i(TAG, "orb service destroyed")
        super.onDestroy()
    }

    private fun mainThread(block: () -> Unit) {
        android.os.Handler(android.os.Looper.getMainLooper()).post(block)
    }

    companion object {
        private const val TAG = "OrbService"
        private const val NOTIFICATION_ID = 4700

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, OrbService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OrbService::class.java))
        }
    }
}

// ---------------------------------------------------------------- overlay UI

@Composable
private fun OrbOverlay(
    expanded: StateFlow<Boolean>,
    hidden: StateFlow<Boolean>,
    onToggleExpand: () -> Unit,
    onHide: () -> Unit,
    onOff: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val isExpanded by expanded.collectAsState()
    val isHidden by hidden.collectAsState()
    if (isHidden) return

    val run by ServiceLocator.agentEngine.current.collectAsState()
    val confirmation by ServiceLocator.confirmationManager.state.collectAsState()
    val amplitude by ServiceLocator.voiceManager.amplitude.collectAsState()
    val listening by ServiceLocator.voiceManager.listening.collectAsState()
    val partial by ServiceLocator.voiceManager.partialText.collectAsState()
    var command by remember { mutableStateOf("") }

    val dragModifier = Modifier.pointerInputDrag(onDrag, onDragEnd)

    if (!isExpanded) {
        Box(
            modifier = dragModifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xCC0C1222))
                .border(1.5.dp, AuraColors.Cyan.copy(alpha = 0.8f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            EnergyOrb(
                size = 52.dp,
                amplitude = if (listening) amplitude else 0f,
                active = run != null || listening,
            )
        }
    } else {
        Column(
            modifier = dragModifier
                .width(300.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xF20A1020))
                .border(1.dp, AuraColors.GlassBorder, RoundedCornerShape(22.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EnergyOrb(size = 30.dp, amplitude = if (listening) amplitude else 0f, active = run != null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "AURA",
                        color = AuraColors.Cyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 2.sp,
                    )
                }
                Row {
                    IconButton(onClick = onToggleExpand, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Minimize, "Collapse", tint = AuraColors.TextSecondary)
                    }
                    IconButton(onClick = onHide, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Close, "Hide", tint = AuraColors.TextSecondary)
                    }
                    IconButton(onClick = onOff, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.PowerSettingsNew, "Off", tint = AuraColors.Danger)
                    }
                }
            }

            // Live task status (real state, no fake progress)
            val statusText = when {
                confirmation != null -> "⚠ Confirmation pending…"
                run == null -> if (listening) "Listening…" else "Ready — command bolen"
                else -> buildString {
                    append(run!!.status.name)
                    val idx = run!!.currentStepIndex
                    if (idx != null) append(" · step ${idx + 1}/${run!!.steps.size}")
                    run!!.steps.getOrNull(idx ?: -1)?.let { append("\n${it.label.take(48)}") }
                }
            }
            Text(
                statusText,
                color = AuraColors.TextPrimary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
            )
            if (run != null && run!!.steps.isNotEmpty()) {
                LinearProgressIndicator(
                    progress = { run!!.progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = AuraColors.Cyan,
                    trackColor = AuraColors.SurfaceHigh,
                )
            }

            if (partial.isNotBlank()) {
                Text(
                    "\"$partial\"",
                    color = AuraColors.PurpleSoft,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                )
            }

            TextField(
                value = command,
                onValueChange = { command = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text("Command likhein…", color = AuraColors.TextMuted, fontSize = 13.sp)
                },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = AuraColors.Surface,
                    unfocusedContainerColor = AuraColors.Surface,
                    focusedIndicatorColor = AuraColors.Cyan,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = AuraColors.Cyan,
                    focusedTextColor = AuraColors.TextPrimary,
                    unfocusedTextColor = AuraColors.TextPrimary,
                ),
                trailingIcon = {
                    IconButton(onClick = {
                        if (command.isNotBlank()) {
                            ServiceLocator.agentEngine.submit(command, source = "orb")
                            command = ""
                        }
                    }) {
                        Icon(Icons.Filled.Send, "Send", tint = AuraColors.Cyan)
                    }
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OrbActionButton(
                    label = if (listening) "Mic ON" else "Mic",
                    active = listening,
                    modifier = Modifier.weight(1f),
                ) {
                    val vm = ServiceLocator.voiceManager
                    if (listening) {
                        vm.continuous = false
                        vm.stopListening()
                    } else {
                        // Continuous session: keeps hearing commands until the
                        // user says Stop/Ruko (or taps Mic OFF).
                        vm.continuous = true
                        vm.startListening()
                    }
                }
                OrbActionButton(
                    label = if (CancelBus.isPaused) "Resume" else "Pause",
                    active = CancelBus.isPaused,
                    modifier = Modifier.weight(1f),
                ) {
                    if (CancelBus.isPaused) ServiceLocator.agentEngine.resume()
                    else ServiceLocator.agentEngine.pause()
                }
                OrbActionButton(
                    label = "Stop",
                    danger = true,
                    modifier = Modifier.weight(1f),
                ) {
                    CancelBus.cancel("orb stop")
                    ServiceLocator.voiceManager.stopSpeaking()
                    ServiceLocator.voiceManager.stopListening()
                }
            }

            confirmation?.let { req ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    com.aura.ai.ui.components.AuraButton(
                        text = "Allow (${req.action.type})",
                        onClick = {
                            ServiceLocator.confirmationManager.respond(req.id, true)
                        },
                        modifier = Modifier.weight(1f),
                        accent = AuraColors.Success,
                    )
                    com.aura.ai.ui.components.AuraButton(
                        text = "Decline",
                        onClick = {
                            ServiceLocator.confirmationManager.respond(req.id, false)
                        },
                        modifier = Modifier.weight(1f),
                        danger = true,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Touch bahar kaam karta rahega",
                    color = AuraColors.TextMuted,
                    fontSize = 10.sp,
                )
                Text(
                    "drag →",
                    color = AuraColors.TextMuted,
                    fontSize = 10.sp,
                )
            }
        }
    }

    LaunchedEffect(isExpanded) {
        AppLogger.d("OrbUI", "expanded=$isExpanded")
    }
}

@Composable
private fun OrbActionButton(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val color = when {
        danger -> AuraColors.Danger
        active -> AuraColors.Purple
        else -> AuraColors.Cyan
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = AuraColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun Modifier.pointerInputDrag(
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
): Modifier = pointerInput(Unit) {
    detectDragGestures(
        onDragEnd = { onDragEnd() },
        onDragCancel = { onDragEnd() },
        onDrag = { change, dragAmount ->
            change.consume()
            onDrag(dragAmount.x, dragAmount.y)
        },
    )
}

// ---------------------------------------------------------------- lifecycle

/** Minimal lifecycle owner hosted by the overlay window. */
class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val controller = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry

    fun onCreate() {
        controller.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onStart() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}
