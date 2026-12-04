package com.stoune.textra

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.stoune.textra.core.Detect
import com.stoune.textra.ui.App
import com.stoune.textra.ui.AppState
import com.stoune.textra.ui.TextraTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var state: AppState
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        state = AppState(applicationContext)
        setContent { TextraTheme { App(state, ::speak) } }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** Fichier reçu par « Partager » ou « Ouvrir avec ». */
    private fun handle(i: Intent?) {
        val uri: Uri? = when (i?.action) {
            Intent.ACTION_SEND ->
                if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            Intent.ACTION_VIEW -> i.data
            else -> null
        }
        // On n'accepte que des fichiers fournis par une autre appli (content://), jamais un chemin brut
        if (uri != null && uri.scheme == "content") state.open(uri)
    }

    private fun speak(text: String) {
        val locale = if (Detect.hasArabic(text)) Locale("ar") else if (looksEnglish(text)) Locale.ENGLISH else Locale.FRENCH
        val t = tts
        if (t == null) {
            tts = TextToSpeech(this) { st ->
                if (st == TextToSpeech.SUCCESS) { tts?.language = locale; tts?.speak(text.take(3900), TextToSpeech.QUEUE_FLUSH, null, "textra") }
            }
        } else {
            if (t.isSpeaking) { t.stop(); return }
            t.language = locale
            t.speak(text.take(3900), TextToSpeech.QUEUE_FLUSH, null, "textra")
        }
    }

    private fun looksEnglish(t: String): Boolean {
        val w = t.lowercase().split(Regex("\\W+"))
        val en = w.count { it in setOf("the", "and", "is", "of", "to", "with", "you", "for") }
        val fr = w.count { it in setOf("le", "la", "les", "et", "est", "des", "du", "une", "pour") }
        return en > fr
    }

    override fun onDestroy() {
        tts?.shutdown()
        if (isFinishing) state.dispose()
        super.onDestroy()
    }
}
