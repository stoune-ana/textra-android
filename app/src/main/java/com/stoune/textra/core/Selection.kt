package com.stoune.textra.core

import kotlin.math.max
import kotlin.math.min

object Selection {
    /** Texte des mots choisis, dans l'ordre de lecture ; retour à la ligne entre deux lignes. */
    fun textOf(words: List<OcrWord>, selected: Set<Int>): String {
        val sb = StringBuilder()
        var lastLine = -1
        for (w in words.filter { it.index in selected }.sortedBy { it.index }) {
            if (lastLine != -1) sb.append(if (w.line != lastLine) '\n' else ' ')
            sb.append(w.text)
            lastLine = w.line
        }
        return sb.toString()
    }

    /** Tous les mots entre deux mots (inclus), comme quand on glisse le doigt. */
    fun range(a: Int, b: Int): Set<Int> = (min(a, b)..max(a, b)).toSet()

    /** Mot sous le doigt (x, y en pixels image) ; [pad] = tolérance autour du mot. */
    fun hit(words: List<OcrWord>, x: Float, y: Float, pad: Float): OcrWord? {
        words.firstOrNull { it.box.contains(x, y) }?.let { return it }
        return words.filter { it.box.contains(x, y, pad) }
            .minByOrNull { (it.box.cx - x) * (it.box.cx - x) + (it.box.cy - y) * (it.box.cy - y) }
    }

    /** Sélectionne une ligne entière (double appui). */
    fun lineOf(words: List<OcrWord>, word: OcrWord): Set<Int> =
        words.filter { it.line == word.line }.map { it.index }.toSet()
}
