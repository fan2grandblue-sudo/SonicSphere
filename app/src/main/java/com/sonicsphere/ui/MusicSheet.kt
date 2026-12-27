package com.sonicsphere.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonicsphere.core.music.TrackSort
import com.sonicsphere.core.music.formatTimeMs
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState

/**
 * "Musique locale" panel shown inside a Compose ModalBottomSheet of the single existing window.
 * It lists the real imported library, the real playback state and the real queue; every action
 * calls MusicController through EngineHub.
 */
@Composable
fun MusicSheetContent(
    hub: EngineHub,
    state: HubState,
    onImport: () -> Unit,
    onClose: () -> Unit,
    onOpenSound: (() -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    val sort = TrackSort.fromKey(state.musicSort)
    // state.libraryRevision triggers recomposition when metadata (duration, play count) changes.
    val visible = remember(query, sort, state.libraryRevision) { hub.music.filtered(query, sort) }
    val repeatLabel = when (state.musicRepeat) {
        "all" -> "Répét. : file"
        "one" -> "Répét. : morceau"
        else -> "Répét. : non"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 640.dp)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Musique locale", color = SonicColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    val count = if (state.libraryCount == 0) "Aucun morceau importé" else "${state.libraryCount} morceau${if (state.libraryCount > 1) "x" else ""}"
                    Text("$count · DSP : ${state.musicFormat}", color = SonicColors.TextSecondary, fontSize = 11.sp)
                }
                if (onOpenSound != null) TextButton(onClick = onOpenSound) { Text("Modes & son", color = SonicColors.Blue) }
                TextButton(onClick = onClose) { Text("Fermer", color = SonicColors.Blue) }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Btn(if (state.musicImporting) "Import…" else "＋ Importer", Modifier) { if (!state.musicImporting) onImport() }
                if (state.musicImportMessage.isNotBlank()) {
                    Text(
                        state.musicImportMessage,
                        color = SonicColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                }
            }
        }
        if (state.musicError.isNotBlank()) {
            item { Text("⚠ ${state.musicError}", color = Color(0xFFFF8A80), fontSize = 12.sp) }
        }

        if (state.musicActive) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SonicColors.Graphite700.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Artwork(state.musicArtworkPath, 48)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(
                                state.musicTitle.ifBlank { "—" },
                                color = SonicColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            val sub = listOf(state.musicArtist, state.musicAlbum).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" }
                            Text(sub, color = SonicColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val status = buildString {
                                append(formatTimeMs(state.musicPositionMs)).append(" / ").append(formatTimeMs(state.musicDurationMs))
                                if (state.musicBuffering) append(" · chargement")
                                if (state.musicIndex >= 0 && state.musicQueueSize > 0) append(" · ").append(state.musicIndex + 1).append('/').append(state.musicQueueSize)
                            }
                            Text(status, color = SonicColors.TextSecondary, fontSize = 11.sp)
                        }
                        if (state.abLoudnessMatch) Text("A/B ⚖", color = SonicColors.Blue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    val ratio = if (state.musicDurationMs > 0) (state.musicPositionMs.toFloat() / state.musicDurationMs).coerceIn(0f, 1f) else 0f
                    var drag by remember(state.musicTrackId) { mutableStateOf<Float?>(null) }
                    Slider(
                        value = drag ?: ratio,
                        onValueChange = { drag = it },
                        onValueChangeFinished = {
                            val v = drag
                            drag = null
                            if (v != null) hub.musicSeekFraction(v)
                        },
                        enabled = state.musicDurationMs > 0,
                        modifier = Modifier.fillMaxWidth().height(30.dp),
                        colors = SliderDefaults.colors(thumbColor = SonicColors.Blue, activeTrackColor = SonicColors.Blue, inactiveTrackColor = SonicColors.Graphite800),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Btn("⏮", Modifier) { hub.musicPrev() }
                        Btn(if (state.musicPlaying) "⏸ Pause" else "▶ Lecture", Modifier.weight(1f)) { hub.musicPlayPause() }
                        Btn("⏭", Modifier) { hub.musicNext() }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Chip(repeatLabel, state.musicRepeat != "off") { hub.musicCycleRepeat() }
                        Chip(if (state.musicShuffle) "Aléa : oui" else "Aléa : non", state.musicShuffle) { hub.musicCycleShuffle() }
                        Chip("A/B égalisé", state.abLoudnessMatch) { hub.musicToggleLoudnessMatch() }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Rechercher titre, artiste, album…", fontSize = 12.sp, color = SonicColors.TextSecondary) },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = SonicColors.TextPrimary,
                    unfocusedTextColor = SonicColors.TextPrimary,
                    focusedBorderColor = SonicColors.Blue,
                    unfocusedBorderColor = SonicColors.Graphite700,
                    cursorColor = SonicColors.Blue,
                ),
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (s in TrackSort.entries) {
                    Chip(s.label, sort == s) { hub.musicSetSort(s.key) }
                }
            }
        }
        if (visible.isEmpty()) {
            item {
                Text(
                    if (state.libraryCount == 0) "Utilisez « Importer » pour ajouter des fichiers audio de l'appareil (sans copie)."
                    else "Aucun résultat.",
                    color = SonicColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        } else {
            items(visible, key = { it.id }) { t ->
                val current = t.id == state.musicTrackId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (current) SonicColors.Graphite700.copy(alpha = 0.85f) else SonicColors.Graphite700.copy(alpha = 0.4f),
                            RoundedCornerShape(10.dp),
                        )
                        .clickable { hub.musicPlayFrom(visible.map { it.id }, t.id) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(t.artworkPath, 40)
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text(
                            t.title,
                            color = if (current) SonicColors.Blue else SonicColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = listOf(t.artist, t.album, if (t.durationMs > 0) formatTimeMs(t.durationMs) else "")
                            .filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "—" }
                        Text(subtitle, color = SonicColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).clickable { hub.musicAddToQueue(t.id) },
                        contentAlignment = Alignment.Center,
                    ) { Text("＋", color = SonicColors.Blue, fontSize = 18.sp) }
                    Box(
                        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).clickable { hub.musicRemoveFromLibrary(t.id) },
                        contentAlignment = Alignment.Center,
                    ) { Text("✕", color = SonicColors.TextSecondary, fontSize = 14.sp) }
                }
            }
        }

        if (state.musicQueueIds.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text("File d'attente (${state.musicQueueIds.size})", color = SonicColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { hub.musicClearQueue() }) { Text("Vider", color = SonicColors.Blue, fontSize = 12.sp) }
                }
            }
            itemsIndexed(state.musicQueueIds) { idx, id ->
                val t = state.library.firstOrNull { it.id == id }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SonicColors.Graphite700.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${idx + 1}.", color = SonicColors.TextSecondary, fontSize = 11.sp, modifier = Modifier.width(24.dp))
                    Text(
                        t?.title ?: id,
                        color = if (id == state.musicTrackId) SonicColors.Blue else SonicColors.TextPrimary,
                        fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).clickable { hub.musicRemoveFromQueue(idx) },
                        contentAlignment = Alignment.Center,
                    ) { Text("✕", color = SonicColors.TextSecondary, fontSize = 12.sp) }
                }
            }
        }
        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun Artwork(path: String?, size: Int) {
    val bmp = remember(path) {
        if (path.isNullOrBlank()) null else runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
    }
    val modifier = Modifier.size(size.dp).clip(RoundedCornerShape(8.dp)).background(SonicColors.Graphite800)
    if (bmp != null) {
        Image(bitmap = bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) { Text("♪", color = SonicColors.TextSecondary, fontSize = 16.sp) }
    }
}

@Composable
private fun Btn(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(SonicColors.Graphite700.copy(alpha = 0.8f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = SonicColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) SonicColors.Blue.copy(alpha = 0.22f) else SonicColors.Graphite700.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (active) SonicColors.Blue else SonicColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}
