package com.aura.ai.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanParserTest {

    @Test
    fun `parses clean json`() {
        val text = """{"reply":"done","steps":[{"type":"read_screen"},{"type":"volume","action":"up"}]}"""
        val result = PlanParser.parse(text)
        assertTrue(result is PlanParse.Ok)
        val ok = result as PlanParse.Ok
        assertEquals(2, ok.steps.size)
        assertEquals("done", ok.reply)
    }

    @Test
    fun `parses json wrapped in markdown fences`() {
        val text = """
            ```json
            {"reply":"khol raha hoon","steps":[{"type":"launch_app","query":"youtube"}]}
            ```
        """.trimIndent()
        val result = PlanParser.parse(text)
        assertTrue(result is PlanParse.Ok)
        assertEquals("khol raha hoon", (result as PlanParse.Ok).reply)
    }

    @Test
    fun `parses json with surrounding prose`() {
        val text = "Sure! Here is the plan:\n{\"reply\":\"ok\",\"steps\":[{\"type\":\"stop\"}]}\nHope that helps."
        val result = PlanParser.parse(text)
        assertTrue(result is PlanParse.Ok)
        assertEquals(1, (result as PlanParse.Ok).steps.size)
    }

    @Test
    fun `missing steps is a parse failure`() {
        val result = PlanParser.parse("""{"reply":"hi"}""")
        assertTrue(result is PlanParse.Bad)
        assertTrue((result as PlanParse.Bad).error.contains("steps"))
    }

    @Test
    fun `invalid step type is reported with index`() {
        val result = PlanParser.parse("""{"reply":"x","steps":[{"type":"nope"}]}""")
        assertTrue(result is PlanParse.Bad)
        assertTrue((result as PlanParse.Bad).error.contains("step 0"))
    }

    @Test
    fun `too many steps rejected`() {
        val steps = (1..12).joinToString(",") { """{"type":"wait","ms":10}""" }
        val result = PlanParser.parse("""{"reply":"x","steps":[$steps]}""")
        assertTrue(result is PlanParse.Bad)
        assertTrue((result as PlanParse.Bad).error.contains("too many steps"))
    }

    @Test
    fun `no json at all fails cleanly`() {
        val result = PlanParser.parse("I cannot help with that.")
        assertTrue(result is PlanParse.Bad)
    }

    @Test
    fun `extractJsonObject handles braces inside strings`() {
        val text = """pre {"reply":"a {nested} value","steps":[]} post"""
        val extracted = PlanParser.extractJsonObject(text)
        assertNotNull(extracted)
        assertTrue(extracted!!.startsWith("{"))
        assertTrue(extracted.endsWith("}"))
    }

    @Test
    fun `balanced extraction with nested objects`() {
        val text = """{"reply":"x","steps":[{"type":"click","selector":{"text":"a}b"}}]}"""
        val extracted = PlanParser.extractJsonObject(text)!!
        val parsed = PlanParser.parse(extracted)
        assertTrue(parsed is PlanParse.Ok)
    }
}
