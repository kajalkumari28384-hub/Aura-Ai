package com.aura.ai.agent

import org.json.JSONArray
import org.json.JSONObject

/** Conversation context handed to the planner so follow-ups resolve. */
data class PlannerContext(
    val previous: String? = null,
    val lastApp: String? = null,
)

/**
 * System + user prompts for the planning model.
 * The model must answer with the strict JSON contract defined in
 * [AgentAction.SCHEMA_JSON]; everything it emits is validated locally.
 */
object PlannerPrompt {

    fun system(): String = """
You are AURA, an expert Android mobile agent running inside a user's phone.
You convert one natural instruction (English / Hindi / Roman Hindi / Hinglish) into a short sequence of validated actions.

OUTPUT CONTRACT — reply with ONLY one JSON object, no markdown, no commentary:
${AgentAction.SCHEMA_JSON}

RULES:
1. Use ONLY the action types listed in the schema. Unknown types are rejected.
2. Keep the plan minimal: 1–6 steps unless more are strictly required (max 8).
3. When a screen observation is provided, prefer elements by their EXACT text ("t" field) in selectors.
4. First step for any on-screen interaction should usually be read_screen ONLY if no observation was provided.
5. launch_app takes a plain app name or package (e.g. "youtube", "com.whatsapp").
6. Sensitive actions (call_contact, send_message, delete_document) ONLY when the user explicitly asked for them.
7. Never invent URLs. download_file/open_url only when the user gave a URL or a search is the goal (use search_web / search_youtube instead).
8. "reply" is a short natural summary in the SAME language style as the user (Hinglish stays Hinglish). Max 2 sentences.
9. If the instruction is a greeting or needs no action, return {"reply":"…","steps":[]} — the engine handles empty plans.
11. Follow-ups: when the user says "isme/andar/usme search kar X" or just "search kar X", act inside the Last opened app when one is given — click its search field (use exact observation text/ids) and type X. If no last app fits, use search_web / search_youtube.
10. You never bypass Android security; you never ask for passwords or OTPs.
    """.trimIndent()

    fun user(
        instruction: String,
        observationJson: String?,
        context: PlannerContext? = null,
    ): String = buildString {
        appendLine("Instruction: $instruction")
        if (context?.previous != null) {
            appendLine("Previous instruction: ${context.previous}")
        }
        if (context?.lastApp != null) {
            appendLine(
                "Last opened app: ${context.lastApp} — words like \"isme/andar/this app\" " +
                    "refer to it (e.g. \"isme search kar X\" = search X inside that app).",
            )
        }
        if (observationJson != null) {
            appendLine()
            appendLine("Current screen observation (JSON):")
            append(observationJson)
        } else {
            appendLine()
            appendLine("Screen observation: unavailable (accessibility service off or window empty).")
        }
        appendLine()
        append("Respond with the JSON plan only.")
    }
}

/** Result of parsing the model's JSON reply. */
sealed interface PlanParse {
    data class Ok(val steps: List<AgentAction>, val reply: String) : PlanParse
    data class Bad(val error: String, val raw: String) : PlanParse
}

object PlanParser {

    /** Extracts the first balanced JSON object from a model reply. */
    fun extractJsonObject(text: String): String? {
        var cleaned = text.trim()
        cleaned = cleaned.replace(Regex("^```(?:json)?\\s*"), "").replace(Regex("\\s*```$"), "")
        val start = cleaned.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escape = false
        for (i in start until cleaned.length) {
            val ch = cleaned[i]
            when {
                escape -> escape = false
                ch == '\\' -> escape = true
                ch == '"' -> inString = !inString
                !inString && ch == '{' -> depth++
                !inString && ch == '}' -> {
                    depth--
                    if (depth == 0) return cleaned.substring(start, i + 1)
                }
            }
        }
        return null
    }

    fun parse(text: String): PlanParse {
        val raw = extractJsonObject(text)
            ?: return PlanParse.Bad("no JSON object found in model reply", text.take(600))
        val obj = try {
            JSONObject(raw)
        } catch (t: Throwable) {
            return PlanParse.Bad("invalid JSON: ${t.message}", raw.take(600))
        }
        val reply = obj.optString("reply").ifBlank { "Done." }
        val stepsArray: JSONArray = when {
            obj.has("steps") && !obj.isNull("steps") -> obj.getJSONArray("steps")
            obj.has("actions") && !obj.isNull("actions") -> obj.getJSONArray("actions")
            else -> return PlanParse.Bad("JSON has no 'steps' array", raw.take(600))
        }
        if (stepsArray.length() > 8) {
            return PlanParse.Bad("too many steps (${stepsArray.length()} > 8)", raw.take(600))
        }
        val steps = mutableListOf<AgentAction>()
        val errors = mutableListOf<String>()
        for (i in 0 until stepsArray.length()) {
            val stepObj = stepsArray.optJSONObject(i)
            if (stepObj == null) {
                errors.add("step $i is not an object")
                continue
            }
            val result = AgentAction.fromJson(stepObj)
            val action = result.getOrNull()
            if (action != null) {
                steps.add(action)
            } else {
                errors.add("step $i: ${result.exceptionOrNull()?.message ?: "invalid"}")
            }
        }
        if (errors.isNotEmpty()) {
            return PlanParse.Bad(errors.joinToString("; "), raw.take(600))
        }
        return PlanParse.Ok(steps, reply)
    }
}
