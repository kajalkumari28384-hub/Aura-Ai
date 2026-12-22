package com.aura.ai.agent

import org.json.JSONObject

/** How an element is addressed on the current screen. */
private fun JSONObject.optStringOrNull(name: String): String? =
    if (has(name) && !isNull(name)) optString(name) else null

data class Selector(
    val text: String? = null,
    val textContains: String? = null,
    val desc: String? = null,
    val viewId: String? = null,
    val className: String? = null,
    val index: Int? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        text?.let { put("text", it) }
        textContains?.let { put("textContains", it) }
        desc?.let { put("desc", it) }
        viewId?.let { put("id", it) }
        className?.let { put("className", it) }
        index?.let { put("index", it) }
    }

    fun describe(): String = buildList {
        text?.let { add("text=\"$it\"") }
        textContains?.let { add("textContains=\"$it\"") }
        desc?.let { add("desc=\"$it\"") }
        viewId?.let { add("id=\"$it\"") }
        className?.let { add("class=\"$it\"") }
        index?.let { add("index=$it") }
    }.joinToString(", ")

    companion object {
        fun fromJson(obj: JSONObject): Selector = Selector(
            text = obj.optStringOrNull("text"),
            textContains = obj.optStringOrNull("textContains"),
            desc = obj.optStringOrNull("desc"),
            viewId = obj.optStringOrNull("id"),
            className = obj.optStringOrNull("className"),
            index = if (obj.has("index")) obj.optInt("index") else null,
        )
    }
}

/**
 * The complete, closed set of actions AURA can perform.
 * Anything not in this set is rejected before it can reach the executor.
 */
sealed class AgentAction {

    abstract val type: String
    abstract fun toJson(): JSONObject

    /** Short human label used in the live task monitor. */
    abstract fun label(): String

    data class LaunchApp(val query: String) : AgentAction() {
        override val type = "launch_app"
        override fun toJson() = json("query" to query)
        override fun label() = "Launch app: $query"
    }

    data class OpenUrl(val url: String) : AgentAction() {
        override val type = "open_url"
        override fun toJson() = json("url" to url)
        override fun label() = "Open $url"
    }

    data class Click(val selector: Selector) : AgentAction() {
        override val type = "click"
        override fun toJson() = JSONObject().put("type", type).put("selector", selector.toJson())
        override fun label() = "Click [${selector.describe()}]"
    }

    data class Scroll(val direction: String, val count: Int) : AgentAction() {
        override val type = "scroll"
        override fun toJson() = json("direction" to direction, "count" to count)
        override fun label() = "Scroll $direction ×$count"
    }

    data class TypeText(val text: String, val clearFirst: Boolean) : AgentAction() {
        override val type = "type_text"
        override fun toJson() = json("text" to text, "clear" to clearFirst)
        override fun label() = "Type \"${text.take(40)}\""
    }

    data class Global(val action: String) : AgentAction() {
        override val type = "global"
        override fun toJson() = json("action" to action)
        override fun label() = "System: $action"
    }

    data class Volume(val action: String, val level: Int? = null) : AgentAction() {
        override val type = "volume"
        override fun toJson() = json("action" to action, "level" to (level ?: -1))
        override fun label() = if (level != null) "Volume → $level%" else "Volume $action"
    }

    data class ReadScreen(val focus: String? = null) : AgentAction() {
        override val type = "read_screen"
        override fun toJson() = json("focus" to (focus ?: ""))
        override fun label() = "Read screen"
    }

    data class Highlight(val selector: Selector?, val mode: String) : AgentAction() {
        override val type = "highlight"
        override fun toJson() = JSONObject().apply {
            put("type", type)
            put("mode", mode)
            selector?.let { put("selector", it.toJson()) } ?: put("selector", JSONObject.NULL)
        }
        override fun label() = "Highlight (${selector?.describe() ?: "all visible"})"
    }

    data class DownloadFile(val url: String, val fileName: String) : AgentAction() {
        override val type = "download_file"
        override fun toJson() = json("url" to url, "file_name" to fileName)
        override fun label() = "Download $fileName"
    }

    data class SaveContent(val content: String, val format: String, val fileName: String? = null) :
        AgentAction() {
        override val type = "save_content"
        override fun toJson() = json("content" to content, "format" to format, "file_name" to (fileName ?: ""))
        override fun label() = "Save as .$format (${content.length} chars)"
    }

    data class SearchYouTube(val query: String) : AgentAction() {
        override val type = "search_youtube"
        override fun toJson() = json("query" to query)
        override fun label() = "YouTube search: $query"
    }

    data class SearchWeb(val query: String) : AgentAction() {
        override val type = "search_web"
        override fun toJson() = json("query" to query)
        override fun label() = "Web search: $query"
    }

