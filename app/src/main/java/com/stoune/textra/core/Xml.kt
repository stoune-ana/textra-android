package com.stoune.textra.core

object Xml {
    /** Échappe le texte et retire les caractères interdits en XML (sinon Word/Excel refusent le fichier). */
    fun esc(s: String): String {
        val sb = StringBuilder(s.length + 16)
        for (c in s) {
            when {
                c == '&' -> sb.append("&amp;")
                c == '<' -> sb.append("&lt;")
                c == '>' -> sb.append("&gt;")
                c == '"' -> sb.append("&quot;")
                c == '\t' || c == '\n' || c == '\r' -> sb.append(c)
                c < ' ' || c == '￾' || c == '￿' -> {}
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }
}
