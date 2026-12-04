package com.stoune.textra.ocr

import android.content.Context
import android.graphics.Bitmap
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
            // Le modèle latin ne lit pas l'arabe : s'il ne trouve presque rien, on essaie Tesseract
            if (Detect.wordCount(r.text) < 3 || looksGarbled(r)) {
                val t = runCatching { tesseract(bmp, "ara+fra+eng") }.getOrNull()
                if (t != null && t.text.length > r.text.length) t else r
            } else r
        }
    }

    /** Beaucoup de « mots » d'une seule lettre = souvent de l'arabe mal lu par le modèle latin. */
    private fun looksGarbled(r: OcrResult): Boolean {
        if (r.words.size < 8) return false
        val tiny = r.words.count { it.text.length <= 1 }
        return tiny * 2 > r.words.size
    }

    private suspend fun latin(bmp: Bitmap): OcrResult {
        val text = mlkit.process(InputImage.fromBitmap(bmp, 0)).await()
        val lines = ArrayList<OcrLine>()
        val words = ArrayList<OcrWord>()
        text.textBlocks.forEachIndexed { bi, block ->
            for (line in block.lines) {
                val lb = line.boundingBox ?: continue
                val li = lines.size
                lines += OcrLine(li, line.text, lb.toBox(), bi)
                for (el in line.elements) {
                    val eb = el.boundingBox ?: continue
                    words += OcrWord(words.size, el.text, eb.toBox(), li)
                }
            }
        }
        return OcrResult(bmp.width, bmp.height, lines, words, "ML Kit")
    }

    private suspend fun tesseract(src: Bitmap, langs: String): OcrResult = withContext(Dispatchers.Default) {
        tessLock.withLock {
            val api = tessFor(langs)
            // Tesseract est plus lent : on limite la taille, puis on remet les cadres à l'échelle
            val side = max(src.width, src.height)
            val s = if (side > 2200) 2200f / side else 1f
            val bmp = if (s < 1f) Bitmap.createScaledBitmap(src, (src.width * s).toInt(), (src.height * s).toInt(), true) else src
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
            if (bmp !== src) bmp.recycle()
            OcrResult(src.width, src.height, lines, words, "Tesseract")
        }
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
