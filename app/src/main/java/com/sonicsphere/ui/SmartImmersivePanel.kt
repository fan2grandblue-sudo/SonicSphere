package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonicsphere.core.atmosphere.AtmosphereDiagnostics
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import kotlin.math.roundToInt

/** Pure banner text (unit-testable on the JVM) separating selected / active / applied states. */
fun smartImmersiveBannerText(
    running: Boolean,
    enabled: Boolean,
    selected: AtmosphereStyle,
    diag: AtmosphereDiagnostics,
): String {
    return when {
        !running -> "SMART est arrêté. Style sélectionné : ${selected.displayName}. Activez SMART Immersive pour l'appliquer à l'audio."
        !enabled -> "SMART analyse le morceau, mais SMART Immersive est désactivé : le style ${selected.displayName} n'est pas appliqué et aucun ajout n'est rendu. Activez SMART Immersive pour l'entendre."
        diag.noOp -> "SMART Immersive est activé, mais aucun enrichissement n'est nécessaire sur ce passage (NO_OP) : le morceau reste inchangé."
        !diag.appliedToAudio -> "SMART Immersive est activé. Analyse en cours : aucun enrichissement n'est encore rendu (style sélectionné : ${selected.displayName})."
        else -> {
            val eff = diag.appliedStyle ?: selected
            val transition = if (eff != selected) " (sélection : ${selected.displayName}, transition progressive)" else ""
            "SMART Immersive actif · style appliqué : ${eff.displayName}$transition · " +
                if (diag.busActive) "ajout réellement rendu par le moteur." else "en attente de signal audio."
        }
    }
}

/** Honest, explicit state line of one style card (selected != applied != rendered). */
fun smartImmersiveCardStateText(
    style: AtmosphereStyle,
    running: Boolean,
    enabled: Boolean,
    selected: AtmosphereStyle,
    diag: AtmosphereDiagnostics,
): String {
    val isSelected = selected == style
    val appliedHere = running && enabled && diag.appliedToAudio &&
        (diag.appliedStyle == style || (diag.appliedStyle == null && diag.engineStyle == style))
    return when {
        isSelected && !running -> "Sélectionné — SMART arrêté, non appliqué"
        isSelected && !enabled -> "Sélectionné — ambiance désactivée, non appliqué"
        isSelected && appliedHere && diag.busActive -> "Actif — rendu réellement par le moteur"
        isSelected && appliedHere -> "Appliqué — en attente de signal audible"
        isSelected && diag.noOp -> "Sélectionné — aucun enrichissement nécessaire"
        isSelected && running && enabled && diag.appliedToAudio -> "Sélectionné — transition progressive en cours"
        isSelected -> "Sélectionné — analyse en cours"
        running && enabled && diag.appliedToAudio && diag.appliedStyle == style -> "Style encore appliqué pendant la transition"
        else -> "Non sélectionné — inactif"
    }
}

/**
 * v0.20 — mandatory "SMART IMMERSIVE 2.0" section: three large touch cards with the imposed
 * names and descriptions, clear selected / active / applied states, explicit activation button
 * and honest diagnostics. The section is placed at the top of the SMART screen.
 */
