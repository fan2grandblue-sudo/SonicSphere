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

        // -------- v0.23: event-driven staging, spatial engine reuse, honest rendered state --------
        Text("Mise en scène événementielle (v0.23)", style = MaterialTheme.typography.labelSmall, color = SonicColors.Cyan, fontWeight = FontWeight.SemiBold)
        StatRow("Voie de rendu active", diag.stageMode.ifBlank {
            if (selected == AtmosphereStyle.DIRECTOR) "DIRECTOR (bus d'ambiance v0.22, inchangé)" else "Scène événementielle (démarrage…)"
        })
        StatRow(
            "Analyse musicale",
            "${diag.analysisSource.ifBlank { "—" }} · ${(diag.analysisConfidence * 100).roundToInt()} %" +
                (diag.section.takeIf { it.isNotBlank() }?.let { " · section $it" } ?: ""),
        )
        StatRow(
            "Événement détecté",
            if (diag.stageDetectedEvent.isBlank()) "Aucun" else
                "${diag.stageDetectedEvent} · confiance ${(diag.stageEventConfidence * 100).roundToInt()} %" +
                    (if (diag.stageEventLatencyMs >= 0) " · latence ${diag.stageEventLatencyMs} ms" else ""),
        )
        StatRow(
            "Scène choisie · repos / NO_OP",
            when {
                diag.stageRest -> "Repos artistique · encore ${diag.stageRestRemainingSec} s sans aucun ajout"
                diag.stageScene.isNotBlank() -> "${diag.stageScene} · ${diag.stageSceneRemainingSec} s restantes"
                diag.stageNoOp -> "NO_OP · le morceau reste seul"
                else -> "—"
            },
        )
        StatRow("Texture choisie (son)", if (diag.stageSoundSelected.isBlank()) "Aucune" else "${diag.stageSoundSelected} · ${diag.stageSoundFamily}")
        StatRow("Mouvement spatial choisi", diag.stageMovementSelected.ifBlank { "Aucun" })
        StatRow(
            "Effet réellement rendu",
            if (diag.stageSoundRendered.isBlank()) "Aucun (silence sur le bus de scène)"
            else "${diag.stageSoundRendered} · ${diag.stageMovementRendered} · ${diag.stageActiveVoices} voix" +
                (if (diag.stageRenderedAgeMs >= 0) " · il y a ${diag.stageRenderedAgeMs / 1000} s" else ""),
        )
        StatRow(
            "Bus de scène (état / RMS / crête)",
            "${if (diag.stageBusEnabled) "activé" else "désactivé"} · ${if (diag.stageBusActive) "rendu actif" else "silence"} · " +
                "${if (diag.stageBedRmsDb <= -119f) "—" else "%.1f dBFS".format(diag.stageBedRmsDb)} / %.3f FS".format(diag.stageBedPeak),
        )
        StatRow("Cues (jouées / terminées / refusées)", "${diag.stageCuesPlayed} / ${diag.stageCuesCompleted} / ${diag.stageCuesDropped} · fenêtre 20 s : ${diag.stageCuesInWindow}")
        StatRow("Musique crête · ducking · limiteur", "%.3f FS · %.2f dB · %.2f dB GR".format(diag.stageMusicPeak, diag.stageDuckDb, diag.limiterGrDb))
        // -------- v0.24: musical profile, contextual selection, real spatial gain --------
        Text("Mise en scène contextuelle et spatialisation (v0.24)", style = MaterialTheme.typography.labelSmall, color = SonicColors.Cyan, fontWeight = FontWeight.SemiBold)
        StatRow("Profil musical détecté", if (diag.stageProfile.isBlank()) "—" else "${diag.stageProfile} · confiance ${(diag.stageProfileConfidence * 100).roundToInt()} %")
        StatRow("Contexte musical", diag.stageContext.ifBlank { "—" })
        StatRow("Raison du profil (mesures)", diag.stageProfileReason.ifBlank { "—" })
        StatRow("Compatibilité du son choisi", if (diag.stageSoundSelected.isBlank()) "—" else "%.2f / 1,00 · seuil 0,56".format(diag.stageSoundCompatibility))
        StatRow("Raison du choix", diag.stageSoundReason.ifBlank { "—" })
        StatRow("Refus contextuels", if (diag.stageRefusalReason.isBlank()) "aucun" else "${diag.stageRefusalsTotal} au total · dernier : ${diag.stageRefusalReason}")
        StatRow("Gain spatial demandé → réellement appliqué", "%.2f → %.2f (panner v0.24, force du style incluse)".format(diag.stageSpatialGainRequested, diag.stageSpatialGainApplied))
        StatRow("Énergie spatiale mesurée (côté)", "%.1f %% de l'énergie du bus · balayage %.2f · excursion %.2f".format(diag.stageSpatialEnergyPct, diag.stagePanSwing, diag.stageExcursion))
        StatRow("Écart interaural max · équilibre G/D", "%.1f dB · %.2f dB".format(diag.stageMaxIldDb, diag.stageBalanceDb))
        StatRow("Niveau de sortie du bus de scène", if (diag.stageOutputLevelDb <= -119f) "—" else "%.1f dBFS".format(diag.stageOutputLevelDb))
        StatRow("Moteur spatial · état du bus", "${diag.stageSpatialEngine.ifBlank { "—" }} · ${if (diag.stageBusEnabled) "activé" else "désactivé"} · ${if (diag.stageBusActive) "rendu actif" else "silence"}")
        if (diag.stageReason.isNotBlank()) {
            Text(diag.stageReason, style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary)
        }
        Text("Réglages des styles", style = MaterialTheme.typography.labelSmall, color = SonicColors.Cyan, fontWeight = FontWeight.SemiBold)
        StatRow("DIRECTOR", "Fidélité et prudence : la musique reste la référence · largeur adaptée au passage (+0,14 refrain / instrumental, −0,10 calme, 0 sous voix), profondeur ≤ 0,10, réverb ≤ 0,03, focus 0, aucun mouvement artificiel, basses ±0,4 dB")
        StatRow("CINEMATIC", "Mise en scène spatiale du morceau : montée → expansion progressive, refrain → ouverture, break → recentrage, drop → impact spatial (expansion + profondeur + focus bref, aucun son ajouté), respiration lente pilotée par la musique, voix recentrée")
        StatRow("DREAMSCAPE", "Focus et mouvement organique sur la musique : Spherical Focus, Focus Rotation, Instrument Journey, Perspective Shifting ; phase avancée par l'activité musicale, inversée aux cuts, figée dans le calme ; voix jamais décentrée")
        // -------- v0.25: three identities process the music itself (no added sound) --------
        Text("Scène spatiale (v0.27) — la musique est traitée, aucun son n'est ajouté", style = MaterialTheme.typography.labelSmall, color = SonicColors.Cyan, fontWeight = FontWeight.SemiBold)
        StatRow("Voie active", diag.v025Path.ifBlank { "—" })
        StatRow("État demandé → accepté → appliqué", diag.v027Status.ifBlank { "—" })
        StatRow("Moteurs pilotés", diag.v027Engine.ifBlank { "—" })
        StatRow("Moment musical · confiance", if (diag.v025Moment.isBlank()) "—" else "${diag.v025Moment} · ${(diag.v025MomentConfidence * 100).roundToInt()} % · section ${diag.v025Section.ifBlank { "—" }}")
        StatRow("Mouvement", diag.v025Movement.ifBlank { "Aucun" })
        StatRow("Orbite (SpatialUnit) brute → demandée → appliquée", "%.2f → %.2f → %.2f · mix sec résiduel %.2f".format(diag.v027OrbitRaw, diag.v027OrbitRequested, diag.v027OrbitApplied, diag.v027DryGainApplied))
        StatRow("Largeur (ImmersiveUnit) brute → demandée → appliquée", "%.2f → %.2f → %.2f".format(diag.v027WideRaw, diag.v027WideRequested, diag.v027WideApplied))
        StatRow("Azimut corps/voix demandée → appliqué", "%+.2f → %+.2f · niveau %d · %s".format(diag.v025FocusRequested, diag.v025AppliedFocus, diag.v025FocusLevel, diag.v025FocusElement.ifBlank { "—" }))
        StatRow("Azimut bande aiguë (> 1,4 kHz) demandé → appliqué", "%+.2f → %+.2f · ITD %.0f µs (aigu %.0f µs)".format(diag.v027AzimuthHighRequested, diag.v027AzimuthHighApplied, diag.v027ItdUs, diag.v027ItdHighUs))
        StatRow("Distance demandée → appliquée · élévation", "%.2f → %.2f · %+.2f → %+.2f".format(diag.v025DepthRequested, diag.v025AppliedDepth, diag.v027ElevationRequested, diag.v027ElevationApplied))
        StatRow("Largeur Immersive demandée → appliquée", "%.2f → %.2f".format(diag.v025WidthRequested, diag.v025AppliedWidth))
        StatRow("Air · réflexions demandés → appliqués", "%.2f → %.2f · %.2f → %.2f".format(diag.v027AirRequested, diag.v027AirApplied, diag.v027ReflectionsRequested, diag.v027ReflectionsApplied))
        StatRow("Réverbération (dB, sans basses) demandée → appliquée", "%.1f → %.1f".format(diag.v025ReverbRequested, diag.v025AppliedReverb))
        StatRow("Basses demandées → appliquées", "%+.1f dB → %+.1f dB".format(diag.v025BassRequestedDb, diag.v025AppliedBassDb))
        StatRow("Protection voix", if (diag.v025ProtectVoice) "active : mobilité modérée (azimut voix ×0,58, aigu ×0,85), voix jamais coupée ni verrouillée au centre" else "non nécessaire")
        StatRow("Focus Engine", "niveau ${diag.v025FocusLevel} · ${diag.v025FocusElement.ifBlank { "—" }} · confiance ${(diag.v025FocusConfidence * 100).roundToInt()} %")
        StatRow("Raison du focus", diag.v025FocusReason.ifBlank { "—" })
        StatRow("Raison des basses (Bass Intelligence)", diag.v025BassReason.ifBlank { "—" })
        StatRow("Audio Quality Guardian", (if (diag.v025GuardianVeto) "VETO : retour au traitement neutre" else if (diag.v025Neutral) "traitement neutre" else "surveillance active") + (if (diag.v025GuardianReason.isNotBlank()) " · " + diag.v025GuardianReason else ""))
        StatRow("Contrôles mesurés (garde)", diag.v025GuardianChecks.ifBlank { "—" })
        StatRow("Gain RMS lent · crête après trim", "%.3f · %.3f FS · entrée %.3f FS".format(diag.v025RmsGain, diag.v025PeakTrim, diag.v025InPeak))
        StatRow("Blocs · neutres · trims · réductions garde", "${diag.v025Blocks} · ${diag.v025NeutralBlocks} · ${diag.v025TrimmedBlocks} · ${diag.v025GuardianReductions}")
        StatRow("Raison du directeur", diag.v025DirectiveReason.ifBlank { "—" })
        StatRow("Écart corps/voix (180–1 400 Hz)", "%+.2f dB par rapport à l'entrée · atténuation gardien ×%.2f".format(diag.v027BodyDeltaDb, diag.v027TrimFactor))
        Text(
            "v0.27 : les trois identités (DIRECTOR, CINEMATIC, DREAMSCAPE) pilotent les moteurs spatiaux existants — SpatialUnit (orbite binaurale plein mix hors basses : panoramique equal-power, ITD jusqu'à 0,45 ms, ombre de tête 18 → 6 kHz, distance avec absorption de l'air), ImmersiveUnit (largeur, air, réflexions) et ReverbUnit (sans basses) — directement sur la musique : découpe 180 Hz (basses laissées sèches, indépendantes, jamais boostées ; seul un retrait Bass Intelligence ≤ 0 dB est possible) puis 1,4 kHz (bande corps/voix / bande aiguë). Le mixage est réel : sortie = basses + mix sec résiduel (max(0, 1 − orbite − largeur)) + couches spatialisées + réverbération. DIRECTOR reste naturel et immobile (azimut 0, voix au centre) mais avec une orbite et une largeur réellement audibles ; CINEMATIC ouvre large, profond et fait respirer la perspective (distance, élévation, largeur, réflexions) selon l'activité et les moments ; DREAMSCAPE fait orbiter tout le morceau (gauche ↔ droite, ~0,085 Hz, trajectoire organique) avec un second trajet pour la bande aiguë (Focus Rotation sans séparation de sources), un trajet de profondeur et une élévation, la voix étant modérément mobile (×0,58) sans jamais être verrouillée au centre ni coupée. Aucun son, bruitage, texture ou nappe n'est ajouté ; la bibliothèque de 59 sons est déconnectée du chemin SMART. Focus Engine : niveau 1 = scène complète (corps/voix + aigu) ; niveau 2 = bande aiguë seule ; niveau 3 (séparation de sources) = étude non intégrée. L'Audio Quality Guardian surveille crête, true-peak estimé (Hermite ×4), largeur (side, corrélation) et équilibre RELATIFS à la source, dynamique, basses et bande corps/voix ; un drapeau doux réduit lentement la scène (jamais de retour au neutre), seul un veto dur neutralise. Demandé, accepté, réellement appliqué, atténué/neutralisé et la raison sont affichés séparément. Aucune écoute humaine ni mesure sur appareil n'est incluse dans ces diagnostics.",
            style = MaterialTheme.typography.labelSmall,
            color = SonicColors.TextSecondary,
        )
        Text(
            "Spatialisation v0.24 : bus de scène dédié (SpatialStageV024) avec panner HRTF-lite paramétrique (panoramique pleine plage, ITD 0,70 ms, ombre de tête, distance −11 dB + absorption de l'air, indice de hauteur, indice arrière simulé), trajectoires plein débattement (dont « pierre dans l'eau »), un seul ReverbUnit partagé pour les envois de scène et gain spatial explicite par cue. " +
                "Le gain demandé par le directeur est toujours confronté au gain réellement appliqué et à l'énergie latérale mesurée sur le signal rendu. Aucun lit de bruit continu en CINEMATIC / DREAMSCAPE. Aucune prétention au binaural 3D mesuré : le modèle est paramétrique et n'utilise aucun jeu de HRTF mesuré. " +
                "Les diagnostics ci-dessus sont des instantanés hors temps réel pris sur le thread de contrôle ; la colonne « réellement rendu » vient de la télémétrie du thread audio.",
            style = MaterialTheme.typography.labelSmall,
            color = SonicColors.TextSecondary,
        )
    }
}
