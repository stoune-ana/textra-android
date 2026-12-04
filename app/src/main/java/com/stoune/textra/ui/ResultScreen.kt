package com.stoune.textra.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stoune.textra.core.Detect
import com.stoune.textra.core.Selection
import com.stoune.textra.export.Exporter
import com.stoune.textra.export.Format

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    state: AppState,
    onSave: (Format, Boolean) -> Unit,
    onSpeak: (String) -> Unit,
    toast: (String) -> Unit,
) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var showBoxes by remember { mutableStateOf(true) }
    var exportOpen by remember { mutableStateOf(false) }
    val hasSel = state.selected.isNotEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val words = state.result.words.size
                        Text(
                            if (state.busy != null) state.busy!! else "$words mots · ${state.result.engine}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = { state.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Retour") } },
                actions = {
                    IconButton(onClick = { state.rotate() }, enabled = state.busy == null) { Icon(Icons.Outlined.RotateRight, "Tourner") }
                    IconButton(onClick = { exportOpen = true }, enabled = state.text.isNotBlank()) { Icon(Icons.Outlined.IosShare, "Exporter") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            BottomActions(
                state = state, tab = tab, hasSel = hasSel,
                onCopy = {
                    val t = if (tab == 0 && hasSel) state.selectionText else state.text
                    if (t.isNotBlank()) { Exporter.copy(ctx, t); toast(if (tab == 0 && hasSel) "Sélection copiée" else "Texte copié") }
                },
                onExport = { exportOpen = true },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // Barre : onglets + options
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Segmented(listOf("Image", "Texte"), tab) { tab = it }
                Spacer(Modifier.weight(1f))
                if (tab == 0) {
                    FilterChip(selected = showBoxes, onClick = { showBoxes = !showBoxes }, label = { Text("Zones") },
                        leadingIcon = { Icon(Icons.Outlined.CropFree, null, Modifier.size(16.dp)) })
                }
            }
            LangSelectorCompact(state)
            if (state.pageCount > 1) PageBar(state) { tab = 1 }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == 0) ImageTab(state, showBoxes) else TextTab(state, onSpeak)
                if (state.busy != null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter),
                        color = MaterialTheme.colorScheme.primary, trackColor = Color.Transparent)
                }
            }
        }
    }

    if (exportOpen) ExportSheet(
        state = state,
        onDismiss = { exportOpen = false },
        onSave = { f, sel -> exportOpen = false; onSave(f, sel) },
        onShare = { f, sel ->
            exportOpen = false
            runCatching { Exporter.share(ctx, f, state.payload(sel)) }.onFailure { toast("Échec : ${it.message}") }
        },
        onNotes = { sel ->
            exportOpen = false
            val p = state.payload(sel)
            runCatching { Exporter.toNotes(ctx, p.title, p.text) }.onFailure { toast("Aucune appli de notes trouvée") }
        },
    )
}

