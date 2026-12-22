package com.aura.ai.agent

/**
 * Rule-based offline planner.
 *
 * Handles everyday instructions in English, Hindi, Roman Hindi and Hinglish
 * without any cloud AI call — this is what makes basic control work with no
 * API key. Returns null when no rule matches so the engine can fall back to
 * the configured AI provider.
 */
class LocalPlanner {

    data class Plan(val actions: List<AgentAction>, val reply: String)

    fun plan(rawInstruction: String, lastApp: String? = null): Plan? {
        val text = rawInstruction.trim()
        if (text.isEmpty()) return null
        val q = text.lowercase()

        // --- Emergency stop (also handled by the voice layer) -------------
        if (CancelBus.looksLikeCancel(text)) {
            return Plan(listOf(AgentAction.Stop), "Ruk raha hoon.")
        }

        // --- Volume -------------------------------------------------------
        volumePlan(q, text)?.let { return it }

        // --- Read / highlight / scroll ------------------------------------
        if (matches(q, "read (the )?screen", "screen padho", "स्क्रीन पढ़ो", "screen kya hai", "what is on (my )?screen", "kya dikh raha hai")) {
            return Plan(listOf(AgentAction.ReadScreen()), "Screen padh raha hoon…")
        }

        highlightPlan(text, q)?.let { return it }

        scrollPlan(q)?.let { return it }

        // --- System navigation --------------------------------------------
        if (matches(q, "go back", "back karo", "piche", "पीछे", "wapas jao", "previous screen")) {
            return Plan(listOf(AgentAction.Global("back")), "Back ja raha hoon.")
        }
        if (matches(q, "go home", "home kholo", "home screen", "होम स्क्रीन", "main screen")) {
            return Plan(listOf(AgentAction.Global("home")), "Home screen.")
        }
        if (matches(q, "recent apps", "recent tasks", "क recent", "overview screen")) {
            return Plan(listOf(AgentAction.Global("recents")), "Recent apps.")
        }

        // --- Device settings ----------------------------------------------
        settingsPlan(q)?.let { return it }

        // --- YouTube -------------------------------------------------------
        youtubePlan(text, q)?.let { return it }

        // --- Downloads -----------------------------------------------------
        val downloadUrl = firstUrl(text)
        if (downloadUrl != null) {
            val name = downloadUrl.substringAfterLast('/').substringBefore('?')
                .ifEmpty { "aura_download" }
            return Plan(
                listOf(AgentAction.DownloadFile(downloadUrl, name)),
                "Download shuru kar raha hoon…",
            )
        }

        // --- Calls / messages (executor still forces a confirmation) -------
        callPlan(text, q)?.let { return it }
        messagePlan(text, q)?.let { return it }

        // --- Brightness ----------------------------------------------------
        Regex("""brightness\s*(?:set|to)?\s*(\d{1,3})""").find(q)?.groupValues?.get(1)
            ?.toIntOrNull()?.let { pct ->
                val level = if (pct <= 100) (pct * 255 / 100) else pct.coerceAtMost(255)
                return Plan(listOf(AgentAction.SetBrightness(level)), "Brightness $pct% set kar raha hoon.")
            }
        if (matches(q, "brightness up", "brightness badhao", "और चमकाओ")) {
            return Plan(listOf(AgentAction.SetBrightness(200)), "Brightness badha raha hoon.")
        }
        if (matches(q, "brightness down", "brightness kam", "कम करो brightness")) {
            return Plan(listOf(AgentAction.SetBrightness(80)), "Brightness kam kar raha hoon.")
        }

        // --- Open http(s) links -------------------------------------------
        Regex("""(?:open|kholo|खोलो)\s+(https?://\S+)""").find(q)?.groupValues?.get(1)?.let { url ->
            return Plan(listOf(AgentAction.OpenUrl(url)), "Khol raha hoon…")
        }

        // --- Context search: "isme search kar X" / "search kar X" ----------
        contextSearchPlan(text, q, lastApp)?.let { return it }

        // --- Launch an app --------------------------------------------------
        launchPlan(text, q)?.let { return it }

        // --- Web search -----------------------------------------------------
        webSearchPlan(text, q)?.let { return it }

        return null
    }

