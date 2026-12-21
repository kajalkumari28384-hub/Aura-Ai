package com.aura.ai.save

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class DocumentExporterTest {

    private val sample = "Hello AURA!\nSecond line with (parens) and \\ backslash."

    @Test
    fun `txt export contains title and content`() {
        val out = String(DocumentExporter.export(sample, DocumentExporter.Format.TXT, "My Note", "test"))
        assertTrue(out.contains("My Note"))
        assertTrue(out.contains(sample))
        assertTrue(out.contains("test"))
    }

    @Test
    fun `md export has heading`() {
        val out = String(DocumentExporter.export(sample, DocumentExporter.Format.MD, "Note", "chat"))
        assertTrue(out.startsWith("# Note"))
        assertTrue(out.contains("**Source:**"))
    }

    @Test
    fun `json export is valid json`() {
        val out = String(DocumentExporter.export(sample, DocumentExporter.Format.JSON, "Note", "chat"))
        val obj = org.json.JSONObject(out)
        assertEquals("Note", obj.getString("title"))
        assertEquals(sample, obj.getString("content"))
        assertTrue(obj.has("exportedAt"))
    }

    @Test
    fun `html export is a full document`() {
        val out = String(DocumentExporter.export("<b>bold</b> & more", DocumentExporter.Format.HTML, "Note", "chat"))
        assertTrue(out.contains("<!DOCTYPE html>"))
        assertTrue(out.contains("&lt;b&gt;bold&lt;/b&gt;")) // escaped
        assertTrue(out.contains("</html>"))
    }

    @Test
    fun `csv export escapes quotes`() {
        val out = String(DocumentExporter.export("He said \"hi\"", DocumentExporter.Format.CSV, "Note", "chat"))
        assertTrue(out.contains("\"He said \"\"hi\"\"\""))
        assertTrue(out.lines().size >= 2)
    }

    @Test
    fun `pdf export has valid structure and xref offsets`() {
        val bytes = DocumentExporter.export(sample, DocumentExporter.Format.PDF, "AURA PDF", "unit-test")
        val text = String(bytes, Charset.forName("ISO-8859-1"))

        assertTrue(text.startsWith("%PDF-1.4"))
        assertTrue(text.trimEnd().endsWith("%%EOF"))
        assertTrue(text.contains("/Type /Catalog"))
        assertTrue(text.contains("/Type /Page"))
        assertTrue(text.contains("(Hello AURA!) Tj") || text.contains("Hello AURA!"))

        // xref offset must point at the 'xref' keyword
        val startxref = Regex("""startxref\s+(\d+)""").find(text)!!
        val xrefOffset = startxref.groupValues[1].toInt()
        assertEquals("xref", text.substring(xrefOffset, xrefOffset + 4))

        // Every in-use xref entry must point at "N 0 obj"
        val xrefBlock = text.substring(xrefOffset)
        val entries = Regex("""(\d{10}) (\d{5}) n""").findAll(xrefBlock).toList()
        assertTrue("expected >= 5 xref entries", entries.size >= 5)
        entries.forEachIndexed { index, match ->
            val objOffset = match.groupValues[1].toInt()
            val expectedObject = index + 1
            val fragment = text.substring(objOffset, objOffset + 20)
            assertTrue(
                "entry $expectedObject → '$fragment' should start with object header",
                fragment.startsWith("$expectedObject 0 obj"),
            )
        }
    }

    @Test
    fun `pdf wraps long lines and survives non latin text`() {
        val long = "word ".repeat(400)
        val hindi = "नमस्ते दुनिया"
        val bytes = DocumentExporter.export(
            long + "\n" + hindi,
            DocumentExporter.Format.PDF,
            "Mixed",
            "test",
        )
        val text = String(bytes, Charset.forName("ISO-8859-1"))
        assertTrue(text.startsWith("%PDF"))
        assertTrue(text.contains("%%EOF"))
        // Devanagari cannot be drawn by base-14 fonts → replaced with '?', but structure stays intact
        val startxref = Regex("""startxref\s+(\d+)""").find(text)!!.groupValues[1].toInt()
        assertEquals("xref", text.substring(startxref, startxref + 4))
    }

    @Test
    fun `format detection from extension`() {
        assertEquals(DocumentExporter.Format.PDF, DocumentExporter.Format.from("pdf"))
        assertEquals(DocumentExporter.Format.JSON, DocumentExporter.Format.from("JSON"))
        assertEquals(DocumentExporter.Format.TXT, DocumentExporter.Format.from("exe"))
    }
}
