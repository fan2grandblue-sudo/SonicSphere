package com.sonicsphere.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.profiles.ImportResult
import com.sonicsphere.core.profiles.Profile
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlin.math.roundToInt

@Composable
fun ProfilesScreen(hub: EngineHub, state: HubState, profiles: List<Profile>, notify: (String) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val filters = remember { listOf("Tous", "Favoris", "Mes profils", "Modes", "Démos") }
    var filter by remember { mutableStateOf("Tous") }
    var query by remember { mutableStateOf("") }

    var showSave by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }
    var saveDesc by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<Profile?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<Profile?>(null) }
    var showImport by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }

    val filtered = remember(profiles, filter, query) {
        val q = query.trim().lowercase()
        profiles.filter { p ->
            val passFilter = when (filter) {
                "Favoris" -> p.favorite
                "Mes profils" -> !p.builtIn
                "Modes" -> p.id.startsWith("mode_")
                "Démos" -> p.id.startsWith("demo_")
                else -> true
            }
            val passQuery = q.isEmpty() || p.name.lowercase().contains(q) || p.description.lowercase().contains(q) ||
                p.tags.any { it.lowercase().contains(q) }
            passFilter && passQuery
        }
    }

    GradientBackground(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                SectionCard(
                    title = "Profils locaux",
                    subtitle = "${profiles.size} profils · ${profiles.count { !it.builtIn }} personnalisé(s) · ${profiles.count { it.favorite }} favori(s)",
                    accent = SonicColors.Pink,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                saveName = ""
                                saveDesc = ""
                                showSave = true
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Enregistrer l'état actuel") }
                        OutlinedButton(
                            onClick = {
                                importText = ""
                                importError = null
                                showImport = true
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Importer un profil") }
                    }
                    ChipRow(
                        options = filters,
                        selectedIndex = filters.indexOf(filter).coerceAtLeast(0),
                        onSelect = { filter = filters[it] },
                        accent = SonicColors.Pink,
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(40) },
                        label = { Text("Rechercher (nom, description, tag)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Touchez un profil pour l'appliquer. Étoile = favori (affiché dans l'overlay et les widgets). L'export produit un JSON versionné, validé à l'import.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") { EmptyHint("Aucun profil ne correspond à ce filtre.") }
            }

            items(filtered, key = { it.id }) { profile ->
                val active = state.activeProfileId == profile.id
                ProfileCard(
                    profile = profile,
                    active = active,
                    fallbackModeName = Modes.spec(state.activeMode).name,
                    onApply = {
                        hub.applyProfile(profile)
                        notify("Profil « ${profile.name} » appliqué")
                    },
                    onFavorite = {
                        hub.toggleFavorite(profile.id)
                    },
                    onDuplicate = {
                        hub.duplicateProfile(profile.id)
                        notify("Profil dupliqué : ${profile.name} (copie)")
                    },
                    onRename = {
                        renameTarget = profile
                        renameValue = profile.name
                    },
                    onExport = {
                        val json = hub.exportProfile(profile.id)
                        if (json == null) {
                            notify("Export impossible.")
                        } else {
                            clipboard.setText(AnnotatedString(json))
                            notify("Profil « ${profile.name} » copié en JSON dans le presse-papiers")
                            try {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, profile.name)
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                context.startActivity(Intent.createChooser(send, "Partager le profil Sonic Sphere"))
                            } catch (_: Throwable) {
                                // Partage indisponible : le JSON reste dans le presse-papiers.
                            }
                        }
                    },
                    onDelete = if (profile.builtIn) null else ({
                        deleteTarget = profile
                    }),
                )
            }
        }
    }

    // ------------------------------------------------------------------ Save dialog
    if (showSave) {
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text("Enregistrer l'état actuel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Mode actif : ${state.activeModeName}. Les couches, l'intensité globale et le gain master actuels seront enregistrés dans un profil local.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it.take(60) },
                        label = { Text("Nom du profil") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = saveDesc,
                        onValueChange = { saveDesc = it.take(280) },
                        label = { Text("Description (facultatif)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = saveName.trim().ifEmpty { "Mon profil" }
                    val desc = saveDesc.trim()
                    hub.post { hub.saveCurrentProfile(clean, desc, null) }
                    showSave = false
                    notify("Profil « $clean » enregistré à partir de l'état courant")
                }) { Text("Enregistrer") }
            },
            dismissButton = { TextButton(onClick = { showSave = false }) { Text("Annuler") } },
        )
    }

    // ------------------------------------------------------------------ Rename dialog
    val target = renameTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Renommer le profil") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it.take(60) },
                    label = { Text("Nouveau nom") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = renameValue.trim()
                    if (clean.isEmpty()) {
                        notify("Le nom ne peut pas être vide.")
                    } else {
                        hub.renameProfile(target.id, clean)
                        renameTarget = null
                        notify("Profil renommé : $clean")
                    }
                }) { Text("Renommer") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Annuler") } },
        )
    }

    // ------------------------------------------------------------------ Delete dialog
    val toDelete = deleteTarget
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Supprimer le profil ?") },
            text = { Text("Le profil « ${toDelete.name} » sera supprimé définitivement de cet appareil. Les profils intégrés ne peuvent pas être supprimés.") },
            confirmButton = {
                TextButton(onClick = {
                    val ok = hub.deleteProfile(toDelete.id)
                    deleteTarget = null
                    notify(if (ok) "Profil supprimé" else "Suppression impossible")
                }) { Text("Supprimer", color = SonicColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Annuler") } },
        )
    }

    // ------------------------------------------------------------------ Import dialog
    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("Importer un profil (JSON)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Collez un JSON exporté par Sonic Sphere (format « sonicsphere.profile », v0 ou v1). Les valeurs hors bornes sont ramenées dans leur plage, les types inconnus sont refusés. Aucun code n'est exécuté.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it; importError = null },
                        label = { Text("JSON du profil") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (importError != null) {
                        Text(importError ?: "", style = MaterialTheme.typography.bodySmall, color = SonicColors.Danger)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when (val res = hub.importProfileJson(importText)) {
                        is ImportResult.Success -> {
                            showImport = false
                            importText = ""
                            importError = null
                            val warn = if (res.warnings.isNotEmpty()) " (${res.warnings.size} avertissement(s))" else ""
                            notify("Profil importé : ${res.profile.name}$warn")
                        }
                        is ImportResult.Failure -> {
                            importError = res.reason
                        }
                    }
                }) { Text("Importer") }
            },
            dismissButton = { TextButton(onClick = { showImport = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun ProfileCard(
    profile: Profile,
    active: Boolean,
    fallbackModeName: String,
    onApply: () -> Unit,
    onFavorite: () -> Unit,
    onDuplicate: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onApply() },
        shape = RoundedCornerShape(16.dp),
        color = if (active) SonicColors.Blue.copy(alpha = 0.10f) else SonicColors.Graphite800,
        border = BorderStroke(1.dp, if (active) SonicColors.Blue.copy(alpha = 0.55f) else SonicColors.Outline),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(profile.name, style = MaterialTheme.typography.titleSmall, color = SonicColors.TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (active) PillBadge("Actif", SonicColors.Success)
                        when {
                            profile.id.startsWith("mode_") -> PillBadge("Mode intégré", SonicColors.Blue)
                            profile.id.startsWith("demo_") -> PillBadge("Démo", SonicColors.Violet)
                            else -> PillBadge("Personnel", SonicColors.Cyan)
                        }
                        if (profile.id == "mode_custom") PillBadge(fallbackModeName, SonicColors.TextSecondary)
                    }
                }
                IconButton(onClick = onFavorite) {
                    Icon(
                        imageVector = if (profile.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (profile.favorite) "Retirer des favoris" else "Ajouter aux favoris",
                        tint = if (profile.favorite) SonicColors.Pink else SonicColors.TextSecondary,
                    )
                }
            }
            if (profile.description.isNotBlank()) {
                Text(profile.description, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
            }
            val extras = buildString {
                append("${profile.layers.size} couche(s)")
                append(" · intensité ${(profile.masterIntensity * 100).roundToInt()} %")
                if (profile.mix != null) append(" · MIX")
                if (profile.smart != null) append(" · SMART")
                if (profile.tags.isNotEmpty()) append(" · #${profile.tags.joinToString(" #")}")
            }
            Text(extras, style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onApply) { Text("Appliquer", fontSize = 12.sp, color = SonicColors.Blue) }
                TextButton(onClick = onDuplicate) { Text("Dupliquer", fontSize = 12.sp) }
                if (!profile.builtIn) {
                    TextButton(onClick = onRename) { Text("Renommer", fontSize = 12.sp) }
                }
                TextButton(onClick = onExport) { Text("Exporter", fontSize = 12.sp) }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Supprimer", fontSize = 12.sp, color = SonicColors.Danger) }
                }
            }
        }
    }
}