    /** Sensitive — always requires explicit user confirmation. */
    data class CallContact(val target: String, val viaWhatsApp: Boolean) : AgentAction() {
        override val type = "call_contact"
        override fun toJson() = json("target" to target, "via_whatsapp" to viaWhatsApp)
        override fun label() = if (viaWhatsApp) "WhatsApp: $target" else "Call: $target"
    }

    /** Sensitive — always requires explicit user confirmation. */
    data class SendMessage(val app: String, val contact: String, val body: String) : AgentAction() {
        override val type = "send_message"
        override fun toJson() = json("app" to app, "contact" to contact, "body" to body)
        override fun label() = "Message ${contact.take(30)}: \"${body.take(40)}\""
    }

    /** Sensitive — always requires explicit user confirmation. */
    data class DeleteDocument(val uriOrName: String) : AgentAction() {
        override val type = "delete_document"
        override fun toJson() = json("target" to uriOrName)
        override fun label() = "Delete $uriOrName"
    }

    data class OpenSettings(val target: String) : AgentAction() {
        override val type = "open_settings"
        override fun toJson() = json("target" to target)
        override fun label() = "Settings: $target"
    }

    data class SetBrightness(val level: Int) : AgentAction() {
        override val type = "set_brightness"
        override fun toJson() = json("level" to level)
        override fun label() = "Brightness → $level"
    }

    data class Wait(val ms: Long) : AgentAction() {
        override val type = "wait"
        override fun toJson() = json("ms" to ms)
        override fun label() = "Wait ${ms}ms"
    }

    data object Stop : AgentAction() {
        override val type = "stop"
        override fun toJson() = JSONObject().put("type", type)
        override fun label() = "Stop agent"
    }

    /** Actions that can never run without an explicit confirmation from the user. */
    val isSensitive: Boolean
        get() = this is CallContact || this is SendMessage || this is DeleteDocument

    protected fun json(vararg pairs: Pair<String, Any?>): JSONObject =
        JSONObject().apply {
            put("type", type)
            pairs.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
        }

