package com.aura.ai.agent

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentActionTest {

    @Test
    fun `parses every action type from the published schema sample`() {
        val samples = listOf(
            """{"type":"launch_app","query":"youtube"}""",
            """{"type":"search_youtube","query":"shape of you"}""",
            """{"type":"click","selector":{"textContains":"Play"}}""",
            """{"type":"scroll","direction":"down","count":2}""",
            """{"type":"type_text","text":"hello","clear":true}""",
            """{"type":"global","action":"back"}""",
            """{"type":"volume","action":"set","level":70}""",
            """{"type":"read_screen"}""",
            """{"type":"highlight","mode":"guide","selector":{"text":"Settings"}}""",
            """{"type":"open_url","url":"https://example.com"}""",
            """{"type":"download_file","url":"https://example.com/a.jpg","file_name":"a.jpg"}""",
            """{"type":"save_content","content":"hi","format":"pdf"}""",
            """{"type":"search_web","query":"weather"}""",
            """{"type":"call_contact","target":"Mother","via_whatsapp":true}""",
            """{"type":"send_message","app":"whatsapp","contact":"Mom","body":"hi"}""",
            """{"type":"delete_document","target":"x.txt"}""",
            """{"type":"open_settings","target":"wifi"}""",
            """{"type":"set_brightness","level":120}""",
            """{"type":"wait","ms":500}""",
            """{"type":"stop"}""",
        )
        for (sample in samples) {
            val result = AgentAction.fromJson(JSONObject(sample))
            assertTrue("should parse: $sample (${result.exceptionOrNull()?.message})", result.isSuccess)
            assertNotNull(result.getOrNull())
        }
    }

    @Test
    fun `rejects unknown action types`() {
        val result = AgentAction.fromJson(JSONObject("""{"type":"hack_the_phone"}"""))
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message!!.contains("unknown action type"))
    }

    @Test
    fun `rejects dangerous urls`() {
        val result = AgentAction.fromJson(
            JSONObject("""{"type":"open_url","url":"javascript:alert(1)"}"""),
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `rejects missing selector on click`() {
        val result = AgentAction.fromJson(JSONObject("""{"type":"click"}"""))
        assertTrue(result.isFailure)
    }

    @Test
    fun `rejects out of range scroll count`() {
        val result = AgentAction.fromJson(
            JSONObject("""{"type":"scroll","direction":"down","count":99}"""),
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `rejects invalid brightness`() {
        val result = AgentAction.fromJson(JSONObject("""{"type":"set_brightness","level":999}"""))
        assertTrue(result.isFailure)
    }

    @Test
    fun `rejects oversized text input`() {
        val big = "x".repeat(600)
        val result = AgentAction.fromJson(
            JSONObject("""{"type":"type_text","text":"$big","clear":false}"""),
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun `sensitive actions are flagged`() {
        val call = AgentAction.fromJson(
            JSONObject("""{"type":"call_contact","target":"Mother"}"""),
        ).getOrNull()!!
        val click = AgentAction.fromJson(
            JSONObject("""{"type":"click","selector":{"text":"OK"}}"""),
        ).getOrNull()!!
        assertTrue(call.isSensitive)
        assertFalse(click.isSensitive)
        assertTrue(AgentAction.SENSITIVE_TYPES.contains("send_message"))
        assertTrue(AgentAction.SENSITIVE_TYPES.contains("delete_document"))
    }

    @Test
    fun `round trip json preserves fields`() {
        val original = AgentAction.fromJson(
            JSONObject("""{"type":"volume","action":"set","level":42}"""),
        ).getOrNull()!!
        val reparsed = AgentAction.fromJson(original.toJson()).getOrNull()!!
        assertEquals(original, reparsed)
    }

    @Test
    fun `schema json is valid json with steps`() {
        val obj = JSONObject(AgentAction.SCHEMA_JSON)
        assertTrue(obj.has("steps"))
        assertTrue(obj.getJSONArray("steps").length() > 10)
    }
}