    private fun volumePlan(q: String, text: String): Plan? {
        if (matches(q, "volume up", "volume badhao", "awaz badhao", "आवाज़ बढ़ाओ", "आवाज बढ़ाओ", "sound up", "volume बढ़ाओ", "louder")) {
            return Plan(listOf(AgentAction.Volume("up")), "Volume badha raha hoon.")
        }
        if (matches(q, "volume down", "volume kam", "awaz kam", "आवाज़ कम", "आवाज कम", "sound down", "volume कम")) {
            return Plan(listOf(AgentAction.Volume("down")), "Volume kam kar raha hoon.")
        }
        if (matches(q, "mute", "silent mode", "chup karo", "चुप करो", "शांत", "साइलेंट", "sound off")) {
            return Plan(listOf(AgentAction.Volume("mute")), "Mute kar diya.")
        }
        if (matches(q, "unmute", "sound on", "awaaz chalu")) {
            return Plan(listOf(AgentAction.Volume("unmute")), "Sound on.")
        }
        Regex("""volume\s*(?:set|to)\s*(\d{1,3})""").find(q)?.groupValues?.get(1)?.toIntOrNull()?.let { v ->
            return Plan(listOf(AgentAction.Volume("set", v.coerceIn(0, 100))), "Volume ${v.coerceIn(0, 100)}%.")
        }
        return null
    }

    private fun highlightPlan(text: String, q: String): Plan? {
        val patterns = listOf(
            Regex("""highlight (?:the )?(?:option |button |text )?(?:named |called )?["']?(.+?)["']?$"""),
            Regex("""find (?:the )?["']?(.+?)["']? on (?:the )?screen"""),
            Regex("""screen (?:pe|par) ["']?(.+?)["']? (?:highlight|dhoondho|ढूंढो)"""),
            Regex("""(["'].+?["']) highlight"""),
        )
        for (p in patterns) {
            val m = p.find(text) ?: continue
            val target = m.groupValues[1].trim().trim('"', '\'')
            if (target.length in 2..60) {
                return Plan(
                    listOf(AgentAction.Highlight(Selector(textContains = target), "guide")),
                    "\"$target\" highlight kar raha hoon.",
                )
            }
        }
        if (matches(q, "highlight (any |all )?(visible )?(option|button)", "सभी विकल्प दिखाओ", "show all buttons")) {
            return Plan(listOf(AgentAction.Highlight(null, "guide")), "Sabhi visible options highlight kar raha hoon.")
        }
        return null
    }

    private fun scrollPlan(q: String): Plan? = when {
        matches(q, "scroll down", "neeche scroll", "नीचे स्क्रॉल", "scroll करो नीचे", "swipe down", "neeche jao") ->
            Plan(listOf(AgentAction.Scroll("down", 1)), "Neeche scroll kar raha hoon.")

        matches(q, "scroll up", "upar scroll", "ऊपर स्क्रॉल", "swipe up", "upar jao") ->
            Plan(listOf(AgentAction.Scroll("up", 1)), "Upar scroll kar raha hoon.")

        else -> null
    }

    private fun settingsPlan(q: String): Plan? = when {
        matches(q, "wifi settings", "wi-fi settings", "wireless settings") ->
            Plan(listOf(AgentAction.OpenSettings("wifi")), "WiFi settings khol raha hoon.")

        matches(q, "bluetooth settings", "open bluetooth", "ब्लूटूथ") ->
            Plan(listOf(AgentAction.OpenSettings("bluetooth")), "Bluetooth settings.")

        matches(q, "open (device )?settings", "settings kholo", "settings khol do", "सेटिंग्स खोलो", "सेटिंग खोलो") ->
            Plan(listOf(AgentAction.OpenSettings("app")), "Settings khol raha hoon.")

        matches(q, "accessibility settings", "accessibility kholo") ->
            Plan(listOf(AgentAction.OpenSettings("accessibility")), "Accessibility settings.")

        matches(q, "battery settings", "battery saver", "बैटरी") ->
            Plan(listOf(AgentAction.OpenSettings("battery")), "Battery settings.")

        matches(q, "location settings", "gps settings") ->
            Plan(listOf(AgentAction.OpenSettings("location")), "Location settings.")

        matches(q, "airplane mode", "flight mode", "एयरप्लेन") ->
            Plan(listOf(AgentAction.OpenSettings("airplane")), "Airplane mode settings.")

        matches(q, "display settings", "screen settings") ->
            Plan(listOf(AgentAction.OpenSettings("display")), "Display settings.")

        matches(q, "sound settings", "sound kholo") ->
            Plan(listOf(AgentAction.OpenSettings("sound")), "Sound settings.")

        else -> null
    }

    private fun youtubePlan(text: String, q: String): Plan? {
        val patterns = listOf(
            Regex("""play (?:the )?(.+?) on youtube""", RegexOption.IGNORE_CASE),
            Regex("""youtube (?:pe|par) (?:play |bajao |chala do )?(.+?)(?:\s+(?:bajao|play|chala do))?$""", RegexOption.IGNORE_CASE),
            Regex("""youtube (?:me|में) search (?:karo |करो )?(.+?)$""", RegexOption.IGNORE_CASE),
            Regex("""search youtube (?:for )?(.+?)$""", RegexOption.IGNORE_CASE),
            Regex("""youtube search (?:for )?(.+?)$""", RegexOption.IGNORE_CASE),
        )
        for (p in patterns) {
            val m = p.find(text) ?: continue
            val query = m.groupValues[1].trim().trim('"', '\'')
            if (query.length in 2..150) {
                return Plan(
                    listOf(AgentAction.SearchYouTube(query)),
                    "YouTube pe \"$query\" search kar raha hoon.",
                )
            }
        }
        return null
    }

