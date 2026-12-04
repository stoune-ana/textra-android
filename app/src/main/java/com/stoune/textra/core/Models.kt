package com.stoune.textra.core

/** Rectangle dans les coordonnées de l'image (pixels). */
data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
    val cx get() = (l + r) / 2f
    val cy get() = (t + b) / 2f
    val h get() = b - t
    val w get() = r - l
    fun contains(x: Float, y: Float, pad: Float = 0f) =
        x >= l - pad && x <= r + pad && y >= t - pad && y <= b + pad
    fun scaled(s: Float) = Box(l * s, t * s, r * s, b * s)
}

/** Un mot reconnu ; [index] = ordre de lecture, [line] = numéro de ligne. */
data class OcrWord(val index: Int, val text: String, val box: Box, val line: Int)

data class OcrLine(val index: Int, val text: String, val box: Box, val block: Int) {
    val rtl get() = Detect.isRtl(text)
}

data class OcrResult(
    val width: Int,
    val height: Int,
    val lines: List<OcrLine>,
    val words: List<OcrWord>,
    val engine: String,
    /** Part des lignes lues avec assurance (1 = tout est sûr). */
    val quality: Float = 1f,
) {
    /** Texte complet : les lignes, avec une ligne vide entre deux blocs. */
    val text: String by lazy {
        val sb = StringBuilder()
        var lastBlock = -1
        for (l in lines) {
            if (sb.isNotEmpty()) sb.append(if (l.block != lastBlock) "\n\n" else "\n")
            sb.append(l.text)
            lastBlock = l.block
        }
        sb.toString()
    }
    val isEmpty get() = words.isEmpty()

    companion object {
        val EMPTY = OcrResult(0, 0, emptyList(), emptyList(), "")
    }
}
