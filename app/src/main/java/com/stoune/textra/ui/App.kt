package com.stoune.textra.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.stoune.textra.export.Exporter
import com.stoune.textra.export.Format
import java.io.File

@Composable
fun App(state: AppState, speak: (String) -> Unit) {
    val ctx = LocalContext.current
    val toast: (String) -> Unit = { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() }

    LaunchedEffect(state.message) {
        state.message?.let { toast(it); state.message = null }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(state::open)
    }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) cameraUri?.let(state::open)
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(state::open)
    }

    // Enregistrement d'un export à l'endroit choisi (Téléchargements, Drive…)
    var pending by remember { mutableStateOf<Pair<Format, Boolean>?>(null) }
    val onCreated: (Uri?) -> Unit = { uri ->
        val p = pending
        if (uri != null && p != null) {
            runCatching { Exporter.saveTo(ctx, uri, p.first, state.payload(p.second)) }
                .onSuccess { toast("${p.first.label} enregistré") }
                .onFailure { toast("Échec : ${it.message}") }
        }
        pending = null
    }
    val saveLaunchers = mapOf(
        "text/plain" to rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Format.TXT.mime), onCreated),
        "application/pdf" to rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Format.PDF.mime), onCreated),
        Format.DOCX.mime to rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Format.DOCX.mime), onCreated),
        Format.XLSX.mime to rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Format.XLSX.mime), onCreated),
    )

    BackHandler(enabled = state.screen != Screen.HOME) { state.back() }

    AnimatedContent(state.screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { s ->
        when (s) {
            Screen.HOME -> HomeScreen(
                state,
                onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onCamera = {
                    val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
                    val f = File(dir, "photo_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                    cameraUri = uri
                    runCatching { camera.launch(uri) }.onFailure { toast("Appareil photo indisponible") }
                },
                onFile = { file.launch(arrayOf("image/*", "application/pdf")) },
            )
            Screen.RESULT -> ResultScreen(
                state,
                onSave = { f, sel ->
                    pending = f to sel
                    saveLaunchers[f.mime]?.launch(Exporter.fileName(state.payload(sel), f))
                },
                onSpeak = speak,
                toast = toast,
            )
            Screen.HISTORY -> HistoryScreen(state)
        }
    }
}