    private fun callPlan(text: String, q: String): Plan? {
        val viaWa = q.contains("whatsapp")
        val patterns = listOf(
            Regex("""(?:whatsapp\s+)?(?:call|ring|phone karo|कॉल करो|कॉल)\s+(?:my\s+|meri\s+|mere\s+)?(.+?)(?:\s+on whatsapp)?\s*$""", RegexOption.IGNORE_CASE),
            Regex("""call\s+(?:my\s+)?(.+?)\s+through whatsapp""", RegexOption.IGNORE_CASE),
        )
        for (p in patterns) {
            val m = p.find(text) ?: continue
            val target = m.groupValues[1].trim()
            if (target.isEmpty() || target in setOf("me", "mi")) continue
            if (target.length > 60) continue
            if (target.startsWith("http")) continue
            return Plan(
                listOf(AgentAction.CallContact(target, viaWhatsApp = viaWa || q.contains("through whatsapp"))),
                "Confirm karna hoga: $target",
            )
        }
        return null
    }

    private fun messagePlan(text: String, q: String): Plan? {
        val patterns = listOf(
            Regex("""send\s+(?:a\s+)?message\s+to\s+(.+?)(?:\s+on\s+(whatsapp|telegram|sms))?(?:\s+(?:saying|that|ki|:)\s+(.+))?\s*$""", RegexOption.IGNORE_CASE),
            Regex("""(whatsapp|telegram)\s+(?:pe|par)\s+(.+?)\s+ko\s+(.+?)\s+bhejo""", RegexOption.IGNORE_CASE),
            Regex("""message\s+(?:bhejo|send karo)?\s*(?:to\s+)?(.+?)\s+(?:saying|ki|:)\s+(.+)$""", RegexOption.IGNORE_CASE),
        )
        for ((index, p) in patterns.withIndex()) {
            val m = p.find(text) ?: continue
            val groups = m.groupValues
            val contact: String
            val body: String
            when (index) {
                1 -> {
                    contact = groups[2].trim()
                    body = groups[3].trim()
                }
                else -> {
                    contact = groups[1].trim()
                    body = groups[3].ifBlank { groups[2] }.trim()
                }
            }
            if (contact.isEmpty() || contact.length > 60 || body.isEmpty()) continue
            val app = when {
                q.contains("telegram") -> "telegram"
                q.contains("sms") -> "sms"
                else -> "whatsapp"
            }
            return Plan(
                listOf(AgentAction.SendMessage(app, contact, body)),
                "Confirm karna hoga — message bhejunga.",
            )
        }
        return null
    }

    private fun launchPlan(text: String, q: String): Plan? {
        // "open/launch/kholo X" / "X kholo" / "X chalu karo"
        val openers = listOf(
            Regex("""(?:open|launch|start|kholo|khol do|chalu karo|chala do|खोलो|चालू करो)\s+(?:the\s+)?(.+)$"""),
            Regex("""(.+?)\s+(?:kholo|khol do|open karo|chalu karo|खोलो|चालू करो)$"""),
        )
        for (p in openers) {
            val m = p.find(text) ?: continue
            var target = m.groupValues[1].trim().trim('"', '\'')
            if (target.isEmpty() || target.length > 60) continue
            if (target.startsWith("http")) return null
            if (target in setOf("settings", "setting", "सेटिंग्स")) {
                return Plan(listOf(AgentAction.OpenSettings("app")), "Settings khol raha hoon.")
            }
            // strip trailing politeness words
            target = target.removeSuffix(" please").removeSuffix(" plz").trim()
            if (target.isEmpty()) continue
            return Plan(listOf(AgentAction.LaunchApp(target)), "$target khol raha hoon…")
        }
        return null
    }

    private fun webSearchPlan(text: String, q: String): Plan? {
        val patterns = listOf(
            Regex("""search (?:the web |web )?(?:for )?(.+?)(?: on (?:the )?web)?$"""),
            Regex("""google (?:karo|search|par) (?:karo )?(.+)$"""),
            Regex("""(?:web|internet) (?:pe|par) (.+?) search (?:karo|करो)"""),
        )
        for (p in patterns) {
            val m = p.find(q) ?: continue
            val query = m.groupValues[1].trim()
            if (query.length in 2..150 && !query.startsWith("http")) {
                return Plan(listOf(AgentAction.SearchWeb(query)), "\"$query\" search kar raha hoon…")
            }
        }
        return null
    }

