package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import com.sonicsphere.core.atmosphere.DirectionStatus
import com.sonicsphere.core.musicai.MusicAiState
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
                    if (state.smartConfig.personality == SmartPersonality.IMMERSIVE) "Directeur artistique continu : construit lui-même une combinaison d'effets (profondeur, largeur, diffusion, relief, mouvement lent ; réverbération ≤ 10 %, mouvement ≤ 0,10 Hz). Aucun preset n'est imposé."
                    else "Directeur discret : profils calmes, intensité plafonnée, amélioration fidèle et naturelle ; aucune nouvelle intervention si rien ne le justifie.",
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

            // ------------------------------------------------------------ SMART Immersive 2.0 (v0.19)
            run {
                val style = state.smartConfig.atmosphereStyle
                val activeNow = running && state.smartConfig.atmosphereEnabled
                val plan = if (running) decision?.atmospherePlan else null
                SectionCard(
                    title = "SMART Immersive 2.0 — Direction sonore",
                    subtitle = "Trois styles réellement appliqués au moteur : DIRECTOR, CINEMATIC, DREAMSCAPE",
                    accent = SonicColors.Violet,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        for (s in AtmosphereStyle.entries) {
                            val selected = style == s
                            Button(
                                onClick = {
                                    hub.selectAtmosphereStyle(s)
                                    cfg = cfg.copy(atmosphereEnabled = true, atmosphereStyle = s)
                                    notify("SMART Immersive : ${s.displayName} sélectionné")
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) SonicColors.Violet else SonicColors.Graphite700,
                                    contentColor = if (selected) Color.White else SonicColors.TextPrimary,
                                ),
                            ) {
                                Text(
                                    s.displayName,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillBadge("Sélection : ${style.displayName}", SonicColors.Violet)
                        if (activeNow && plan?.appliedToAudio == true) {
                            PillBadge("ACTIF dans le moteur", SonicColors.Success)
                        } else if (activeNow && plan?.noOp == true) {
                            PillBadge("Actif — aucun ajout", SonicColors.TextSecondary)
                        } else {
                            PillBadge("Non appliqué", SonicColors.Warning)
                        }
                    }
                    Text(style.shortDescription, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary)
                    Text(
                        "DIRECTOR reste discret et s'abstient sur un morceau déjà riche. CINEMATIC ajoute des nappes profondes, de la tension, des montées et des accents doux sur les événements musicaux (refrain, drop, rupture). DREAMSCAPE privilégie cristaux, chœur éthéré, souffle organique et un flottement spatial lent (jusqu'à 3 textures).",
                        style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary,
                    )
                    ToggleRow(
                        title = "Activer SMART Immersive",
                        subtitle = "Désactivé par défaut. Un clic sur un style active l'ambiance, démarre SMART si besoin et mémorise le choix après redémarrage.",
                        checked = cfg.atmosphereEnabled,
                        onCheckedChange = { enabled ->
                            push(cfg.copy(atmosphereEnabled = enabled))
                            notify(if (enabled) "SMART Immersive : activé" else "SMART Immersive : désactivé")
                        },
                    )
                    val statusText: String
                    val statusColor: Color
                    when {
                        !activeNow && !running -> {
                            statusText = "Analyse en cours : SMART est arrêté. Choisissez un style pour démarrer la direction sonore."
                            statusColor = SonicColors.Warning
                        }
                        !activeNow -> {
                            statusText = "SMART Immersive désactivé : sélectionnez un style ou activez l'ambiance pour appliquer ${style.displayName}."
                            statusColor = SonicColors.Warning
                        }
                        plan == null || plan.status == DirectionStatus.ANALYZING -> {
                            statusText = "Analyse en cours… (premier diagnostic après quelques centaines de millisecondes de signal)"
                            statusColor = SonicColors.Blue
                        }
                        plan.status == DirectionStatus.STOPPED -> {
                            statusText = "Aucun enrichissement nécessaire — ${plan.reason}"
                            statusColor = SonicColors.Warning
                        }
                        plan.noOp || plan.status == DirectionStatus.NO_OP -> {
                            statusText = "Aucun enrichissement nécessaire — ${plan.reason}"
                            statusColor = SonicColors.TextSecondary
                        }
                        plan.appliedToAudio && plan.usesLocalFallback -> {
                            statusText = "Mode local de secours utilisé — direction ${plan.style.displayName} appliquée · ${plan.source}"
                            statusColor = SonicColors.Cyan
                        }
                        plan.appliedToAudio -> {
                            statusText = "Direction sonore appliquée — ${plan.style.displayName} · ${plan.source}"
                            statusColor = SonicColors.Success
                        }
                        else -> {
                            statusText = "Analyse en cours… ${plan.reason}"
                            statusColor = SonicColors.Blue
                        }
                    }
                    InfoBanner(statusText, color = statusColor)
                    if (plan != null) {
                        StatRow("Style actif (moteur)", "${plan.style.displayName} · plafond ${(plan.maxBedLevel * 100).roundToInt()} % FS")
                        StatRow(
                            "Section estimée",
                            if (plan.section != "UNKNOWN" && plan.section.isNotBlank())
                                (SectionType.entries.firstOrNull { it.name == plan.section }?.label ?: plan.section) +
                                    " (confiance ${(plan.sectionConfidence * 100).roundToInt()} %)"
                            else "Indéterminée",
                        )
                        StatRow("Confiance de l'analyse", "${(plan.analysisConfidence * 100).roundToInt()} % — ${plan.source}")
                        StatRow("Tempo estimé (heuristique)", if (plan.bpm > 0f) "${plan.bpm.roundToInt()} BPM" else "Non estimé")
                        StatRow("Textures actives", if (plan.targets.isEmpty()) "Aucune" else plan.targets.joinToString(" · ") { "${it.name} ${(it.level * 100).toInt()} % FS" })
                        val ev = plan.events.firstOrNull()
                        StatRow("Événement synchronisé", if (ev != null) "${ev.kind.label} (intensité ${(ev.intensity * 100).roundToInt()} %)" else "Aucun")
                        if (plan.justification.isNotBlank()) {
                            Text(plan.justification, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        }
                    }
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

            // ------------------------------------------------------------ Artistic direction (v0.9)
            if (decision != null && running) {
                val art = decision.artistic
                SectionCard(
                    title = "Direction artistique",
                    subtitle = "Compréhension probabiliste locale — hypothèses, jamais des vérités",
                    accent = SonicColors.Violet,
                ) {
                    InfoBanner(
                        if (art.aiAvailable) "Analyse IA locale active (${art.estimator}). Les atmosphères restent des hypothèses probabilistes avec confiance et incertitude ; le directeur peut choisir de ne rien modifier."
                        else "Analyse IA : aucun modèle ML embarqué. ${art.estimator}. Les atmosphères sont des hypothèses probabilistes avec confiance et incertitude ; le directeur peut choisir de ne rien modifier.",
                        color = SonicColors.TextSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillBadge("Atmosphère : ${art.atmosphere.label}", SonicColors.Violet)
                        PillBadge("Confiance ${(art.confidence * 100).roundToInt()} %", confidenceColor(art.confidence))
                        PillBadge("Incertitude ${(art.uncertainty * 100).roundToInt()} %", SonicColors.TextSecondary)
                    }
                    if (art.hypotheses.size > 1) {
                        Text(
                            "Hypothèses : " + art.hypotheses.joinToString(" · ") { "${it.atmosphere.label} ${(it.probability * 100).roundToInt()} %" },
                            style = MaterialTheme.typography.bodySmall,
                            color = SonicColors.TextSecondary,
                        )
                    }
                    PillBadge(
                        when {
                            art.held -> "Intention précédente conservée"
                            art.silent -> "Silence : le directeur se retire"
                            art.active -> "Intervention artistique en cours (${art.layers.size} couche${if (art.layers.size > 1) "s" else ""})"
                            else -> "Le directeur choisit de ne pas intervenir"
                        },
                        when {
                            art.held -> SonicColors.Warning
                            art.active -> SonicColors.Success
                            else -> SonicColors.TextSecondary
                        },
                    )
                    Text(art.reason, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary)
                    if (art.silent) {
                        InfoBanner("Silence ou pause : les cibles reviennent progressivement au neutre et le mouvement est gelé.", color = SonicColors.Warning)
                    }
                    StatRow("Profondeur / largeur", "${(art.depth * 100).roundToInt()} % / ${(art.width * 100).roundToInt()} %")
                    StatRow("Proximité / diffusion / enveloppement", "${(art.proximity * 100).roundToInt()} % / ${(art.diffusion * 100).roundToInt()} % / ${(art.envelopment * 100).roundToInt()} %")
                    StatRow("Réverbération (cible, plafond 10 % de mix)", "${(art.ambience * 100).roundToInt()} %")
                    StatRow("Texture aérienne / chaleur", "${(art.textureAir * 100).roundToInt()} % / ${(art.textureWarmth * 100).roundToInt()} %")
                    StatRow("Relief / dynamique préservée", "${(art.relief * 100).roundToInt()} % / ${(art.dynamics * 100).roundToInt()} %")
                    StatRow("Anticipation de la montée", "${(art.anticipation * 100).roundToInt()} %")
                    StatRow(
                        "Mouvement spatial",
                        if (art.motion > 0.01f) "actif — vitesse cible %.3f Hz, cible ${(art.motion * 100).roundToInt()} %".format(art.motionSpeedHz)
                        else if (art.voiceAnchor) "suspendu (Voice Anchor)"
                        else "aucun",
                        valueColor = if (art.motion > 0.01f) SonicColors.Blue else SonicColors.TextSecondary,
                    )
                    StatRow("Voix protégée (Voice Anchor)", if (art.voiceAnchor) "Oui — proximité et clarté, espace contenu" else "Non")
                    StatRow("Lissage / transitions", "lissé avec limite de vitesse (transition indicative ${art.transitionMs} ms)")
                    if (art.layers.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text("Combinaison d'effets construite par le directeur", style = MaterialTheme.typography.labelSmall, color = SonicColors.Violet, fontWeight = FontWeight.SemiBold)
                        Text(
                            art.layers.joinToString(" · ") { l ->
                                val wet = if (l.type == com.sonicsphere.core.engine.EffectType.REVERB || l.type == com.sonicsphere.core.engine.EffectType.IMMERSIVE ||
                                    l.type == com.sonicsphere.core.engine.EffectType.SPATIAL_3D || l.type == com.sonicsphere.core.engine.EffectType.ORBIT_4D ||
                                    l.type == com.sonicsphere.core.engine.EffectType.HAAS_SPACE || l.type == com.sonicsphere.core.engine.EffectType.CROSSFEED)
                                    " (mix ${"%.0f".format(l.mix * 100)} %)" else ""
                                l.type.label + wet
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SonicColors.TextPrimary,
                        )
                    }
                    if (state.smartConfig.personality == SmartPersonality.BALANCED) {
                        Text(
                            "SMART Balanced poursuit un objectif propre : fidélité, naturel, stabilité stéréo, dynamique préservée. L'espace proposé est un sous-produit discret du calme et de la dynamique ; aucun mouvement, aucun relief, aucune coloration.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SonicColors.TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Modèles IA locaux (option)", style = MaterialTheme.typography.labelSmall, color = SonicColors.Violet, fontWeight = FontWeight.SemiBold)
                    ToggleRow(
                        title = "Autoriser les modèles IA locaux",
                        subtitle = "YAMNet (Apache-2.0, tags acoustiques) et CLAP2-M + emotion42 (Apache-2.0 / CC-BY-4.0 : émotions, arousal, valence) tournent hors du thread audio. Ce réglage autorise ou désactive leur appel ; désactivé, aucune inférence n'est lancée et aucun résultat n'est simulé.",
                        checked = cfg.aiEnabled,
                        onCheckedChange = { enabled ->
                            push(cfg.copy(aiEnabled = enabled))
                            notify(if (enabled) "Modèle IA local : autorisé (YAMNet + CLAP2-M)" else "Modèle IA local : désactivé")
                        },
                    )
                    ToggleRow(
                        title = "Mode économie de ressources",
                        subtitle = "Espace les inférences (CLAP2-M : 12 s au lieu de 6 s ; YAMNet : 7 s).",
                        checked = cfg.aiEconomyMode,
                        onCheckedChange = { eco ->
                            push(cfg.copy(aiEconomyMode = eco))
                            notify(if (eco) "IA locale : mode économie" else "IA locale : mode normal")
                        },
                    )
                }
            }

            // ------------------------------------------------------------ Local music AI (v0.16)
            run {
                val snap = state.musicAi
                val em = snap.analysis
                val ageOk = em != null && snap.analysisAgeMs in 0..20_000L
                SectionCard(
                    title = "IA musicale locale — CLAP2-M + emotion42",
                    subtitle = "Inférence réelle sur l'appareil : log-mel 128 × 10 s → embedding 640-d → 40 émotions, arousal, valence",
                    accent = SonicColors.Cyan,
                ) {
                    InfoBanner(
                        "CLAP2-M (LAION, poids Apache-2.0, tour audio int8 68,6 Mo) analyse 10 s du signal audio (avant DSP) ; les têtes emotion42 (CC-BY-4.0, 3,88 Mo, Kotlin pur) prédisent 40 émotions (0..5), l'arousal (0..5) et la valence (−2..+2). Les 42 sorties sont celles du modèle : aucune catégorie n'est inventée. La confiance affichée est un indice non calibré (stabilité + netteté + qualité du signal).",
                        color = SonicColors.TextSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PillBadge(
                            snap.state.label,
                            when (snap.state) {
                                MusicAiState.READY -> SonicColors.Success
                                MusicAiState.LOADING, MusicAiState.BUSY -> SonicColors.Blue
                                MusicAiState.ERROR, MusicAiState.TIMEOUT -> SonicColors.Danger
                                MusicAiState.DISABLED -> SonicColors.Warning
                                else -> SonicColors.TextSecondary
                            },
                        )
                        if (em != null) PillBadge("Fenêtre ${em.windows}", SonicColors.Violet)
                    }
                    Text(snap.statusLabel, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary)
                    if (snap.modelLabel.isNotBlank()) {
                        Text(
                            snap.modelLabel + if (snap.runtimeInfo.isNotBlank()) " · ${snap.runtimeInfo}" else "",
                            style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary,
                        )
                    }
                    if (snap.state == MusicAiState.ERROR || snap.state == MusicAiState.TIMEOUT) {
                        InfoBanner(
                            "Dernière erreur : ${snap.lastError.ifBlank { snap.statusLabel }}. Le moteur réessaie automatiquement ; aucun résultat n'est simulé en attendant.",
                            color = SonicColors.Danger,
                        )
                        OutlinedButton(onClick = { hub.smart.musicAi.retryNow() }, modifier = Modifier.fillMaxWidth()) { Text("Réessayer maintenant") }
                    }
                    if (em == null) {
                        EmptyHint(
                            if (!running) "Aucune analyse IA pour l'instant. Démarrez SMART pour activer l'analyse locale."
                            else "Aucune analyse IA pour l'instant : ${snap.statusLabel}",
                        )
                    } else {
                        if (!ageOk) {
                            InfoBanner(
                                "Dernier résultat : il y a ${(snap.analysisAgeMs / 1000L).coerceAtLeast(0L)} s (hors durée de fraîcheur de 20 s). Il n'est plus utilisé par le directeur.",
                                color = SonicColors.Warning,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PillBadge("Valence ${"%+.2f".format(em.valenceRaw)} (−2..+2)", SonicColors.Violet)
                            PillBadge("Arousal ${"%.2f".format(em.arousalRaw)} / 5", SonicColors.Blue)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PillBadge(
                                if (em.dominantMood != null) "Humeur dominante : ${em.dominantMood}" else "Aucune humeur saillante",
                                if (em.dominantMood != null) SonicColors.Success else SonicColors.TextSecondary,
                            )
                            PillBadge("Confiance ${(em.confidence * 100).roundToInt()} %", confidenceColor(em.confidence))
                            PillBadge("Incertitude ${(em.uncertainty * 100).roundToInt()} %", SonicColors.TextSecondary)
                        }
                        StatRow("Énergie (suit l'arousal, non prédite séparément)", "${(em.energy * 100).roundToInt()} %")
                        StatRow("Valence normalisée / arousal normalisé", "${(em.valence * 100).roundToInt()} % / ${(em.arousal * 100).roundToInt()} %")
                        StatRow("Stabilité temporelle (lissage EMA)", "${(em.stability * 100).roundToInt()} %")
                        StatRow("Latence de la dernière inférence", "${em.latencyMs.roundToInt()} ms")
                        StatRow("Dernières valeurs brutes (valence / arousal)", "${"%+.2f".format(em.lastRawValence)} / ${"%.2f".format(em.lastRawArousal)}")
                        StatRow(
                            "Changement sur la dernière fenêtre",
                            if (em.transition) "Oui (Δ ${"%.2f".format(em.change)}) — cadence accélérée" else "Non",
                        )
                        Spacer(Modifier.height(2.dp))
                        Text("Émotions prédites les plus fortes (brut 0..5 · z musique)", style = MaterialTheme.typography.labelSmall, color = SonicColors.Cyan, fontWeight = FontWeight.SemiBold)
                        Text(
                            em.moods.take(4).joinToString(" · ") { m -> "${m.name} ${"%.2f".format(m.raw)} (z ${"%+.2f".format(m.z)})" },
                            style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text("Plan d'ambiance artistique — prévisualisation", style = MaterialTheme.typography.labelSmall, color = SonicColors.Violet, fontWeight = FontWeight.SemiBold)
                        val plan = if (running) state.smartDecision?.atmospherePlan else null
                        if (plan == null) {
                            Text("Aucun plan (SMART arrêté ou analyse indisponible).", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        } else {
                            Text(
                                when {
                                    plan.phase == "arret" -> "Arrêt : ${plan.reason}"
                                    plan.targets.isEmpty() -> plan.reason
                                    else -> plan.reason + " — " + plan.targets.joinToString(" · ") { t -> "${t.name} ${"%.1f".format(t.level * 100)} %" } +
                                        " (plafond ${"%.0f".format(plan.maxBedLevel * 100)} %)"
                                },
                                style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary,
                            )
                            Text(
                                if (cfg.atmosphereEnabled) "Mode ${plan.style.label} · ${if (plan.appliedToAudio) "appliqué au bus d'ambiance" else "prévisualisation (aucune intervention pertinente)"}."
                                else "Mode ${plan.style.label} · prévisualisation uniquement : bus d'ambiance désactivé (opt-in).",
                                style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary,
                            )
                        }
                    }
                    if (snap.history.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text("Historique IA local (${snap.history.size} derniers résultats)", style = MaterialTheme.typography.labelSmall, color = SonicColors.Cyan, fontWeight = FontWeight.SemiBold)
                        Text(
                            snap.history.takeLast(6).joinToString("  →  ") { h -> "V ${"%+.1f".format(h.valenceRaw)} · A ${"%.1f".format(h.arousalRaw)}" },
                            style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary,
                        )
                    }
                    Text(
                        "Inférences : ${snap.successes} réussies · ${snap.failures} échecs · ${snap.timeouts} expirations" +
                            if (snap.lastSkipReason.isNotBlank()) " · en attente : ${snap.lastSkipReason}" else "",
                        style = MaterialTheme.typography.labelSmall, color = SonicColors.TextSecondary,
                    )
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
