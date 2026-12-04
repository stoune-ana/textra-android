package com.stoune.textra.core

/**
 * Reconstitue un tableau (lignes × colonnes) à partir de la position des lignes de texte :
 * les morceaux à la même hauteur forment une rangée, triés de gauche à droite
 * (ou de droite à gauche pour l'arabe).
 */
object TableBuilder {
    fun fromLines(lines: List<OcrLine>): List<List<String>> {
        if (lines.isEmpty()) return emptyList()
        val sorted = lines.sortedBy { it.box.cy }
        val rows = mutableListOf<MutableList<OcrLine>>()
        for (l in sorted) {
            val row = rows.lastOrNull()
            if (row != null) {
                val rowCy = row.map { it.box.cy }.average().toFloat()
                val rowH = row.map { it.box.h }.average().toFloat()
                val tol = 0.5f * maxOf(rowH, l.box.h)
                if (kotlin.math.abs(l.box.cy - rowCy) <= tol) { row += l; continue }
            }
            rows += mutableListOf(l)
        }
        return rows.map { row ->
            val rtl = row.count { it.rtl } * 2 > row.size
            val ordered = if (rtl) row.sortedByDescending { it.box.r } else row.sortedBy { it.box.l }
            ordered.map { it.text.trim() }
        }
    }

    /** Pour un texte modifié à la main : colonnes séparées par tabulation, « | », « ; » ou 2 espaces et plus. */
    fun fromText(text: String): List<List<String>> =
        text.lines().filter { it.isNotBlank() }.map { line ->
            val sep = when {
                '\t' in line -> Regex("\t+")
                '|' in line -> Regex("\\s*\\|\\s*")
                ';' in line -> Regex("\\s*;\\s*")
                else -> Regex(" {2,}")
            }
            line.trim().split(sep).map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(line.trim()) }
        }
}
