package com.stoune.textra.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.stoune.textra.core.Box
import com.stoune.textra.core.OcrLine
import com.stoune.textra.core.OcrResult
import com.stoune.textra.core.OcrWord
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryItem(val id: String, val date: Long, val title: String, val preview: String, val engine: String)

/** Historique local (dans l'appli uniquement) : image réduite + texte + position des mots. */
class History(ctx: Context) {
    private val dir = File(ctx.filesDir, "history").apply { mkdirs() }

    fun list(): List<HistoryItem> =
        dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            runCatching {
                val o = JSONObject(f.readText())
                HistoryItem(o.getString("id"), o.getLong("date"), o.optString("title"),
                    o.optString("text").take(160), o.optString("engine"))
            }.getOrNull()
        }.sortedByDescending { it.date }

    fun save(id: String, title: String, bmp: Bitmap, result: OcrResult, editedText: String?) {
        File(dir, "$id.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        val o = JSONObject()
            .put("id", id).put("date", System.currentTimeMillis()).put("title", title)
            .put("engine", result.engine).put("w", result.width).put("h", result.height)
            .put("text", editedText ?: result.text)
            .put("lines", JSONArray().apply {
                result.lines.forEach { put(JSONObject().put("t", it.text).put("k", it.block).put("b", box(it.box))) }
            })
            .put("words", JSONArray().apply {
                result.words.forEach { put(JSONObject().put("t", it.text).put("l", it.line).put("b", box(it.box))) }
            })
        File(dir, "$id.json").writeText(o.toString())
    }

    fun load(id: String): Triple<Bitmap, OcrResult, String>? = runCatching {
        val o = JSONObject(File(dir, "$id.json").readText())
        val bmp = BitmapFactory.decodeFile(File(dir, "$id.jpg").absolutePath) ?: return null
        val la = o.getJSONArray("lines")
        val lines = (0 until la.length()).map { i ->
            val l = la.getJSONObject(i); OcrLine(i, l.getString("t"), unbox(l.getJSONArray("b")), l.getInt("k"))
        }
        val wa = o.getJSONArray("words")
        val words = (0 until wa.length()).map { i ->
            val w = wa.getJSONObject(i); OcrWord(i, w.getString("t"), unbox(w.getJSONArray("b")), w.getInt("l"))
        }
        // L'image enregistrée peut être plus petite : on remet les cadres à son échelle
        val s = bmp.width.toFloat() / o.getInt("w").coerceAtLeast(1)
        val res = OcrResult(bmp.width, bmp.height,
            lines.map { it.copy(box = it.box.scaled(s)) }, words.map { it.copy(box = it.box.scaled(s)) },
            o.optString("engine"))
        Triple(bmp, res, o.optString("text"))
    }.getOrNull()

    fun thumb(id: String): File = File(dir, "$id.jpg")

    fun delete(id: String) { File(dir, "$id.json").delete(); File(dir, "$id.jpg").delete() }

    fun clear() { dir.listFiles()?.forEach { it.delete() } }

    private fun box(b: Box) = JSONArray().put(b.l.toDouble()).put(b.t.toDouble()).put(b.r.toDouble()).put(b.b.toDouble())
    private fun unbox(a: JSONArray) = Box(a.getDouble(0).toFloat(), a.getDouble(1).toFloat(), a.getDouble(2).toFloat(), a.getDouble(3).toFloat())
}
