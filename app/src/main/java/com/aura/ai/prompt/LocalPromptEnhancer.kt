package com.aura.ai.prompt

/**
 * Deterministic local prompt engineering (works with no API key).
 * Wraps a casual idea — in any supported language — into a structured,
 * professional English prompt. The AI path in PromptStudio upgrades it
 * further when a provider is configured.
 */
object LocalPromptEnhancer {

    private val IDEA_PATTERNS = listOf(
        Regex("""\b(generate|create|make|write|design|build|banake|banao|likho|bana do)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(help|madad|assist)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(prompt|idea|plan|code|email|reply|story|image)\b""", RegexOption.IGNORE_CASE),
        Regex("""[\u0900-\u097F]"""), // Devanagari
    )

    fun looksLikeIdea(text: String): Boolean = IDEA_PATTERNS.any { it.containsMatchIn(text) }

    fun enhance(casual: String, goal: String = "detailed professional prompt"): String {
        val subject = casual.trim().ifEmpty { "the user's request" }
        val isHinglish = subject.any { it.code in 0x0900..0x097F } ||
            Regex("""\b(karo|karna|banao|chahiye|wala|ka|ki|ke|hai|hain)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(subject)

        return buildString {
            appendLine("# Optimised Prompt")
            appendLine()
            appendLine("## Role")
            appendLine("You are a senior specialist with 10+ years of experience in the requested domain.")
            appendLine()
            appendLine("## Task")
            appendLine(subject)
            if (isHinglish) {
                appendLine("(Original idea was written in Hindi/Hinglish — keep the final output language the same as the user's request.)")
            }
            appendLine()
            appendLine("## Requirements")
            appendLine("1. Produce a complete, actionable deliverable — no placeholders or TODOs.")
            appendLine("2. Use clear structure with headings, bullet points and numbered steps.")
            appendLine("3. Be specific: include concrete examples, formats and edge cases.")
            appendLine("4. If anything is ambiguous, state your assumptions explicitly instead of asking questions.")
            appendLine("5. Keep the tone professional and concise.")
            appendLine()
            appendLine("## Output format")
            appendLine("1. A one-paragraph overview.")
            appendLine("2. The main deliverable.")
            appendLine("3. A short checklist the user can verify against.")
            appendLine()
            appendLine("## Goal")
            appendLine(goal)
        }.trim()
    }

    /** AI upgrade prompt used when a provider is configured. */
    fun aiImproveInstruction(casual: String): String =
        "Rewrite the following casual idea into one detailed, professional English prompt. " +
            "Keep it as a single prompt (with sections if needed), preserve the user's intent " +
            "exactly, do not answer the prompt itself. Reply with the improved prompt only.\n\n" +
            "Idea: $casual"

    fun aiTranslateInstruction(text: String, targetLanguage: String): String =
        "Translate the following text into $targetLanguage. Keep formatting and meaning. " +
            "Reply with the translation only.\n\n$text"

    val templates: List<Template> = listOf(
        Template(
            "YouTube song search",
            "Search YouTube for the song \"{{song}}\" by {{artist}}, open the top official result, " +
                "and tell me the video title and channel. If quality options exist, prefer 1080p.",
        ),
        Template(
            "Study helper",
            "Act as a patient tutor. Topic: {{topic}}. Explain it in simple Hindi + English (Hinglish), " +
                "give 3 real-world examples, then ask me 2 quiz questions and wait for my answers.",
        ),
        Template(
            "WhatsApp reply writer",
            "Write 3 short WhatsApp reply options (casual, polite, funny) for this message: \"{{message}}\". " +
                "Keep each under 15 words, Hinglish style.",
        ),
        Template(
            "Code explainer",
            "Explain the following code step by step: what it does, time/space complexity, edge cases, " +
                "and one improvement. Code:\n{{code}}",
        ),
        Template(
            "Image prompt generator",
            "Create 5 detailed AI-image prompts for: {{idea}}. Each prompt must include subject, " +
                "lighting, lens, mood, colour palette and negative prompts.",
        ),
        Template(
            "Email writer",
            "Draft a professional email. Purpose: {{purpose}}. Recipient: {{who}}. Tone: {{tone}}. " +
                "Include subject line, body under 150 words and a clear call to action.",
        ),
        Template(
            "Daily plan",
            "Build a realistic daily schedule for me. Wake time {{time}}, priorities: {{priorities}}. " +
                "Include study, work, breaks, exercise and sleep. Output as a timed table.",
        ),
        Template(
            "Download helper",
            "Give me direct, legal, public-domain image URLs (Wikimedia Commons preferred) for: {{query}}. " +
                "Return exactly 3 URLs, one per line, each ending in .jpg or .png.",
        ),
    )

    data class Template(val title: String, val body: String) {
        fun render(vars: Map<String, String>): String {
            var out = body
            for ((k, v) in vars) out = out.replace("{{$k}}", v)
            return out
        }

        val placeholders: List<String>
            get() = Regex("""\{\{(\w+)}}""").findAll(body).map { it.groupValues[1] }.distinct().toList()
    }
}
