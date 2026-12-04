package com.stoune.textra.core

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Écrit un vrai document Word (.docx), lisible par Word, WPS, Google Docs, LibreOffice. */
object DocxWriter {
    fun write(out: OutputStream, title: String?, text: String) {
        val zip = ZipOutputStream(out)
        fun put(name: String, content: String) {
            zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray(Charsets.UTF_8)); zip.closeEntry()
        }
        put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""")
        put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
        put("word/document.xml", document(title, text))
        zip.finish()
    }

    internal fun document(title: String?, text: String): String {
        val body = StringBuilder()
        if (!title.isNullOrBlank()) body.append(paragraph(title, bold = true, size = 32))
        for (line in text.split('\n')) body.append(paragraph(line.trimEnd('\r'), bold = false, size = 22))
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body></w:document>"""
    }

    private fun paragraph(line: String, bold: Boolean, size: Int): String {
        val rtl = Detect.isRtl(line)
        val pPr = if (rtl) "<w:pPr><w:bidi/><w:jc w:val=\"right\"/></w:pPr>" else ""
        if (line.isEmpty()) return "<w:p>$pPr</w:p>"
        val rPr = buildString {
            append("<w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Arial\"/>")
            if (bold) append("<w:b/><w:bCs/>")
            if (rtl) append("<w:rtl/>")
            append("<w:sz w:val=\"$size\"/><w:szCs w:val=\"$size\"/></w:rPr>")
        }
        return "<w:p>$pPr<w:r>$rPr<w:t xml:space=\"preserve\">${Xml.esc(line)}</w:t></w:r></w:p>"
    }
}
