package com.stoune.textra.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stoune.textra.data.HistoryItem
import com.stoune.textra.ocr.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: AppState,
    onGallery: () -> Unit,
    onCamera: () -> Unit,
    onFile: () -> Unit,
) {
    val recent = state.items.take(6)
    var confirmClear by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = WindowInsets.systemBars.asPaddingValues().let {
            PaddingValues(start = 20.dp, end = 20.dp, top = it.calculateTopPadding() + 20.dp, bottom = it.calculateBottomPadding() + 24.dp)
        },
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(Marker))
                Spacer(Modifier.width(8.dp))
                Text("TEXTRA", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.weight(1f))
                Pill(Icons.Outlined.CloudOff, "Hors ligne")
            }
            Spacer(Modifier.height(28.dp))
            Text("Le texte de vos images,\nprêt à copier.", style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(10.dp))
            Text("Photos, captures d'écran, documents, PDF. Touchez un mot pour le prendre, ou gardez tout.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
        }
        item {
            // Action principale : grande carte sombre
            Surface(
                onClick = onGallery,
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Choisir une image", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(4.dp))
                        Text("Galerie · captures d'écran", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.65f))
                    }
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Marker), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.PhotoLibrary, null, tint = Color(0xFF16181D))
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(Icons.Outlined.PhotoCamera, "Photo", "Document, tableau", onCamera, Modifier.weight(1f))
                Tile(Icons.Outlined.Description, "Fichier", "Image ou PDF", onFile, Modifier.weight(1f))
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            Text("Langue du texte", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            LangSelector(state.lang, state::changeLang)
        }
        item {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Récents", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f))
                if (state.items.isNotEmpty())
                    TextButton(onClick = { confirmClear = true }) { Text("Tout effacer") }
                if (state.items.size > recent.size)
                    TextButton(onClick = { state.screen = Screen.HISTORY }) { Text("Tout voir (${state.items.size})") }
            }
        }
        if (recent.isEmpty()) item {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    .padding(22.dp)
            ) {
                Text("Vos extractions apparaîtront ici. Astuce : depuis la galerie ou WhatsApp, « Partager » → TEXTRA.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(recent, key = { it.id }) { HistoryRow(state, it) { state.deleteHistory(it.id) } }
    }
    if (confirmClear) ClearDialog(onConfirm = { state.clearHistory(); confirmClear = false }, onDismiss = { confirmClear = false })
}

@Composable
fun ClearDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Effacer tous les récents ?") },
    text = { Text("Les images et textes enregistrés dans TEXTRA seront supprimés. Vos fichiers d'origine ne sont pas touchés.") },
    confirmButton = { TextButton(onClick = onConfirm) { Text("Effacer") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
)

@Composable
fun LangSelector(current: Lang, onPick: (Lang) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Lang.entries.forEach { l ->
            val on = l == current
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                    .background(if (on) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .clickable { onPick(l) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(l.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, title: String, sub: String, onClick: () -> Unit, modifier: Modifier) {
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = modifier) {
        Column(Modifier.padding(18.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(18.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Pill(icon: ImageVector, label: String) {
    Row(
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun HistoryRow(state: AppState, item: HistoryItem, onDelete: (() -> Unit)? = null) {
    val thumb by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, item.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val f: File = state.history.thumb(item.id)
                val o = BitmapFactory.Options().apply { inSampleSize = 8 }
                BitmapFactory.decodeFile(f.absolutePath, o)?.asImageBitmap()
            }.getOrNull()
        }
    }
    Surface(onClick = { state.openHistory(item.id) }, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.preview.replace('\n', ' ').ifBlank { "—" }, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(SimpleDateFormat("d MMM yyyy · HH:mm", Locale.FRANCE).format(Date(item.date)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
            }
            if (onDelete != null) IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, "Supprimer", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(state: AppState) {
    var confirm by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Historique") },
                navigationIcon = { IconButton(onClick = { state.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour") } },
                actions = { if (state.items.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text("Tout effacer") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.items.isEmpty()) item {
                Text("Rien pour l'instant.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
            }
            items(state.items, key = { it.id }) { HistoryRow(state, it) { state.deleteHistory(it.id) } }
        }
    }
    if (confirm) ClearDialog(onConfirm = { state.clearHistory(); confirm = false }, onDismiss = { confirm = false })
}
