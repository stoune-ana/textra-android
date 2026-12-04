package com.stoune.textra.core

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Écrit un classeur Excel (.xlsx) ; les nombres deviennent de vrais nombres (calculables). */
object XlsxWriter {
    fun write(out: OutputStream, rows: List<List<String>>, sheet: String = "Texte") {
        val zip = ZipOutputStream(out)
        fun put(name: String, content: String) {
            zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray(Charsets.UTF_8)); zip.closeEntry()
        }
        put("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
        put("_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
        put("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="${Xml.esc(safeSheet(sheet))}" sheetId="1" r:id="rId1"/></sheets></workbook>""")
        put("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
        put("xl/worksheets/sheet1.xml", sheetXml(rows))
        zip.finish()
    }

    internal fun sheetXml(rows: List<List<String>>): String {
        val rtl = rows.flatten().joinToString(" ").let { Detect.isRtl(it) }
        val maxCols = rows.maxOfOrNull { it.size } ?: 0
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        if (rtl) sb.append("""<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>""")
        if (maxCols > 0) {
            sb.append("<cols>")
            for (c in 0 until maxCols) {
                val len = rows.maxOf { it.getOrNull(c)?.length ?: 0 }.coerceIn(8, 60)
                sb.append("<col min=\"${c + 1}\" max=\"${c + 1}\" width=\"${len + 2}\" customWidth=\"1\"/>")
            }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")
        rows.forEachIndexed { r, row ->
            sb.append("<row r=\"${r + 1}\">")
            row.forEachIndexed { c, v ->
                val ref = col(c) + (r + 1)
                val num = number(v)
                if (num != null) sb.append("<c r=\"$ref\"><v>$num</v></c>")
                else sb.append("<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${Xml.esc(v)}</t></is></c>")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    /** 0 → A, 25 → Z, 26 → AA… */
    fun col(i: Int): String {
        var n = i + 1; val sb = StringBuilder()
        while (n > 0) { val m = (n - 1) % 26; sb.insert(0, ('A' + m)); n = (n - 1) / 26 }
        return sb.toString()
    }

    /** « 1 234,50 » → 1234.50 ; garde en texte les codes à zéro initial (téléphones, matricules). */
    fun number(raw: String): String? {
        var s = raw.trim().replace(' ', ' ').replace(' ', ' ')
        if (s.isEmpty() || s.length > 18) return null
        if (!Regex("""^-?[\d ]+([.,]\d+)?$""").matches(s)) return null
        s = s.replace(" ", "")
        val digitsBeforeSep = s.trimStart('-').takeWhile { it.isDigit() }
        if (digitsBeforeSep.length > 1 && digitsBeforeSep.startsWith("0")) return null
        s = s.replace(',', '.')
        return s.toBigDecimalOrNull()?.toPlainString()
    }

    private fun safeSheet(s: String) = s.replace(Regex("""[\\/?*\[\]:]"""), " ").take(31).ifBlank { "Texte" }
}
