package com.stoune.textra.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.stoune.textra.core.DocxWriter
import com.stoune.textra.core.XlsxWriter
import java.io.File
import java.io.OutputStream

enum class Format(val label: String, val ext: String, val mime: String) {
    TXT("Texte brut", "txt", "text/plain"),
    PDF("PDF (texte)", "pdf", "application/pdf"),
    PDF_IMAGE("PDF (image + texte)", "pdf", "application/pdf"),
    DOCX("Word", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    XLSX("Excel", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
}

/** Ce qu'on exporte : le texte, l'image source, et le tableau pour Excel. */
class Payload(val title: String, val text: String, val image: Bitmap?, val table: List<List<String>>)

object Exporter {
    fun write(f: Format, p: Payload, out: OutputStream) {
        when (f) {
            Format.TXT -> out.write(p.text.toByteArray(Charsets.UTF_8))
            Format.PDF -> pdf(p.text, null, out)
            Format.PDF_IMAGE -> pdf(p.text, p.image, out)
            Format.DOCX -> DocxWriter.write(out, null, p.text)
            Format.XLSX -> XlsxWriter.write(out, p.table)
        }
        out.flush()
    }

    fun fileName(p: Payload, f: Format): String {
        val base = p.title.replace(Regex("""[^\p{L}\p{N} _\-]"""), "").trim().take(40).ifBlank { "Textra" }
        return "$base.${f.ext}"
    }

    /** Écrit dans le cache puis ouvre le menu « Partager » (WhatsApp, Gmail, Drive…). */
    fun share(ctx: Context, f: Format, p: Payload) {
        val dir = File(ctx.cacheDir, "exports").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(dir, fileName(p, f))
        file.outputStream().use { write(f, p, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = f.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, p.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Partager ${f.label}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun saveTo(ctx: Context, uri: Uri, f: Format, p: Payload) {
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { write(f, p, it) } ?: error("Écriture impossible")
    }

    fun copy(ctx: Context, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("TEXTRA", text))
    }

    /** Envoie le texte vers une appli de notes (Keep, Samsung Notes, OneNote…). */
    fun toNotes(ctx: Context, title: String, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TITLE, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        ctx.startActivity(Intent.createChooser(send, "Envoyer vers Notes").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** PDF A4 ; l'arabe s'affiche de droite à gauche automatiquement. */
    private fun pdf(text: String, image: Bitmap?, out: OutputStream) {
        val doc = PdfDocument()
        val w = 595; val h = 842; val m = 48
        var pageNo = 1
        if (image != null) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo++).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)
            val s = minOf((w - 2f * m) / image.width, (h - 2f * m) / image.height)
            val dw = (image.width * s).toInt(); val dh = (image.height * s).toInt()
            val left = (w - dw) / 2; val top = (h - dh) / 2
            c.drawBitmap(image, null, Rect(left, top, left + dw, top + dh), null)
            doc.finishPage(page)
        }
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f; color = Color.BLACK }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, w - 2 * m)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .build()
        val usable = h - 2 * m
        var line = 0
        do {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo++).create())
            val c = page.canvas
            val top = layout.getLineTop(line)
            var last = line
            while (last + 1 < layout.lineCount && layout.getLineBottom(last + 1) - top <= usable) last++
            val bottom = layout.getLineBottom(last)
            c.save()
            c.translate(m.toFloat(), (m - top).toFloat())
            c.clipRect(0, top, w - 2 * m, bottom)
            layout.draw(c)
            c.restore()
            doc.finishPage(page)
            line = last + 1
        } while (line < layout.lineCount)
        doc.writeTo(out)
        doc.close()
    }
}
