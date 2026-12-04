package com.stoune.textra

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.stoune.textra.core.Detect
import com.stoune.textra.export.Exporter
import com.stoune.textra.export.Format
import com.stoune.textra.export.Payload
import com.stoune.textra.ocr.ImageLoader
import com.stoune.textra.ocr.Lang
import com.stoune.textra.ocr.Ocr
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/** Tests sur un vrai Android (émulateur) : ouverture d'image, lecture du texte, exports. */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    /** Fabrique une image avec du texte et la donne à l'appli comme le ferait la galerie (content://). */
    private fun imageUri(lines: List<String>, name: String, bg: Int = Color.WHITE, fg: Int = Color.BLACK, size: Float = 90f): Uri {
        val bmp = Bitmap.createBitmap(1400, 220 + 150 * lines.size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(bg)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg; textSize = size; typeface = Typeface.DEFAULT_BOLD }
        lines.forEachIndexed { i, t -> c.drawText(t, 80f, 200f + 150f * i, p) }
        val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }

    @Test fun openImageFromContentUri() {
        val bmp = ImageLoader.loadImage(ctx, imageUri(listOf("Bonjour"), "open.jpg"))
        assertEquals(1400, bmp.width)
    }

    @Test fun readsFrenchText() = runBlocking {
        val bmp = ImageLoader.loadImage(ctx, imageUri(listOf("Bonjour TEXTRA", "Prix 2026"), "fr.jpg"))
        val r = Ocr(ctx).recognize(bmp, Lang.LATIN)
        assertTrue("Texte lu : ${r.text}", r.text.contains("TEXTRA"))
        assertTrue(r.words.size >= 4)
        assertTrue(r.words.all { it.box.w > 0 && it.box.r <= bmp.width + 5 })
    }

    @Test fun readsArabicText() = runBlocking {
        val bmp = ImageLoader.loadImage(ctx, imageUri(listOf("مرحبا بكم في المغرب"), "ar.jpg"))
        val r = Ocr(ctx).recognize(bmp, Lang.ARABIC)
        assertTrue("Texte lu : ${r.text}", Detect.hasArabic(r.text))
        assertTrue(r.words.isNotEmpty())
    }

    @Test fun autoModeFallsBackToArabic() = runBlocking {
        val bmp = ImageLoader.loadImage(ctx, imageUri(listOf("مرحبا بكم"), "auto.jpg"))
        val r = Ocr(ctx).recognize(bmp, Lang.AUTO)
        assertTrue("Texte lu : ${r.text}", Detect.hasArabic(r.text))
    }

    /** Le cas signalé : un vrai paragraphe arabe en mode Auto (le moteur latin y voyait du charabia). */
    @Test fun autoModeReadsLongArabicText() = runBlocking {
        val bmp = ImageLoader.loadImage(ctx, imageUri(listOf(
            "اللهم اجعل هذا اليوم مباركا",
            "وارزقنا الصحة والعافية",
            "جمعة مباركة على الجميع",
        ), "auto-long.jpg", size = 70f))
        val r = Ocr(ctx).recognize(bmp, Lang.AUTO)
        assertTrue("Texte lu : ${r.text}", Detect.arabicRatio(r.text) > 0.6f)
    }

    /** Texte clair sur fond vert foncé (comme les cartes de vœux). */
    @Test fun arabicLightTextOnDarkBackground() = runBlocking {
        val bmp = ImageLoader.loadImage(ctx, imageUri(listOf("والكتب الستة والأربعين"), "dark.jpg",
            bg = Color.rgb(20, 70, 50), fg = Color.rgb(235, 235, 220), size = 70f))
        val r = Ocr(ctx).recognize(bmp, Lang.AUTO)
        assertTrue("Texte lu : ${r.text}", Detect.arabicRatio(r.text) > 0.6f)
    }

    /** Une image en français doit rester en français en mode Auto. */
    @Test fun autoModeKeepsFrench() = runBlocking {
        val bmp = ImageLoader.loadImage(ctx, imageUri(listOf("Bonjour tout le monde", "Rendez-vous demain matin"), "auto-fr.jpg"))
        val r = Ocr(ctx).recognize(bmp, Lang.AUTO)
        assertTrue("Texte lu : ${r.text}", r.text.contains("Bonjour") && r.text.contains("demain"))
    }

    @Test fun exportsAreValid() {
        val bmp = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        val p = Payload("Essai", "Ligne 1\nسطر 2\n" + "Long texte. ".repeat(800), bmp, listOf(listOf("a", "1")))
        for (f in Format.entries) {
            val out = ByteArrayOutputStream()
            Exporter.write(f, p, out)
            val b = out.toByteArray()
            assertTrue("${f.name} vide", b.size > 20)
            when (f) {
                Format.PDF, Format.PDF_IMAGE -> assertEquals("%PDF", String(b, 0, 4))
                Format.DOCX, Format.XLSX -> assertEquals("PK", String(b, 0, 2))
                Format.TXT -> assertTrue(String(b).startsWith("Ligne 1"))
            }
        }
    }
}