@Composable
private fun Segmented(labels: List<String>, index: Int, onPick: (Int) -> Unit) {
    Row(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(3.dp)) {
        labels.forEachIndexed { i, l ->
            val on = i == index
            Box(
                Modifier.clip(CircleShape).background(if (on) MaterialTheme.colorScheme.secondary else Color.Transparent)
                    .clickable { onPick(i) }.padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text(l, style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LangSelectorCompact(state: AppState) {
    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { LangSelector(state.lang, state::changeLang) }
}

@Composable
private fun PageBar(state: AppState, onAll: () -> Unit) {
    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { state.goPage(state.page - 1) }, enabled = state.page > 0) { Icon(Icons.Outlined.ChevronLeft, "Page précédente") }
        Text("Page ${state.page + 1} / ${state.pageCount}", style = MaterialTheme.typography.labelLarge)
        IconButton(onClick = { state.goPage(state.page + 1) }, enabled = state.page < state.pageCount - 1) { Icon(Icons.Outlined.ChevronRight, "Page suivante") }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { state.allPages(onAll) }, enabled = state.busy == null) { Text("Lire toutes les pages") }
    }
}

/** L'image avec les mots reconnus : toucher = prendre un mot, appui long + glisser = prendre un passage. */
@Composable
private fun ImageTab(state: AppState, showBoxes: Boolean) {
    val bmp = state.bitmap ?: return
    val img = remember(bmp) { bmp.asImageBitmap() }
    val res = state.result
    val density = LocalDensity.current
    val pad = with(density) { 10.dp.toPx() }
    var widthPx by remember { mutableIntStateOf(1) }
    val scale = widthPx.toFloat() / bmp.width
    val primary = MaterialTheme.colorScheme.primary

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (!res.isEmpty) Text(
            if (state.selected.isEmpty()) "Touchez un mot · appui long puis glissez pour un passage · double-appui = ligne"
            else "${state.selected.size} mot(s) sélectionné(s)",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Box(
            Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height)
                .clip(RoundedCornerShape(14.dp))
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .pointerInput(res, widthPx) {
                    detectTapGestures(
                        onTap = { o ->
                            val w = Selection.hit(res.words, o.x / scale, o.y / scale, pad / scale) ?: return@detectTapGestures
                            state.selected = if (w.index in state.selected) state.selected - w.index else state.selected + w.index
                        },
                        onDoubleTap = { o ->
                            val w = Selection.hit(res.words, o.x / scale, o.y / scale, pad / scale) ?: return@detectTapGestures
                            state.selected = state.selected + Selection.lineOf(res.words, w)
                        },
                    )
                }
                .pointerInput(res, widthPx) {
                    var anchor = -1
                    var base = emptySet<Int>()
                    detectDragGesturesAfterLongPress(
                        onDragStart = { o ->
                            val w = Selection.hit(res.words, o.x / scale, o.y / scale, pad / scale)
                            anchor = w?.index ?: -1
                            base = state.selected
                            if (w != null) state.selected = base + w.index
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            if (anchor < 0) return@detectDragGesturesAfterLongPress
                            val p = change.position
                            val w = Selection.hit(res.words, p.x / scale, p.y / scale, pad / scale) ?: return@detectDragGesturesAfterLongPress
                            state.selected = base + Selection.range(anchor, w.index)
                        },
                    )
                }
        ) {
            Image(img, "Image", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                if (state.selected.isNotEmpty() || showBoxes) {
                    // léger voile pour faire ressortir le texte
                    if (showBoxes) drawRect(Color.Black.copy(alpha = 0.10f))
                }
                for (w in res.words) {
                    val b = w.box
                    val tl = Offset(b.l * scale - 2f, b.t * scale - 2f)
                    val sz = Size(b.w * scale + 4f, b.h * scale + 4f)
                    if (w.index in state.selected) {
                        drawRoundRect(Marker.copy(alpha = 0.55f), tl, sz, CornerRadius(5f))
                    } else if (showBoxes) {
                        drawRoundRect(Color.White.copy(alpha = 0.22f), tl, sz, CornerRadius(5f))
                        drawRoundRect(primary.copy(alpha = 0.85f), tl, sz, CornerRadius(5f), style = Stroke(1.6f))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TextTab(state: AppState, onSpeak: (String) -> Unit) {
    val ctx = LocalContext.current
    val found = remember(state.text) { Detect.items(state.text) }
    val rtl = remember(state.text) { Detect.isRtl(state.text) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (found.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                found.forEach { item ->
                    val (icon, intent) = when (item.kind) {
                        Detect.Kind.LINK -> Icons.Outlined.Link to Intent(Intent.ACTION_VIEW,
                            Uri.parse(if (item.value.startsWith("http", true)) item.value else "https://${item.value}"))
                        Detect.Kind.EMAIL -> Icons.Outlined.AlternateEmail to Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${item.value}"))
                        Detect.Kind.PHONE -> Icons.Outlined.Call to Intent(Intent.ACTION_DIAL, Uri.parse("tel:${item.value.filter { it.isDigit() || it == '+' }}"))
                    }
                    AssistChip(
                        onClick = { runCatching { ctx.startActivity(intent) } },
                        label = { Text(item.value, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp)) },
                        leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) },
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            Box(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                if (state.text.isEmpty() && state.busy == null)
                    Text("Aucun texte.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    value = state.text,
                    onValueChange = { state.text = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = if (rtl) androidx.compose.ui.text.style.TextAlign.Right else androidx.compose.ui.text.style.TextAlign.Left,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${Detect.wordCount(state.text)} mots · ${state.text.length} caractères" + if (state.edited) " · modifié" else "",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (state.edited) TextButton(onClick = { state.text = state.result.text }) { Text("Rétablir") }
            IconButton(onClick = { onSpeak(state.text) }, enabled = state.text.isNotBlank()) {
                Icon(Icons.AutoMirrored.Outlined.VolumeUp, "Lire à voix haute")
            }
        }
    }
}

@Composable
private fun BottomActions(state: AppState, tab: Int, hasSel: Boolean, onCopy: () -> Unit, onExport: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp, shadowElevation = 8.dp) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            AnimatedVisibility(tab == 0 && hasSel, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
                Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallAction(Icons.Outlined.SelectAll, "Tout") { state.selected = state.result.words.map { it.index }.toSet() }
                    SmallAction(Icons.Outlined.Deselect, "Aucun") { state.selected = emptySet() }
                    SmallAction(Icons.Outlined.EditNote, "Garder seulement") {
                        state.text = state.selectionText; state.selected = emptySet()
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onCopy, enabled = state.text.isNotBlank(),
                    modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary),
                ) {
                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (tab == 0 && hasSel) "Copier la sélection" else "Copier tout le texte", maxLines = 1)
                }
                OutlinedButton(onClick = onExport, enabled = state.text.isNotBlank(), modifier = Modifier.height(52.dp), shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Outlined.IosShare, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exporter")
                }
            }
        }
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(
    state: AppState,
    onDismiss: () -> Unit,
    onSave: (Format, Boolean) -> Unit,
    onShare: (Format, Boolean) -> Unit,
    onNotes: (Boolean) -> Unit,
) {
    var onlySel by remember { mutableStateOf(state.selected.isNotEmpty()) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Exporter", style = MaterialTheme.typography.titleLarge)
            if (state.selected.isNotEmpty()) {
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !onlySel, onClick = { onlySel = false }, label = { Text("Tout le texte") })
                    FilterChip(selected = onlySel, onClick = { onlySel = true }, label = { Text("Sélection (${state.selected.size} mots)") })
                }
            }
            Spacer(Modifier.height(10.dp))
            val rows = listOf(
                Triple(Format.PDF, Icons.Outlined.PictureAsPdf, "Document propre, prêt à imprimer"),
                Triple(Format.PDF_IMAGE, Icons.Outlined.Image, "L'image d'origine + le texte"),
                Triple(Format.DOCX, Icons.Outlined.Article, "Modifiable dans Word, WPS, Docs"),
                Triple(Format.XLSX, Icons.Outlined.TableChart, "Tableaux : une case par colonne"),
                Triple(Format.TXT, Icons.Outlined.TextSnippet, "Texte simple (.txt)"),
            )
            rows.forEach { (f, icon, sub) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.label, style = MaterialTheme.typography.titleSmall)
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onSave(f, onlySel) }) { Icon(Icons.Outlined.SaveAlt, "Enregistrer") }
                    IconButton(onClick = { onShare(f, onlySel) }) { Icon(Icons.Outlined.Share, "Partager") }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().clickable { onNotes(onlySel) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Marker), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.StickyNote2, null, tint = Color(0xFF16181D))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Envoyer vers Notes", style = MaterialTheme.typography.titleSmall)
                    Text("Keep, Samsung Notes, OneNote, WhatsApp…", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
