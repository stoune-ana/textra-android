package com.stoune.textra.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlin.math.max
import kotlin.math.roundToInt

/** Ouvre une image (avec la bonne orientation) ou une page de PDF, en taille raisonnable. */
object ImageLoader {
    const val MAX_SIDE = 2800

    fun isPdf(ctx: Context, uri: Uri): Boolean {
        val type = ctx.contentResolver.getType(uri) ?: ""
        return type == "application/pdf" || uri.toString().lowercase().endsWith(".pdf")
    }

    fun loadImage(ctx: Context, uri: Uri): Bitmap {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // Attention : en mode « dimensions seulement », decodeStream renvoie toujours null
        val opened = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: false
        if (!opened) error("Fichier introuvable")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) error("Ce fichier n'est pas une image lisible")
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("Impossible de lire l'image")
        val rotation = runCatching {
            cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        }.getOrDefault(0)
        if (rotation != 0) bmp = rotate(bmp, rotation.toFloat())
        return fit(bmp)
    }

    fun pdfPageCount(ctx: Context, uri: Uri): Int =
        ctx.contentResolver.openFileDescriptor(uri, "r")?.use { fd -> PdfRenderer(fd).use { it.pageCount } }
            ?: error("PDF illisible")

    fun loadPdfPage(ctx: Context, uri: Uri, index: Int): Bitmap {
        val fd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: error("PDF illisible")
        return fd.use {
            PdfRenderer(it).use { r ->
                r.openPage(index.coerceIn(0, r.pageCount - 1)).use { page ->
                    // ~200 ppp : assez net pour l'OCR, sans exploser la mémoire
                    val scale = (MAX_SIDE.toFloat() / max(page.width, page.height)).coerceAtMost(3f)
                    val w = (page.width * scale).roundToInt().coerceAtLeast(1)
                    val h = (page.height * scale).roundToInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }

    fun rotate(src: Bitmap, deg: Float): Bitmap {
        val m = Matrix().apply { postRotate(deg) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun fit(bmp: Bitmap): Bitmap {
        val side = max(bmp.width, bmp.height)
        if (side <= MAX_SIDE) return bmp
        val s = MAX_SIDE.toFloat() / side
        return Bitmap.createScaledBitmap(bmp, (bmp.width * s).roundToInt(), (bmp.height * s).roundToInt(), true)
    }
}
