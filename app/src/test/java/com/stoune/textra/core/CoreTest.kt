package com.stoune.textra.core

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class CoreTest {
    private fun word(i: Int, t: String, l: Float, top: Float, line: Int) =
        OcrWord(i, t, Box(l, top, l + 40f, top + 20f), line)

    private val words = listOf(
        word(0, "Bonjour", 0f, 0f, 0), word(1, "tout", 50f, 0f, 0), word(2, "le", 100f, 0f, 0),
        word(3, "monde", 0f, 40f, 1), word(4, "!", 50f, 40f, 1),
    )

    // ---------- Sélection ----------
    @Test fun selection_keepsReadingOrderAndLineBreaks() {
        assertEquals("Bonjour tout\nmonde", Selection.textOf(words, setOf(3, 1, 0)))
    }
    @Test fun selection_emptyGivesEmptyText() = assertEquals("", Selection.textOf(words, emptySet()))
    @Test fun range_worksInBothDirections() {
        assertEquals(setOf(1, 2, 3), Selection.range(3, 1))
        assertEquals(setOf(2), Selection.range(2, 2))
    }
    @Test fun hit_exactThenTolerance() {
        assertEquals(1, Selection.hit(words, 60f, 10f, 5f)?.index)
        assertEquals(1, Selection.hit(words, 92f, 10f, 5f)?.index)   // juste à droite de « tout »
        assertNull(Selection.hit(words, 500f, 500f, 5f))
    }
    @Test fun lineOf_selectsWholeLine() = assertEquals(setOf(0, 1, 2), Selection.lineOf(words, words[1]))

    // ---------- Résultat ----------
    @Test fun result_textSeparatesBlocks() {
        val r = OcrResult(100, 100, listOf(
            OcrLine(0, "Titre", Box(0f, 0f, 10f, 10f), 0),
            OcrLine(1, "Ligne A", Box(0f, 20f, 10f, 30f), 1),
            OcrLine(2, "Ligne B", Box(0f, 40f, 10f, 50f), 1),
        ), emptyList(), "test")
        assertEquals("Titre\n\nLigne A\nLigne B", r.text)
        assertTrue(r.isEmpty)
    }

    // ---------- Détection ----------
    @Test fun detect_findsLinksEmailsPhones() {
        val items = Detect.items("Écrivez à contact@cig.ma ou www.exemple.com, tél +212 6 12 34 56 78. Prix 2026.")
        assertTrue(items.contains(Detect.Item(Detect.Kind.EMAIL, "contact@cig.ma")))
        assertTrue(items.contains(Detect.Item(Detect.Kind.LINK, "www.exemple.com")))
        assertTrue(items.any { it.kind == Detect.Kind.PHONE && it.value.startsWith("+212") })
        assertFalse(items.any { it.value == "2026" })
    }
    @Test fun detect_nothingInPlainText() = assertTrue(Detect.items("Juste du texte simple.").isEmpty())
    @Test fun detect_rtl() {
        assertTrue(Detect.isRtl("مرحبا بكم في المغرب"))
        assertFalse(Detect.isRtl("Bonjour le Maroc"))
        assertTrue(Detect.hasArabic("Prix : ٢٠ درهم"))
    }
    @Test fun auto_checksArabicWhenLatinIsUnsure() {
        assertTrue(Detect.needsArabicCheck(listOf("a", "b"), 1f))                          // presque rien
        assertTrue(Detect.needsArabicCheck(listOf("lal", "ylg", "Jl", "aJl"), 0.3f))         // charabia peu sûr
        assertFalse(Detect.needsArabicCheck(listOf("Bonjour", "tout", "le", "monde"), 0.95f))
    }
    @Test fun auto_prefersArabicOnlyIfReallyArabic() {
        assertTrue(Detect.preferArabic("lal ylg Jl aJl", "مرحبا بكم في المغرب"))
        assertFalse(Detect.preferArabic("Bonjour le monde", "Bonjour le monde"))
        assertFalse(Detect.preferArabic("Bonjour le monde entier", "Bonjour le monde entier ب"))
        assertTrue(Detect.preferArabic("", "abc"))
        assertEquals(1f, Detect.arabicRatio("سلام"), 0.001f)
        assertEquals(0f, Detect.arabicRatio("123"), 0.001f)
    }
    @Test fun wordCount() {
        assertEquals(3, Detect.wordCount("  un  deux\ntrois "))
        assertEquals(0, Detect.wordCount("   "))
    }

    // ---------- Tableau ----------
    @Test fun table_groupsLinesOnSameRow() {
        val lines = listOf(
            OcrLine(0, "Nom", Box(0f, 0f, 50f, 20f), 0),
            OcrLine(1, "Prix", Box(200f, 2f, 250f, 22f), 1),
            OcrLine(2, "Pain", Box(0f, 40f, 50f, 60f), 0),
            OcrLine(3, "2,50", Box(200f, 41f, 250f, 61f), 1),
        )
        assertEquals(listOf(listOf("Nom", "Prix"), listOf("Pain", "2,50")), TableBuilder.fromLines(lines))
    }
    @Test fun table_arabicRowsReadRightToLeft() {
        val lines = listOf(
            OcrLine(0, "السعر", Box(0f, 0f, 50f, 20f), 0),
            OcrLine(1, "الاسم", Box(200f, 0f, 250f, 20f), 1),
        )
        assertEquals(listOf(listOf("الاسم", "السعر")), TableBuilder.fromLines(lines))
    }
    @Test fun table_fromTextSeparators() {
        val t = TableBuilder.fromText("A\tB\nC | D\nE;F\nG    H\n\nseul")
        assertEquals(listOf(listOf("A", "B"), listOf("C", "D"), listOf("E", "F"), listOf("G", "H"), listOf("seul")), t)
    }
    @Test fun table_empty() = assertTrue(TableBuilder.fromLines(emptyList()).isEmpty())

    // ---------- XML ----------
    @Test fun xml_escapesAndStripsControlChars() =
        assertEquals("a &lt;b&gt; &amp; &quot;c&quot;", Xml.esc("a <b> & \"c\"\u0001"))

    // ---------- Excel ----------
    @Test fun xlsx_columnLetters() {
        assertEquals("A", XlsxWriter.col(0)); assertEquals("Z", XlsxWriter.col(25))
        assertEquals("AA", XlsxWriter.col(26)); assertEquals("AZ", XlsxWriter.col(51)); assertEquals("BA", XlsxWriter.col(52))
    }
    @Test fun xlsx_numbers() {
        assertEquals("1234.50", XlsxWriter.number("1 234,50"))
        assertEquals("12.5", XlsxWriter.number("12.5"))
        assertEquals("0.5", XlsxWriter.number("0,5"))
        assertEquals("-3", XlsxWriter.number("-3"))
        assertNull(XlsxWriter.number("0612345678"))   // téléphone : reste du texte
        assertNull(XlsxWriter.number("abc"))
        assertNull(XlsxWriter.number(""))
        assertNull(XlsxWriter.number("1.234.567"))
    }
    @Test fun xlsx_fileIsValidZipWithAllParts() {
        val out = ByteArrayOutputStream()
        XlsxWriter.write(out, listOf(listOf("Nom", "Prix"), listOf("Pain <frais>", "2,50")))
        val parts = unzip(out.toByteArray())
        assertEquals(setOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/worksheets/sheet1.xml"), parts.keys)
        val sheet = parts.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("Pain &lt;frais&gt;"))
        assertTrue(sheet.contains("<c r=\"B2\"><v>2.50</v></c>"))
        assertFalse(sheet.contains("rightToLeft"))
    }
    @Test fun xlsx_arabicSheetIsRtl() =
        assertTrue(XlsxWriter.sheetXml(listOf(listOf("الاسم", "السعر"))).contains("rightToLeft=\"1\""))

    // ---------- Word ----------
    @Test fun docx_fileIsValidZip() {
        val out = ByteArrayOutputStream()
        DocxWriter.write(out, "Titre", "Ligne 1\n\nسطر عربي & <x>")
        val parts = unzip(out.toByteArray())
        assertEquals(setOf("[Content_Types].xml", "_rels/.rels", "word/document.xml"), parts.keys)
        val doc = parts.getValue("word/document.xml")
        assertTrue(doc.contains(">Titre</w:t>"))
        assertTrue(doc.contains("<w:bidi/>"))                  // paragraphe arabe à droite
        assertTrue(doc.contains("سطر عربي &amp; &lt;x&gt;"))
        assertEquals(4, Regex("<w:p>").findAll(doc).count())   // titre + 3 lignes (dont la vide)
    }

    private fun unzip(bytes: ByteArray): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        ZipInputStream(bytes.inputStream()).use { z ->
            while (true) { val e = z.nextEntry ?: break; m[e.name] = z.readBytes().toString(Charsets.UTF_8) }
        }
        return m
    }
}
