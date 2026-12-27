package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.core.smart.SectionType
import com.sonicsphere.core.smart.SmartConfig
import com.sonicsphere.core.smart.SmartPersonality
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

@Composable
fun SmartScreen(hub: EngineHub, state: HubState, notify: (String) -> Unit) {
    val candidates = remember { ModeId.entries.filter { it in SmartConfig.DEFAULT_PROFILES } }
    // Seeded from the hub (a profile may carry its own SMART config); kept locally while editing.
    var cfg by remember { mutableStateOf(state.smartConfig) }
    val push: (SmartConfig) -> Unit = { next ->
        cfg = next
        hub.updateSmartConfig(next)
    }
    var lockChoice by remember { mutableStateOf<ModeId?>(null) }
    var history by remember { mutableStateOf(hub.smart.history) }
    val running = state.automation == "SMART"
    val decision = state.smartDecision

    LaunchedEffect(state.automation) {
        if (state.automation != "SMART") return@LaunchedEffect
        while (isActive) {
            history = hub.smart.history
            delay(900)
        }
    }

    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ------------------------------------------------------------ Transport
            SectionCard(title = "SMART — analyse locale du signal", subtitle = "Mesures DSP, règles pondérées, hystérésis, explications", accent = SonicColors.Success) {
                InfoBanner(
                    "SMART mesure le signal réellement traité (avant DSP), estime le type de contenu et choisit un profil expliqué avec un niveau de confiance. Aucun audio ne quitte l'appareil : l'application ne demande même pas la permission INTERNET.",
                    color = SonicColors.Success,
                )
                Button(
                    onClick = {
                        if (running) {
                            hub.stopSmart()
                            notify("SMART arrêté")
                        } else {
                            hub.updateSmartConfig(cfg)
                            hub.startSmart()
                            notify("SMART démarré : analyse en cours…")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (running) SonicColors.Danger else SonicColors.Success,
                        contentColor = if (running) Color.White else Color(0xFF04140F),
                    ),
                ) { Text(if (running) "Arrêter SMART" else "Démarrer SMART") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    for (p in SmartPersonality.entries) {
                        val selected = state.smartConfig.personality == p
                        OutlinedButton(
                            onClick = {
                                hub.setSmartPersonality(p.name)
                                cfg = cfg.copy(personality = p)
                                notify("Directeur : ${p.label}")
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = if (selected) SonicColors.Success else SonicColors.TextSecondary),
                        ) { Text(p.label) }
                    }
                }
                Text(
                    if (state.smartConfig.personality == SmartPersonality.IMMERSIVE) "Directeur immersif : profils 360/8D selon la section, espace élargi, ambiance discrète en montée et climax."
                    else "Directeur discret : profils calmes, intensité plafonnée, aucune nouvelle intervention si rien ne le justifie.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                if (!running) {
                    Text(
                        "SMART est arrêté. Le mode statique « ${state.activeModeName} » reste appliqué.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                } else if (decision == null) {
                    Text("Analyse en cours… (le premier diagnostic arrive après quelques centaines de millisecondes de signal.)", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                }
            }

            // ------------------------------------------------------------ Decision
            if (decision != null) {
                val spec = Modes.spec(decision.profile)
                SectionCard(title = "Décision en cours : ${spec.name}", subtitle = "Contenu estimé : ${decision.content.label}", accent = SonicColors.Success) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillBadge("Confiance ${(decision.confidence * 100).roundToInt()} %", confidenceColor(decision.confidence))
                        PillBadge("Intensité ${(decision.intensity * 100).roundToInt()} %", SonicColors.Blue)
                        if (decision.freezeMotion) PillBadge("Mouvement gelé", SonicColors.Warning)
                        if (decision.clippingWarning) PillBadge("Signal saturé", SonicColors.Danger)
                        if (decision.weakSignal) PillBadge("Signal faible", SonicColors.Warning)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillBadge(decision.personality.label, SonicColors.Violet)
                        if (decision.section != SectionType.UNKNOWN) PillBadge("Section estimée : ${decision.section.label}", SonicColors.Blue)
                        if (!decision.intervene) PillBadge("Aucune nouvelle intervention", SonicColors.TextSecondary)
                    }
                    Text(
                        "Directeur : ${decision.dominantElement.label} · tendance ${"%.1f".format(decision.energyTrendDb)} dB · tension ${(decision.tension * 100).roundToInt()} % · nouveauté ${(decision.novelty * 100).roundToInt()} %" +
                            (if (decision.section != SectionType.UNKNOWN) " · section ${(decision.sectionConfidence * 100).roundToInt()} % (estimation)" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.TextSecondary,
                    )
                    LinearProgressIndicator(
                        progress = { decision.confidence.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = confidenceColor(decision.confidence),
                        trackColor = SonicColors.Graphite700,
                    )
                    Text("Explication", style = MaterialTheme.typography.labelSmall, color = SonicColors.Success, fontWeight = FontWeight.SemiBold)
                    Text(decision.reason, style = MaterialTheme.typography.bodyMedium, color = SonicColors.TextPrimary)
                    if (decision.clippingWarning) {
                        InfoBanner("Signal saturé détecté : SMART évite les traitements aggravants et réduit l'intensité. Vérifiez le niveau de la source.", color = SonicColors.Danger)
                    }
                    if (decision.freezeMotion) {
                        InfoBanner("Silence ou pause : les trajectoires sont gelées et l'intensité revient progressivement au neutre.", color = SonicColors.Warning)
                    }
                    if (spec.disclaimer != null) {
                        InfoBanner(spec.disclaimer, color = SonicColors.Warning)
                    }
                    if (state.smartLocked) {
                        InfoBanner("Profil verrouillé : SMART continue de mesurer et d'expliquer, mais ne change plus de profil.", color = SonicColors.Blue)
                    }
                }
            }

            // ------------------------------------------------------------ Lock
            SectionCard(title = "Verrouillage manuel", subtitle = "Gardez la main sur le profil appliqué", accent = SonicColors.Blue) {
                val effectiveLock = lockChoice ?: decision?.profile ?: state.smartConfig.lockedProfile ?: ModeId.SPATIAL_3D
                ToggleRow(
                    title = "Verrouiller le profil",
                    subtitle = "Si verrouillé, SMART explique toujours le signal mais conserve le profil choisi ci-dessous.",
                    checked = state.smartLocked,
                    onCheckedChange = { locked ->
                        hub.lockSmart(locked, if (locked) effectiveLock else null)
                        notify(if (locked) "SMART verrouillé sur « ${Modes.spec(effectiveLock).name} »" else "Verrouillage SMART levé")
                    },
                )
                Text("Profil verrouillé", style = MaterialTheme.typography.labelSmall, color = SonicColors.Blue)
                ChipRow(
                    options = candidates.map { Modes.spec(it).name },
                    selectedIndex = candidates.indexOf(effectiveLock),
                    onSelect = { index ->
                        val chosen = candidates[index]
                        lockChoice = chosen
                        if (state.smartLocked) hub.lockSmart(true, chosen)
                    },
                )
            }

            // ------------------------------------------------------------ Settings
            SectionCard(title = "Réglages SMART", subtitle = "Sensibilité, catégories autorisées", accent = SonicColors.Violet) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Sensibilité de détection", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                    Text("${(cfg.sensitivity * 100).roundToInt()} %", style = MaterialTheme.typography.labelMedium, color = SonicColors.Blue)
                }
                Slider(
                    value = cfg.sensitivity.coerceIn(0f, 1f),
                    onValueChange = { v -> push(cfg.copy(sensitivity = v)) },
                    valueRange = 0f..1f,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Plus la sensibilité est haute, plus SMART détecte tôt (seuils abaissés). Une sensibilité basse privilégie la stabilité.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                Text("PROFILS QUE SMART PEUT CHOISIR", style = MaterialTheme.typography.labelSmall, color = SonicColors.Blue, fontWeight = FontWeight.SemiBold)
                MultiChipRow(
                    options = candidates.map { Modes.spec(it).name },
                    selectedIndices = candidates.mapIndexedNotNull { i, id -> if (id in cfg.enabledProfiles) i else null }.toSet(),
                    onToggle = { index ->
                        val id = candidates[index]
                        val base = cfg.enabledProfiles
                        val next = if (id in base) base - id else base + id
                        if (next.isEmpty()) {
                            notify("Gardez au moins un profil autorisé pour SMART.")
                        } else {
                            push(cfg.copy(enabledProfiles = next))
                        }
                    },
                    accent = SonicColors.Success,
                )
                Text(
                    "Profils autorisés : ${candidates.count { it in cfg.enabledProfiles }} / ${candidates.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
            }

            // ------------------------------------------------------------ Auto EQ
            SectionCard(title = "Auto EQ — équilibrage automatique", subtitle = "Mesure du spectre (10 bandes) puis correction bornée dans le mode CUSTOM", accent = SonicColors.Cyan) {
                Text(
                    "Auto EQ mesure le signal traité (avant DSP) pendant 1,6 s, compare chaque bande (31 Hz à 16 kHz) à la tendance moyenne du spectre et applique une correction de −3,5 à +3,5 dB dans une couche Graphic EQ. Le résultat est appliqué en mode CUSTOM (MIX/SMART s'arrêtent s'ils étaient actifs) et enregistré dans vos réglages. Ce n'est pas une calibration de casque mesurée : il équilibre le spectre de ce qui joue, sans créer de fréquences absentes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SonicColors.TextSecondary,
                )
                Button(
                    onClick = {
                        hub.runAutoEq()
                        notify("Auto EQ : analyse du signal en cours…")
                    },
                    enabled = state.playing && !state.autoEqPending,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (state.autoEqPending) "Analyse en cours…" else "Lancer Auto EQ") }
                if (!state.playing) {
                    Text(
                        "La lecture doit être active pour mesurer un signal (source de démo, WAV, sinus ou capture externe).",
                        style = MaterialTheme.typography.bodySmall,
                        color = SonicColors.Warning,
                    )
                }
                if (state.autoEqReport.isNotBlank()) {
                    InfoBanner(state.autoEqReport, color = SonicColors.Cyan)
                }
            }

            // ------------------------------------------------------------ Metrics
            if (decision != null) {
                val m = decision.metrics
                SectionCard(title = "Mesures locales", subtitle = "Fenêtre d'analyse : 4096 échantillons (FFT), hop 2048", accent = SonicColors.Cyan) {
                    if (!m.valid) {
                        EmptyHint("Pas encore assez de signal pour mesurer.")
                    } else {
                        StatRow("RMS", "%.1f dBFS".format(m.rmsDb))
                        StatRow("Crête", "%.2f (%.1f dBFS)".format(m.peak, 20f * kotlin.math.log10(m.peak.coerceAtLeast(1e-6f))))
                        StatRow("Facteur de crête (crest)", "%.1f dB".format(m.crestDb))
                        StatRow("Écart dynamique (σ RMS)", "%.1f dB".format(m.dynamicSpreadDb))
                        StatRow("Centroïde spectral", "%.0f Hz".format(m.spectralCentroidHz))
                        StatRow("Flux spectral", "%.3f (moy. %.3f)".format(m.spectralFlux, m.fluxAverage))
                        StatRow("Basses < 250 Hz", "${(m.lowRatio * 100).roundToInt()} %")
                        StatRow("Médiums 250 Hz–4 kHz", "${(m.midRatio * 100).roundToInt()} %")
                        StatRow("Aigus > 4 kHz", "${(m.highRatio * 100).roundToInt()} %")
                        StatRow("Bande voix 300–3400 Hz", "${(m.voiceBandRatio * 100).roundToInt()} %")
                        StatRow("Score voix (heuristique)", "%.2f".format(m.voiceScore))
                        StatRow("Modulation syllabique", "%.1f /s".format(m.syllableRateHz))
                        StatRow("Tempo estimé", if (m.tempoBpm > 0f) "%.0f BPM".format(m.tempoBpm) else "Non estimé")
                        StatRow("Confiance tempo", "${(m.tempoConfidence * 100).roundToInt()} %")
                        StatRow("Transitoire (dernier hop)", if (m.transient) "Oui" else "Non")
                        StatRow("Silence cumulé", "%.1f s".format(m.silenceMs / 1000f))
                        StatRow("Saturation détectée", if (m.clipping) "Oui" else "Non", valueColor = if (m.clipping) SonicColors.Danger else SonicColors.TextPrimary)
                        InfoBanner(
                            "Ces valeurs sont des estimations locales (le tempo et la voix sont heuristiques). Elles expliquent les décisions mais ne sont pas une vérité absolue.",
                            color = SonicColors.TextSecondary,
                        )
                    }
                }
            }

            // ------------------------------------------------------------ History
            SectionCard(title = "Historique SMART", subtitle = "Décisions et changements récents (stockage local)", accent = SonicColors.Success) {
                OutlinedButton(
                    onClick = {
                        hub.clearSmartHistory()
                        history = emptyList()
                        notify("Historique SMART effacé")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Effacer l'historique") }
                if (history.isEmpty()) {
                    EmptyHint("Aucun événement pour l'instant.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (ev in history.reversed().take(15)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SonicColors.Graphite700.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, SonicColors.Outline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PillBadge(Modes.spec(ev.profile).name, SonicColors.Success)
                                        PillBadge(ev.content.label, SonicColors.Blue)
                                        Text("${(ev.confidence * 100).roundToInt()} %", style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary)
                                    }
                                    Text(ev.reason, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
            InfoBanner(
                "Différence avec MIX : MIX suit vos règles (scènes, tempo) sans écouter le contenu ; SMART écoute le signal localement et décide selon ce qu'il mesure.",
                color = SonicColors.Violet,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun confidenceColor(c: Float): Color = when {
    c >= 0.7f -> SonicColors.Success
    c >= 0.45f -> SonicColors.Warning
    else -> SonicColors.TextSecondary
}
