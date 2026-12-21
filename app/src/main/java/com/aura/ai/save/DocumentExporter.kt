package com.aura.ai.save

import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Real file exporters. Every format produces a valid, openable file —
 * including the hand-built PDF (no third-party PDF library).
 */
object DocumentExporter {

    enum class Format(val ext: String, val mime: String) {
        TXT("txt", "text/plain"),
        MD("md", "text/plain"),
        JSON("json", "application/json"),
        HTML("html", "text/html"),
        CSV("csv", "text/csv"),
        PDF("pdf", "application/pdf");

        companion object {
            fun from(ext: String): Format =
                entries.firstOrNull { it.ext.equals(ext, ignoreCase = true) } ?: TXT
        }
    }

    fun export(
        content: String,
        format: Format,
        title: String = "AURA AI note",
        source: String = "chat",
    ): ByteArray {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return when (format) {
            Format.TXT -> buildString {
                appendLine("=== $title ===")
                appendLine("Source: $source | Exported: $timestamp")
                appendLine()
                append(content)
            }.toByteArray(Charsets.UTF_8)

            Format.MD -> buildString {
                appendLine("# $title")
                appendLine()
                appendLine("> **Source:** $source · **Exported:** $timestamp")
                appendLine()
                appendLine(content)
            }.toByteArray(Charsets.UTF_8)

            Format.JSON -> org.json.JSONObject()
                .put("title", title)
                .put("source", source)
                .put("exportedAt", timestamp)
                .put("app", "AURA AI")
                .put("content", content)
                .toString(2)
                .toByteArray(Charsets.UTF_8)

            Format.HTML -> htmlPage(title, content, source, timestamp).toByteArray(Charsets.UTF_8)

            Format.CSV -> {
                fun esc(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
                buildString {
                    appendLine("\"title\",\"source\",\"exported_at\",\"content\"")
                    appendLine("${esc(title)},${esc(source)},${esc(timestamp)},${esc(content)}")
                }.toByteArray(Charsets.UTF_8)
            }

            Format.PDF -> PdfBuilder.build(content, title, source, timestamp)
        }
    }

    private fun htmlPage(title: String, content: String, source: String, timestamp: String): String {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val body = esc(content).replace("\n", "<br/>\n")
        return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1"/>
<title>${esc(title)}</title>
<style>
body{background:#060A14;color:#E5F3FF;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;margin:0;padding:32px;}
main{max-width:820px;margin:0 auto;background:#0C1222;border:1px solid #1D2A44;border-radius:16px;padding:28px;}
h1{color:#22D3EE;font-size:1.5rem;margin:0 0 6px;}
.meta{color:#8FA3C8;font-size:.85rem;margin-bottom:22px;}
p{line-height:1.65;white-space:pre-wrap;}
footer{color:#5C6E90;font-size:.75rem;margin-top:26px;}
</style>
</head>
<body>
<main>
<h1>${esc(title)}</h1>
<div class="meta">Source: ${esc(source)} · Exported: $timestamp · AURA AI</div>
<p>$body</p>
<footer>Generated locally by AURA AI — no data left the device for this export.</footer>
</main>
</body>
</html>
"""
    }
}

/**
 * Minimal but standards-compliant PDF writer (PDF 1.4, Helvetica).
 * Byte offsets in the xref table are computed from the actual ASCII bytes.
 */
internal object PdfBuilder {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 50f
    private const val TOP_Y = 792f
    private const val LINE_HEIGHT = 14f
    private const val FONT_SIZE = 11f
    private const val LINES_PER_PAGE = 48
    private const val WRAP = 92

    fun build(content: String, title: String, source: String, timestamp: String): ByteArray {
        val header = listOf(
            ascii(title.take(80)),
            "",
            "Source: $source | Exported: $timestamp | AURA AI",
            "".padEnd(WRAP, '-'),
        )
        val rawLines = header + ascii(content).replace("\t", "    ").split('\n')
        val wrapped = mutableListOf<String>()
        for (line in rawLines) {
            if (line.length <= WRAP) {
                wrapped.add(line)
            } else {
                var i = 0
                while (i < line.length) {
                    wrapped.add(line.substring(i, minOf(i + WRAP, line.length)))
                    i += WRAP
                }
            }
        }
        val pages = wrapped.chunked(LINES_PER_PAGE).ifEmpty { listOf(listOf("")) }

        val out = ByteArrayOutputStream()
        fun w(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))

        w("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()

        fun startObject(): Int {
            offsets.add(out.size())
            return offsets.size // object number == position in list (1-based)
        }

        val pageCount = pages.size
        val fontObj = 3 + pageCount * 2

        // 1: catalog
        startObject()
        w("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        // 2: page tree
        val kids = (0 until pageCount).joinToString(" ") { "${3 + it * 2} 0 R" }
        startObject()
        w("2 0 obj\n<< /Type /Pages /Kids [$kids] /Count $pageCount >>\nendobj\n")

        // pages + content streams
        for ((pageIndex, lines) in pages.withIndex()) {
            val pageObj = 3 + pageIndex * 2
            val contentObj = pageObj + 1

            startObject()
            w(
                "$pageObj 0 obj\n" +
                    "<< /Type /Page /Parent 2 0 R " +
                    "/MediaBox [0 0 $PAGE_WIDTH $PAGE_HEIGHT] " +
                    "/Resources << /Font << /F1 $fontObj 0 R >> >> " +
                    "/Contents $contentObj 0 R >>\nendobj\n",
            )

            val stream = buildString {
                append("BT\n")
                append("/F1 $FONT_SIZE Tf\n")
                append("$LINE_HEIGHT TL\n")
                append("${MARGIN_X.toInt()} ${TOP_Y.toInt()} Td\n")
                for (line in lines) {
                    append("(${escapePdf(line)}) Tj\n")
                    append("T*\n")
                }
                append("ET\n")
            }
            startObject()
            w("$contentObj 0 obj\n<< /Length ${stream.length} >>\nstream\n")
            w(stream)
            w("endstream\nendobj\n")
        }

        // font
        startObject()
        w("$fontObj 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")

        val xrefOffset = out.size()
        val totalObjects = fontObj
        w("xref\n")
        w("0 ${totalObjects + 1}\n")
        w("0000000000 65535 f \n")
        for (offset in offsets) {
            w(String.format("%010d 00000 n \n", offset))
        }
        w("trailer\n<< /Size ${totalObjects + 1} /Root 1 0 R >>\n")
        w("startxref\n$xrefOffset\n%%EOF\n")

        return out.toByteArray()
    }

    private fun ascii(s: String): String = buildString(s.length) {
        for (ch in s) {
            when {
                ch.code in 32..126 -> append(ch)
                ch == '\n' || ch == '\r' || ch == '\t' -> append(ch)
                else -> append('?') // base-14 fonts cannot draw other scripts
            }
        }
    }

    private fun escapePdf(line: String): String = buildString(line.length) {
        for (ch in line) {
            when (ch) {
                '\\' -> append("\\\\")
                '(' -> append("\\(")
                ')' -> append("\\)")
                '\n', '\r', '\t' -> append(' ')
                else -> if (ch.code in 32..126) append(ch) else append('?')
            }
        }
    }
}
