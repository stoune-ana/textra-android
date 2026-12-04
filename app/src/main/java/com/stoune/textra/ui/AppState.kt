package com.stoune.textra.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.stoune.textra.core.OcrResult
import com.stoune.textra.core.Selection
import com.stoune.textra.core.TableBuilder
import com.stoune.textra.data.History
import com.stoune.textra.data.HistoryItem
import com.stoune.textra.export.Payload
import com.stoune.textra.ocr.ImageLoader
import com.stoune.textra.ocr.Lang
import com.stoune.textra.ocr.Ocr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class Screen { HOME, RESULT, HISTORY }

class AppState(private val ctx: Context) {
    private val scope: CoroutineScope = MainScope()
    private val ocr = Ocr(ctx)
    val history = History(ctx)
    private val prefs = ctx.getSharedPreferences("textra", Context.MODE_PRIVATE)

    var screen by mutableStateOf(Screen.HOME)
    var lang by mutableStateOf(runCatching { Lang.valueOf(prefs.getString("lang", "AUTO")!!) }.getOrDefault(Lang.AUTO))
        private set
    var bitmap by mutableStateOf<Bitmap?>(null); private set
    var result by mutableStateOf(OcrResult.EMPTY); private set
    /** Texte complet, modifiable à la main dans l'onglet « Texte ». */
    var text by mutableStateOf("")
    var selected by mutableStateOf(setOf<Int>())
    var busy by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null)
    var title by mutableStateOf(""); private set
    var items by mutableStateOf(history.list()); private set

    private var historyId: String? = null
    private var pdfUri: Uri? = null
    var pageCount by mutableIntStateOf(0); private set
    var page by mutableIntStateOf(0); private set
    private var job: Job? = null

    val edited get() = text != result.text
    val selectionText get() = Selection.textOf(result.words, selected)

    fun open(uri: Uri) {
        job?.cancel()
        job = scope.launch {
            busy = "Ouverture…"
            try {
                val name = displayName(uri)
                if (ImageLoader.isPdf(ctx, uri)) {
                    val count = withContext(Dispatchers.IO) { ImageLoader.pdfPageCount(ctx, uri) }
                    pdfUri = uri; pageCount = count; page = 0
                    val bmp = withContext(Dispatchers.IO) { ImageLoader.loadPdfPage(ctx, uri, 0) }
                    start(bmp, name)
                } else {
                    pdfUri = null; pageCount = 0; page = 0
                    val bmp = withContext(Dispatchers.IO) { ImageLoader.loadImage(ctx, uri) }
                    start(bmp, name)
                }
                recognize()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                busy = null
                message = e.message ?: "Impossible d'ouvrir ce fichier"
            }
        }
    }

    private fun start(bmp: Bitmap, name: String?) {
        historyId = UUID.randomUUID().toString()
        title = name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
            ?: ("Capture du " + SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date()))
        bitmap = bmp
        result = OcrResult.EMPTY; text = ""; selected = emptySet()
        screen = Screen.RESULT
    }

    private suspend fun recognize() {
        val bmp = bitmap ?: return
        busy = "Lecture du texte…"
        try {
            val r = ocr.recognize(bmp, lang)
            result = r; text = r.text; selected = emptySet()
            if (r.isEmpty) message = "Aucun texte trouvé. Essayez « ${Lang.ARABIC.label} » ou tournez l'image."
            else saveHistory()
        } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            message = "Erreur de lecture : ${e.message}"
        } finally { busy = null }
    }

    fun changeLang(l: Lang) {
        lang = l
        prefs.edit().putString("lang", l.name).apply()
        if (screen == Screen.RESULT && bitmap != null) relaunch()
    }

    fun rotate() {
        val b = bitmap ?: return
        bitmap = ImageLoader.rotate(b, 90f)
        relaunch()
    }

    fun goPage(i: Int) {
        val uri = pdfUri ?: return
        if (i !in 0 until pageCount || i == page) return
        job?.cancel()
        job = scope.launch {
            busy = "Page ${i + 1}…"
            try {
                val bmp = withContext(Dispatchers.IO) { ImageLoader.loadPdfPage(ctx, uri, i) }
                page = i; bitmap = bmp; selected = emptySet()
                recognize()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                busy = null; message = e.message
            }
        }
    }

    /** Lit toutes les pages du PDF et met le texte complet dans l'onglet « Texte ». */
    fun allPages(done: () -> Unit) {
        val uri = pdfUri ?: return
        job?.cancel()
        job = scope.launch {
            val sb = StringBuilder()
            try {
                for (i in 0 until pageCount) {
                    busy = "Page ${i + 1} / $pageCount…"
                    val bmp = withContext(Dispatchers.IO) { ImageLoader.loadPdfPage(ctx, uri, i) }
                    val r = ocr.recognize(bmp, lang)
                    if (sb.isNotEmpty()) sb.append("\n\n")
                    sb.append("— Page ${i + 1} —\n").append(r.text)
                    if (i != page) bmp.recycle()
                }
                text = sb.toString()
                saveHistory()
                done()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                message = e.message
            } finally { busy = null }
        }
    }

    private fun relaunch() {
        job?.cancel()
        job = scope.launch { recognize() }
    }

    fun openHistory(id: String) {
        scope.launch {
            busy = "Ouverture…"
            val data = withContext(Dispatchers.IO) { history.load(id) }
            busy = null
            if (data == null) { message = "Élément illisible"; return@launch }
            val (bmp, r, t) = data
            pdfUri = null; pageCount = 0; page = 0
            historyId = id
            title = items.firstOrNull { it.id == id }?.title ?: "Extraction"
            bitmap = bmp; result = r; text = t; selected = emptySet()
            screen = Screen.RESULT
        }
    }

    fun saveHistory() {
        val id = historyId ?: return
        val bmp = bitmap ?: return
        val r = result
        val t = text.takeIf { it != r.text }
        val ti = title
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { history.save(id, ti, bmp, r, t) } }
            items = history.list()
        }
    }

    fun deleteHistory(id: String) { history.delete(id); items = history.list() }
    fun clearHistory() { history.clear(); items = emptyList() }

    fun back(): Boolean = when (screen) {
        Screen.RESULT -> { if (!result.isEmpty) saveHistory(); job?.cancel(); busy = null; screen = Screen.HOME; true }
        Screen.HISTORY -> { screen = Screen.HOME; true }
        Screen.HOME -> false
    }

    /** Ce qu'on exporte : la sélection si [onlySelection], sinon tout le texte. */
    fun payload(onlySelection: Boolean): Payload {
        val sel = onlySelection && selected.isNotEmpty()
        val t = if (sel) selectionText else text
        val table = when {
            sel -> TableBuilder.fromText(t)
            !edited && pageCount <= 1 -> TableBuilder.fromLines(result.lines)
            else -> TableBuilder.fromText(t)
        }
        return Payload(title, t, bitmap, table)
    }

    private fun displayName(uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    fun dispose() { scope.cancel(); ocr.close() }
}
