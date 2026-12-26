package com.sonicsphere.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.sonicsphere.core.help.DiscoverStep
import com.sonicsphere.core.help.HelpContent
import com.sonicsphere.core.help.HelpTopic
import com.sonicsphere.service.HubState

/** "Découvrir Sonic Sphere": short guided tour of what the app really does. */
@Composable
fun DiscoverScreen(state: HubState, onNavigate: (AppScreen) -> Unit, onReplayTutorial: () -> Unit) {
    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoBanner(
                "Sonic Sphere améliore et spatialise le son qu'il traite lui-même : source de démonstration, sinus de test, fichier WAV importé ou capture externe autorisée par Android. Aucune permission INTERNET, tout est calculé sur l'appareil.",
                color = SonicColors.Blue,
            )
            for (step in HelpContent.discoverSteps) {
                SectionCard(title = step.title, accent = SonicColors.Violet) {
                    Text(step.text, style = MaterialTheme.typography.bodyMedium, color = SonicColors.TextPrimary)
                }
            }
            SectionCard(title = "État de votre appareil", accent = SonicColors.Cyan) {
                StatRow("Head Tracking effectif", state.headEffectiveMethod.label)
                StatRow("Capteur d'orientation", if (state.headSensorAvailable) "Détecté" else "Absent", valueColor = if (state.headSensorAvailable) SonicColors.Success else SonicColors.Warning)
                StatRow("Sortie audio", state.output.label)
                StatRow("Source active", state.sourceKind.label)
                StatRow("Visualiseur par défaut", VisualizerKind.fromKey(state.defaultVisualizer).label)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onNavigate(AppScreen.GUIDE) }, modifier = Modifier.weight(1f)) { Text("Guide complet") }
                Button(
                    onClick = onReplayTutorial,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = SonicColors.Blue, contentColor = Color(0xFF04121C)),
                ) { Text("Revoir le tutoriel") }
            }
            Text(
                "Rappel des limites : pas de traitement audio système global, pas de vrai suivi de tête natif ou par caméra dans cette version, spatialisation binaurale stéréo (pas de multicanal physique).",
                style = MaterialTheme.typography.bodySmall,
                color = SonicColors.TextSecondary,
            )
        }
    }
}

/** "Guide des fonctionnalités": one sheet per function with the 7 required fields. */
@Composable
fun GuideScreen() {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = selectedId?.let { HelpContent.topic(it) }
    GradientBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selected == null) {
                InfoBanner(
                    "Chaque fiche décrit ce que fait réellement le code : fonctionnement, utilité, paramètres, compatibilité matérielle et limites connues. Une fonction non implémentée est indiquée comme telle.",
                    color = SonicColors.TextSecondary,
                )
                for (topic in HelpContent.topics) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SonicColors.Graphite800.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, SonicColors.Outline),
                        modifier = Modifier.fillMaxWidth().clickable { selectedId = topic.id },
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(topic.name, style = MaterialTheme.typography.titleSmall, color = SonicColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            Text(topic.description, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextSecondary)
                        }
                    }
                }
            } else {
                TextButton(onClick = { selectedId = null }) { Text("← Tous les sujets") }
                HelpSheet(selected)
            }
        }
    }
}

@Composable
private fun HelpSheet(topic: HelpTopic) {
    SectionCard(title = topic.name, subtitle = "Fiche fonction · 7 points", accent = SonicColors.Blue) {
        Field("1 · Nom", topic.name)
        Field("2 · Description", topic.description)
        Field("3 · Fonctionnement", topic.howItWorks)
        Field("4 · Utilité", topic.purpose)
        Text("5 · Paramètres disponibles", style = MaterialTheme.typography.titleSmall, color = SonicColors.Blue)
        Bullets(topic.parameters)
        Field("6 · Compatibilité matérielle", topic.compatibility)
        Text("7 · Limitations connues", style = MaterialTheme.typography.titleSmall, color = SonicColors.Warning)
        Bullets(topic.limitations)
    }
}

@Composable
private fun Field(label: String, text: String) {
    Text(label, style = MaterialTheme.typography.titleSmall, color = SonicColors.Blue)
    Text(text, style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary)
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun Bullets(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (item in items) {
            Text("• $item", style = MaterialTheme.typography.bodySmall, color = SonicColors.TextPrimary)
        }
    }
}

/** First-launch tutorial (can be replayed from Settings). */
@Composable
fun TutorialDialog(onDone: () -> Unit) {
    var step by remember { mutableStateOf(0) }
    val steps: List<DiscoverStep> = HelpContent.discoverSteps
    val current = steps[step.coerceIn(0, steps.size - 1)]
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = SonicColors.Graphite800,
            border = BorderStroke(1.dp, SonicColors.Blue.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("SONIC SPHERE", style = MaterialTheme.typography.labelSmall, color = SonicColors.Blue, letterSpacing = 2.sp)
                Text("Premiers pas", style = MaterialTheme.typography.headlineSmall, color = SonicColors.TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in steps.indices) {
                        Box(
                            modifier = Modifier
                                .size(if (i == step) 9.dp else 7.dp)
                                .clip(CircleShape)
                                .background(if (i == step) SonicColors.Blue else SonicColors.Graphite600),
                        )
                    }
                }
                Text(current.title, style = MaterialTheme.typography.titleMedium, color = SonicColors.Blue)
                Text(current.text, style = MaterialTheme.typography.bodyMedium, color = SonicColors.TextPrimary)
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDone) { Text("Passer", color = SonicColors.TextSecondary) }
                    Button(
                        onClick = {
                            if (step >= steps.size - 1) onDone() else step++
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SonicColors.Blue, contentColor = Color(0xFF04121C)),
                    ) { Text(if (step >= steps.size - 1) "Commencer" else "Suivant") }
                }
            }
        }
    }
}
