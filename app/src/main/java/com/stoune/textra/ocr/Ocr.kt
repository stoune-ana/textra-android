package com.stoune.textra.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import com.googlecode.tesseract.android.TessBaseAPI
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.stoune.textra.core.Box
import com.stoune.textra.core.Detect
import com.stoune.textra.core.OcrLine
import com.stoune.textra.core.OcrResult
import com.stoune.textra.core.OcrWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** Langue de reconnaissance choisie par l'utilisateur. */
enum class Lang(val label: String) {
    AUTO("Auto"),
    LATIN("Français · Anglais"),
    ARABIC("Arabe · Mixte"),
}

class Ocr(private val ctx: Context) {
    private val mlkit by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val tessLock = Mutex()
    private var tess: TessBaseAPI? = null
    private var tessLangs = ""

    suspend fun recognize(bmp: Bitmap, lang: Lang): OcrResult = when (lang) {
        Lang.LATIN -> latin(bmp)
        Lang.ARABIC -> tesseract(bmp, "ara+fra+eng")
        Lang.AUTO -> {
            val r = latin(bmp)
            // Le modèle latin ne sait pas lire l'arabe : il invente des lettres latines, avec peu d'assurance.
            // Dans ce cas on relit avec le moteur arabe et on garde celui qui a trouvé de l'arabe.
            if (Detect.needsArabicCheck(r.words.map { it.text }, r.quality)) {
                val t = runCatching { tesseract(bmp, "ara+fra+eng") }.getOrNull()
                if (t != null && Detect.preferArabic(r.text, t.text)) t else r
            } else r
        }
    }

    private suspend fun latin(bmp: Bitmap): OcrResult {
        val text = mlkit.process(InputImage.fromBitmap(bmp, 0)).await()
        val lines = ArrayList<OcrLine>()
        val words = ArrayList<OcrWord>()
        var sure = 0
        var total = 0
        text.textBlocks.forEachIndexed { bi, block ->
            for (line in block.lines) {
                val lb = line.boundingBox ?: continue
                total++
                if (line.confidence >= 0.6f) sure++
                val li = lines.size
                lines += OcrLine(li, line.text, lb.toBox(), bi)
                for (el in line.elements) {
                    val eb = el.boundingBox ?: continue
                    words += OcrWord(words.size, el.text, eb.toBox(), li)
                }
            }
        }
        return OcrResult(bmp.width, bmp.height, lines, words, "ML Kit", if (total == 0) 0f else sure.toFloat() / total)
    }

    private suspend fun tesseract(src: Bitmap, langs: String): OcrResult = withContext(Dispatchers.Default) {
        tessLock.withLock {
            val api = tessFor(langs)
            // Tesseract est plus lent : on limite la taille, puis on remet les cadres à l'échelle
            val side = max(src.width, src.height)
            val s = if (side > 2200) 2200f / side else 1f
            val bmp = prepare(src, s)
            api.setImage(bmp)
            api.getUTF8Text()
            val back = 1f / s

            val lineBoxes = ArrayList<Pair<String, Box>>()
            api.resultIterator?.let { it ->
                it.begin()
                do {
                    val t = it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)?.trim()
                    val r = it.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                    if (!t.isNullOrEmpty() && r != null) lineBoxes += t to r.toBox().scaled(back)
                } while (it.next(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE))
                it.delete()
            }
            val blockBoxes = ArrayList<Box>()
            api.resultIterator?.let { it ->
                it.begin()
                do {
                    it.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_BLOCK)?.let { r -> blockBoxes += r.toBox().scaled(back) }
                } while (it.next(TessBaseAPI.PageIteratorLevel.RIL_BLOCK))
                it.delete()
            }
            val lines = lineBoxes.mapIndexed { i, (t, b) ->
                val block = blockBoxes.indexOfFirst { it.contains(b.cx, b.cy) }.coerceAtLeast(0)
                OcrLine(i, t, b, block)
            }
            val words = ArrayList<OcrWord>()
            api.resultIterator?.let { it ->
                it.begin()
                do {
                    val t = it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD)?.trim()
                    val r = it.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    if (!t.isNullOrEmpty() && r != null) {
                        val b = r.toBox().scaled(back)
                        val li = lines.indexOfFirst { l -> l.box.contains(b.cx, b.cy, 2f) }
                            .let { idx -> if (idx >= 0) idx else nearestLine(lines, b) }
                        words += OcrWord(words.size, t, b, li)
                    }
                } while (it.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
                it.delete()
            }
            api.clear()
            bmp.recycle()
            OcrResult(src.width, src.height, lines, words, "Tesseract")
        }
    }

    /**
     * Prépare l'image pour Tesseract : niveaux de gris, contraste renforcé,
     * et inversion si le texte est clair sur fond sombre (cartes, fonds verts…).
     */
    private fun prepare(src: Bitmap, s: Float): Bitmap {
        val w = (src.width * s).toInt().coerceAtLeast(1)
        val h = (src.height * s).toInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val gray = ColorMatrix().apply { setSaturation(0f) }
        Canvas(out).drawBitmap(src, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(gray) })
        // Luminosité moyenne (échantillonnée)
        var sum = 0L; var n = 0
        val step = maxOf(1, minOf(w, h) / 60)
        for (y in 0 until h step step) for (x in 0 until w step step) { sum += out.getPixel(x, y) and 0xFF; n++ }
        val dark = n > 0 && sum / n < 110
        val k = 1.35f
        val t = if (dark) 255f * k - (255f * k - 255f) / 2f else -(255f * k - 255f) / 2f
        val a = if (dark) -k else k
        val m = ColorMatrix(floatArrayOf(
            a, 0f, 0f, 0f, t,
            0f, a, 0f, 0f, t,
            0f, 0f, a, 0f, t,
            0f, 0f, 0f, 1f, 0f,
        ))
        val res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(res).drawBitmap(out, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
        out.recycle()
        return res
    }

    private fun nearestLine(lines: List<OcrLine>, b: Box): Int =
        lines.minByOrNull { kotlin.math.abs(it.box.cy - b.cy) }?.index ?: 0

    private fun tessFor(langs: String): TessBaseAPI {
        tess?.let { if (tessLangs == langs) return it }
        tess?.recycle()
        val dir = File(ctx.filesDir, "tesseract")
        val data = File(dir, "tessdata").apply { mkdirs() }
        for (l in langs.split('+')) {
            val f = File(data, "$l.traineddata")
            val asset = "tessdata/$l.traineddata"
            val size = runCatching { ctx.assets.openFd(asset).use { it.length } }.getOrDefault(-1L)
            if (!f.exists() || (size > 0 && f.length() != size)) {
                ctx.assets.open(asset).use { input -> f.outputStream().use { input.copyTo(it) } }
            }
        }
        val api = TessBaseAPI()
        if (!api.init(dir.absolutePath, langs)) { api.recycle(); error("Moteur arabe indisponible") }
        tess = api; tessLangs = langs
        return api
    }

    fun close() {
        runCatching { mlkit.close() }
        tess?.recycle(); tess = null
    }
}

private fun Rect.toBox() = Box(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