    companion object {

        val ACTION_TYPES: Set<String> = setOf(
            "launch_app", "open_url", "click", "scroll", "type_text", "global",
            "volume", "read_screen", "highlight", "download_file", "save_content",
            "search_youtube", "search_web", "call_contact", "send_message",
            "delete_document", "open_settings", "set_brightness", "wait", "stop",
        )

        val SENSITIVE_TYPES: Set<String> = setOf("call_contact", "send_message", "delete_document")

        /** JSON schema handed to the LLM so it only ever emits valid actions. */
        val SCHEMA_JSON: String = """
            {"reply": "<short natural summary spoken/sent to the user>",
             "steps": [
               {"type": "launch_app", "query": "youtube"},
               {"type": "search_youtube", "query": "song name"},
               {"type": "click", "selector": {"textContains": "Play"}},
               {"type": "scroll", "direction": "down", "count": 1},
               {"type": "type_text", "text": "hello", "clear": false},
               {"type": "global", "action": "back|home|recents"},
               {"type": "volume", "action": "up|down|mute|unmute|set", "level": 50},
               {"type": "read_screen"},
               {"type": "highlight", "mode": "guide|highlight", "selector": {"textContains": "Settings"}},
               {"type": "open_url", "url": "https://example.com"},
               {"type": "download_file", "url": "https://example.com/img.jpg", "file_name": "img.jpg"},
               {"type": "save_content", "content": "...", "format": "txt|md|json|html|csv|pdf", "file_name": "note"},
               {"type": "search_web", "query": "anything"},
               {"type": "call_contact", "target": "Mother", "via_whatsapp": true},
               {"type": "send_message", "app": "whatsapp", "contact": "Mother", "body": "hi"},
               {"type": "open_settings", "target": "wifi|bluetooth|sound|display|battery|app|accessibility|overlay|location|airplane"},
               {"type": "set_brightness", "level": 128},
               {"type": "wait", "ms": 500},
               {"type": "stop"}
             ]}
        """.trimIndent()

        /**
         * Parses and validates one step. Returns a failure [Result] with a
         * human-readable reason when the model (or local planner) emitted
         * anything invalid — invalid actions never execute.
         */
        fun fromJson(obj: JSONObject): Result<AgentAction> {
            val type = obj.optString("type")
            if (type.isEmpty()) return failure("step has no 'type'")
            if (type !in ACTION_TYPES) return failure("unknown action type '$type'")

            fun str(key: String, max: Int, allowEmpty: Boolean = false): Result<String> {
                val v = obj.optString(key).trim()
                if (v.isEmpty() && !allowEmpty) return failure("'$type' missing '$key'")
                if (v.length > max) return failure("'$key' too long (${v.length} > $max)")
                return Result.success(v)
            }

            fun selector(): Result<Selector> {
                val s = obj.optJSONObject("selector")
                    ?: return failure("'click'/'highlight' needs a 'selector' object")
                val sel = Selector.fromJson(s)
                if (sel.text == null && sel.textContains == null && sel.desc == null &&
                    sel.viewId == null && sel.className == null
                ) {
                    return failure("selector needs at least one of text/textContains/desc/id/className")
                }
                return Result.success(sel)
            }

            return when (type) {
                "launch_app" -> str("query", 80).mapCatching { LaunchApp(it) }
                "open_url" -> str("url", 2000).mapCatching { url ->
                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        throw IllegalArgumentException("only http/https urls are allowed")
                    }
                    OpenUrl(url)
                }

                "click" -> selector().mapCatching { Click(it) }
                "scroll" -> run {
                    val dir = obj.optString("direction")
                    if (dir !in setOf("up", "down", "left", "right")) {
                        return failure("scroll direction must be up/down/left/right")
                    }
                    val count = obj.optInt("count", 1)
                    if (count !in 1..10) return failure("scroll count must be 1..10")
                    Result.success(Scroll(dir, count))
                }

                "type_text" -> str("text", 500).mapCatching { TypeText(it, obj.optBoolean("clear", false)) }
                "global" -> run {
                    val a = obj.optString("action")
                    if (a !in setOf("back", "home", "recents")) return failure("global action must be back/home/recents")
                    Result.success(Global(a))
                }

                "volume" -> run {
                    val a = obj.optString("action")
                    if (a !in setOf("up", "down", "mute", "unmute", "set")) {
                        return failure("volume action must be up/down/mute/unmute/set")
                    }
                    val level = if (a == "set") obj.optInt("level", -1).takeIf { it in 0..100 } ?: 50 else null
                    Result.success(Volume(a, level))
                }

                "read_screen" -> Result.success(ReadScreen(obj.optString("focus").takeIf { it.isNotEmpty() }))
                "highlight" -> run {
                    val mode = obj.optString("mode")
                    if (mode !in setOf("guide", "highlight")) return failure("highlight mode must be guide/highlight")
                    if (!obj.has("selector") || obj.isNull("selector")) {
                        Result.success(Highlight(null, mode))
                    } else {
                        selector().mapCatching { Highlight(it, mode) }
                    }
                }

                "download_file" -> str("url", 2000).mapCatching { url ->
                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        throw IllegalArgumentException("only http/https urls are allowed")
                    }
                    val name = obj.optString("file_name").trim().ifEmpty {
                        url.substringAfterLast('/').substringBefore('?').ifEmpty { "download" }
                    }.filter { it.isLetterOrDigit() || it in "._- " }.take(100)
                    DownloadFile(url, name.ifEmpty { "download" })
                }

                "save_content" -> str("content", 200_000).mapCatching { content ->
                    val format = obj.optString("format").ifEmpty { "txt" }
                    if (format !in setOf("txt", "md", "json", "html", "csv", "pdf")) {
                        throw IllegalArgumentException("format must be txt/md/json/html/csv/pdf")
                    }
                    val name = obj.optString("file_name").takeIf { it.isNotBlank() }?.take(100)
                    SaveContent(content, format, name)
                }

                "search_youtube" -> str("query", 200).mapCatching { SearchYouTube(it) }
                "search_web" -> str("query", 200).mapCatching { SearchWeb(it) }
                "call_contact" -> str("target", 120).mapCatching {
                    CallContact(it, obj.optBoolean("via_whatsapp", false))
                }

                "send_message" -> str("contact", 120).mapCatching { contact ->
                    val body = obj.optString("body")
                    if (body.isBlank()) throw IllegalArgumentException("'body' missing")
                    if (body.length > 1000) throw IllegalArgumentException("'body' too long")
                    SendMessage(obj.optString("app").ifEmpty { "whatsapp" }, contact, body)
                }

                "delete_document" -> str("target", 500).mapCatching { DeleteDocument(it) }
                "open_settings" -> run {
                    val t = obj.optString("target")
                    val allowed = setOf(
                        "wifi", "bluetooth", "sound", "display", "battery",
                        "app", "accessibility", "overlay", "location", "airplane",
                    )
                    if (t !in allowed) return failure("open_settings target must be one of $allowed")
                    Result.success(OpenSettings(t))
                }

                "set_brightness" -> run {
                    val level = obj.optInt("level", -1)
                    if (level !in 0..255) return failure("brightness level must be 0..255")
                    Result.success(SetBrightness(level))
                }

                "wait" -> run {
                    val ms = obj.optLong("ms", -1)
                    if (ms !in 0..10_000) return failure("wait ms must be 0..10000")
                    Result.success(Wait(ms))
                }

                "stop" -> Result.success(Stop)

                else -> failure("unhandled type '$type'")
            }
        }

        private fun <T> failure(message: String): Result<T> = Result.failure(
            IllegalArgumentException(message),
        )

        fun stepsToJson(steps: List<AgentAction>): String =
            steps.joinToString(",", prefix = "[", postfix = "]") { it.toJson().toString() }
    }
}
