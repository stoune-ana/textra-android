package com.stoune.textra.core

/** Repère les éléments utiles dans le texte : liens, e-mails, téléphones. */
object Detect {
    enum class Kind { LINK, EMAIL, PHONE }
    data class Item(val kind: Kind, val value: String)

    private val email = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val link = Regex("""(?i)\b(?:https?://|www\.)[^\s<>"']+""")
    private val phone = Regex("""(?<![\w+])(?:\+|00)?\d[\d .\-]{7,16}\d(?!\w)""")

    fun items(text: String): List<Item> {
        val out = LinkedHashSet<Item>()
        val emails = email.findAll(text).map { it.value }.toList()
        emails.forEach { out += Item(Kind.EMAIL, it) }
        link.findAll(text).forEach { out += Item(Kind.LINK, it.value.trimEnd('.', ',', ';', ')', ':')) }
        phone.findAll(text).forEach { m ->
            val digits = m.value.count { it.isDigit() }
            if (digits in 9..15 && emails.none { m.value in it }) out += Item(Kind.PHONE, m.value.trim())
        }
        return out.toList()
    }

    /** Vrai si le texte contient surtout de l'écriture arabe (droite à gauche). */
    fun isRtl(text: String): Boolean {
        var rtl = 0; var ltr = 0
        for (c in text) {
            when (Character.getDirectionality(c)) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> rtl++
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltr++
            }
        }
        return rtl > ltr
    }

    fun hasArabic(text: String) = text.any { it in '؀'..'ۿ' || it in 'ݐ'..'ݿ' }

    fun wordCount(text: String) = text.split(Regex("\\s+")).count { it.isNotBlank() }
}