    /**
     * Follow-up search. "isme/andar search kar X" acts inside [lastApp];
     * bare "search kar X" falls back to the last app, else a web search.
     */
    private fun contextSearchPlan(text: String, q: String, lastApp: String?): Plan? {
        // Leave explicit web searches to webSearchPlan.
        if (q.startsWith("google") || q.startsWith("web ") || q.startsWith("internet") ||
            q.contains("search web") || q.contains("search the web")
        ) {
            return null
        }
        val scoped = Regex(
            """(?:isme|iske andar|is app|usme|andar|inside|ke andar)\s+(?:me\s+|mein\s+)?search\s+(?:kar(?:o|do|ge)?\s+|kardo\s+)?(?:for\s+)?(.+)""",
            RegexOption.IGNORE_CASE,
        ).find(text)
        val appScoped = Regex(
            """(?:^|\s)([a-z0-9 ._-]+?)\s+(?:me|mein|andar)\s+search\s+(?:kar(?:o|do|ge)?\s+)?(.+)$""",
            RegexOption.IGNORE_CASE,
        ).find(q)
        val bare = Regex(
            """(?:^|\s)search\s+(?:kar(?:o|do|ge)?\s+|kardo\s+|for\s+)?(.+)$""",
            RegexOption.IGNORE_CASE,
        ).find(q)

        val query: String
        val explicitApp: String?
        when {
            scoped != null -> {
                query = scoped.groupValues[1].trim().trim('"')
                explicitApp = null
            }
            appScoped != null -> {
                val app = appScoped.groupValues[1].trim()
                // Avoid stealing generic phrases like "web search karo".
                if (app in setOf("web", "internet", "google", "pe", "par")) return null
                explicitApp = app
                query = appScoped.groupValues[2].trim().trim('"')
            }
            bare != null -> {
                query = bare.groupValues[1].trim().trim('"')
                explicitApp = null
            }
            else -> return null
        }
        if (query.length !in 2..150 || query.startsWith("http")) return null

        val targetApp = (explicitApp ?: lastApp)?.lowercase().orEmpty()
        val inYouTube = targetApp.contains("youtube") || targetApp.contains("yt ")
        return when {
            inYouTube -> Plan(
                listOf(AgentAction.SearchYouTube(query)),
                "\"$query\" YouTube par search kar raha hoon…",
            )
            explicitApp != null -> Plan(
                listOf(AgentAction.LaunchApp(explicitApp)),
                "$explicitApp khol diya — ab bolo \"isme search kar $query\".",
            )
            targetApp.isBlank() -> Plan(
                listOf(AgentAction.SearchWeb(query)),
                "\"$query\" web par search kar raha hoon…",
            )
            else -> Plan(
                listOf(
                    AgentAction.Click(com.aura.ai.agent.Selector(desc = "Search")),
                    AgentAction.TypeText(query, clearFirst = true),
                ),
                "Andar search kar raha hoon: $query",
            )
        }
    }

    private fun firstUrl(text: String): String? {
        val m = Regex(
            """(?:download|save\s+(?:image|photo|file))\s+(https?://\S+)""",
            RegexOption.IGNORE_CASE,
        ).find(text)
        return m?.groupValues?.get(1)
    }

    private fun matches(input: String, vararg needles: String): Boolean =
        needles.any { needle ->
            if (needle.any { it in "()" } || needle.contains("?")) {
                try {
                    Regex(needle, RegexOption.IGNORE_CASE).containsMatchIn(input)
                } catch (e: Exception) {
                    literalMatch(input, needle)
                }
            } else {
                literalMatch(input, needle)
            }
        }

    private fun literalMatch(input: String, needle: String): Boolean =
        input == needle ||
            input.startsWith("$needle ") ||
            input.endsWith(" $needle") ||
            input.contains(" $needle ")

    companion object {
        /** Short help text used when no provider is configured. */
        fun offlineHelp(): String = buildString {
            appendLine("API key set nahi hai, isliye main offline commands chala sakta hoon:")
            appendLine("• \"YouTube kholo\" / \"WhatsApp kholo\" / koi bhi app naam")
            appendLine("• \"Volume up / down / mute\"")
            appendLine("• \"Screen padho\" / \"Read screen\"")
            appendLine("• \"Settings kholo\", \"WiFi settings\", \"Bluetooth settings\"")
            appendLine("• \"Scroll down / up\", \"Go back\", \"Go home\"")
            appendLine("• \"YouTube pe <song> bajao\", \"Search web for <topic>\"")
            appendLine("• \"Download <url>\", \"Brightness 50\"")
            appendLine("• \"Stop / Ruko / Cancel\"")
            append("AI ke liye: AI Providers screen par apna API key add karein.")
        }
    }
}