@Composable
fun SmartImmersiveV020Panel(
    running: Boolean,
    enabled: Boolean,
    selected: AtmosphereStyle,
    diag: AtmosphereDiagnostics,
    onSelectStyle: (AtmosphereStyle) -> Unit,
    onToggleActivation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appliedToAudio = running && enabled && diag.appliedToAudio
    val busEnabled = running && enabled && diag.busEnabled
    val busActive = running && enabled && diag.busActive
    val statusText = smartImmersiveBannerText(running, enabled, selected, diag)
    val statusColor = when {
        !running || !enabled -> SonicColors.Warning
        diag.noOp -> SonicColors.TextSecondary
        appliedToAudio -> SonicColors.Success
        else -> SonicColors.Blue
    }
    SectionCard(
        title = "SMART IMMERSIVE 2.0",
        subtitle = "Direction sonore adaptative — trois styles, un seul rendu réel",
        accent = SonicColors.Violet,
        modifier = modifier.testTag("smart_immersive_2_0_panel"),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PillBadge(
                when {
                    !running -> "SMART arrêté"
                    !enabled -> "Ambiance désactivée"
                    diag.noOp -> "NO_OP"
                    !busEnabled -> "En attente"
                    busActive -> "Actif"
                    else -> "Actif · silence"
                },
                when {
                    running && enabled && (busEnabled || diag.noOp) -> SonicColors.Success
                    else -> SonicColors.TextSecondary
                },
            )
            PillBadge("Sélection : ${selected.displayName}", SonicColors.Violet)
            PillBadge(
                if (appliedToAudio) "Appliqué : ${(diag.appliedStyle ?: selected).displayName}" else "Non appliqué",
                if (appliedToAudio) SonicColors.Success else SonicColors.Warning,
            )
        }
        InfoBanner(statusText, color = statusColor, modifier = Modifier.testTag("immersive_status_banner"))

        for (style in AtmosphereStyle.entries) {
            val isSelected = selected == style
            val appliedHere = appliedToAudio &&
                (diag.appliedStyle == style || (diag.appliedStyle == null && diag.engineStyle == style))
            val activeHere = appliedHere && busActive
            val stateText = smartImmersiveCardStateText(style, running, enabled, selected, diag)
            val borderColor = when {
                isSelected -> SonicColors.Violet
                appliedHere -> SonicColors.Success
                else -> SonicColors.Outline
            }
            val bg = when {
                isSelected -> SonicColors.Violet.copy(alpha = 0.20f)
                appliedHere -> SonicColors.Success.copy(alpha = 0.10f)
                else -> SonicColors.Graphite700.copy(alpha = 0.65f)
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = bg,
                border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 88.dp)
                    .testTag("immersive_style_${style.name}")
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelectStyle(style) })
                    .semantics { stateDescription = stateText },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // High-contrast radio indicator (selected / not selected).
                    Box(
                        modifier = Modifier.size(22.dp).semantics { },
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Transparent,
                            border = BorderStroke(2.dp, if (isSelected) SonicColors.Violet else SonicColors.TextSecondary),
                            modifier = Modifier.size(20.dp),
                        ) {
                            if (isSelected) Box(modifier = Modifier.padding(4.dp).size(8.dp)) {
                                Surface(shape = CircleShape, color = SonicColors.Violet, modifier = Modifier.fillMaxWidth()) {}
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            style.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SonicColors.TextPrimary,
                            fontSize = 17.sp,
                        )
                        Text(
                            style.shortDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = SonicColors.TextPrimary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (isSelected) PillBadge("SÉLECTIONNÉ", SonicColors.Violet)
                            if (appliedHere) {
                                PillBadge(if (activeHere) "ACTIF · APPLIQUÉ" else "APPLIQUÉ", SonicColors.Success)
                            }
                            if (isSelected && (!running || !enabled)) PillBadge("INACTIF", SonicColors.TextSecondary)
                            if (isSelected && running && enabled && (!diag.appliedToAudio || !appliedHere)) {
                                PillBadge(if (diag.noOp) "NO_OP" else "EN ATTENTE", SonicColors.Warning)
                            }
                        }
                        Text(
                            stateText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activeHere) SonicColors.Success else SonicColors.TextSecondary,
                        )
                    }
                }
            }
        }

        Button(
            onClick = onToggleActivation,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("immersive_activate_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (running && enabled) SonicColors.Danger else SonicColors.Violet,
                contentColor = Color.White,
            ),
        ) {
            Text(
                when {
                    !running -> "Démarrer SMART + activer l'immersive"
                    !enabled -> "Activer SMART Immersive"
                    else -> "Désactiver SMART Immersive"
                },
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            "SMART : ${if (running) "actif" else "arrêté"} · Style sélectionné : ${selected.displayName} · " +
                "Style appliqué : ${if (appliedToAudio) (diag.appliedStyle ?: selected).displayName else "aucun"} · " +
                "Moteur : ${if (busEnabled) "activé" else "désactivé"} · Rendu audio : ${if (busActive) "oui" else "non"}",
            style = MaterialTheme.typography.labelSmall,
            color = SonicColors.TextSecondary,
        )

        // -------- Diagnostics built outside the real-time audio thread --------
        Text("Diagnostic audio (hors temps réel)", style = MaterialTheme.typography.labelSmall, color = SonicColors.Violet, fontWeight = FontWeight.SemiBold)
        StatRow("Source d'analyse · confiance", "${diag.analysisSource.ifBlank { "—" }} · ${(diag.analysisConfidence * 100).roundToInt()} %${if (diag.usesLocalFallback) " (repli local)" else ""}")
        StatRow("Phase · section · NO_OP", "${diag.phase.ifBlank { "—" }} · ${diag.section.ifBlank { "—" }} · ${if (diag.noOp) "oui" else "non"}")
        StatRow("Textures sélectionnées", diag.selectedTextures.joinToString(" · ").ifBlank { "Aucune" })
        StatRow("Textures rendues", diag.renderedTextures.joinToString(" · ").ifBlank { "Aucune" })
        StatRow("Gains demandés", diag.requestedLayerGains.ifBlank { "—" })
        StatRow("Gains rendus", diag.renderedLayerGains.ifBlank { "—" })
        StatRow("Événements (détecté / sélectionné / rendu)", "${diag.detectedEvent.ifBlank { "—" }} / ${diag.selectedEvent.ifBlank { "—" }} / ${diag.renderedEvent.ifBlank { "—" }}")
        StatRow("Bus ambiance (RMS / crête)", "${if (diag.bedRmsDb <= -119f) "—" else "%.1f dBFS".format(diag.bedRmsDb)} / %.3f FS".format(diag.bedPeak))
        StatRow("Musique crête / sortie crête / marge", "%.3f FS / %.3f FS / %.1f dB".format(diag.musicPeak, diag.outputPeak, diag.headroomDb))
        StatRow("Limiteur (activité / GR)", "%.1f %% des blocs actifs / %.2f dB".format(diag.limiterActivityPct, diag.limiterGrDb))
        StatRow("Ducking musique", "%.2f dB".format(diag.musicDuckDb))
        StatRow("Événements (joués / terminés)", "${diag.eventsPlayed} / ${diag.eventsCompleted} · blocs actifs ${diag.activeBlocks}")

        // -------- v0.21: intelligence musicale, mise en scène, propagation sphérique --------
        Text("Intelligence musicale & mise en scène (v0.21)", style = MaterialTheme.typography.labelSmall, color = SonicColors.Cyan, fontWeight = FontWeight.SemiBold)
        StatRow(
            "Contexte musical estimé",
            if (diag.character.isBlank()) "—" else "${diag.character} · ${(diag.characterConfidence * 100).roundToInt()} %",
        )
        if (diag.characterReason.isNotBlank()) {
            Text(diag.characterReason, style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary)
        }
        StatRow(
            "Mise en scène",
            when {
                diag.scene.isBlank() -> "—"
                diag.rest -> "Repos artistique · encore ${diag.restRemainingSec} s sans aucun ajout"
                else -> "${diag.scene} · ${diag.sceneRemainingSec} s avant le repos"
            },
        )
        StatRow(
            "Propagation sphérique (sélection / rendu)",
            "${diag.sphereSelected.ifBlank { "—" }} / ${diag.sphereRendered.ifBlank { "—" }} · jouées ${diag.spheresPlayed} · terminées ${diag.spheresCompleted}",
        )
        Text("Réglages des styles", style = MaterialTheme.typography.labelSmall, color = SonicColors.Cyan, fontWeight = FontWeight.SemiBold)
        StatRow("DIRECTOR", "Chemin v0.20 inchangé · continu, sans événement ni sphère · plafond 6 % FS")
        StatRow("CINEMATIC", "Scènes 14–28 s (1–2 couches) puis repos 20–36 s · plafond 8,5 % FS")
        StatRow("DREAMSCAPE", "Scènes 16–28 s (jusqu'à 3 couches) puis repos 18–34 s · plafond 10,5 % FS")
        Text(
            "Spatialisation : illumination stéréo psychoacoustique (source centrée → déploiement → éloignement → diffusion → disparition). " +
                "Aucune prétention au binaural 3D ; les textures restent centrées et la balance L/R est contrôlée à chaque bloc. " +
                "Les diagnostics ci-dessus sont des instantanés hors temps réel pris sur le thread de contrôle.",
            style = MaterialTheme.typography.labelSmall,
            color = SonicColors.TextSecondary,
        )
    }
}
