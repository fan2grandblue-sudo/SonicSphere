package com.sonicsphere.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sonicsphere.core.atmosphere.AtmosphereDiagnostics
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * v0.20 — real Compose UI tests (instrumented, emulator API 35) for the mandatory
 * "SMART IMMERSIVE 2.0" section on a Pixel-6a-like viewport (360 × 760 dp).
 * These tests render the real composable; they are not source-string checks.
 */
@RunWith(AndroidJUnit4::class)
class SmartImmersivePanelUiTest {
    @get:Rule val rule = createComposeRule()

    private fun setPanel(
        running: Boolean,
        enabled: Boolean,
        selected: AtmosphereStyle,
        diag: AtmosphereDiagnostics = AtmosphereDiagnostics(),
        onSelect: (AtmosphereStyle) -> Unit = {},
        onToggle: () -> Unit = {},
    ) {
        rule.setContent {
            SonicSphereTheme {
                Box(modifier = Modifier.size(360.dp, 760.dp).background(SonicColors.Graphite900)) {
                    SmartImmersiveV020Panel(
                        running = running, enabled = enabled, selected = selected, diag = diag,
                        onSelectStyle = onSelect, onToggleActivation = onToggle,
                    )
                }
            }
        }
    }

    private fun hasText(text: String, substring: Boolean = false): Boolean =
        rule.onAllNodesWithText(text, substring = substring, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun threeLargeCardsFitPixel6aFirstScreenWithImposedTextsAndSelectedState() {
        setPanel(running = false, enabled = false, selected = AtmosphereStyle.DIRECTOR)
        rule.onNodeWithTag("smart_immersive_2_0_panel").assertIsDisplayed()
        for (style in AtmosphereStyle.entries) {
            val card = rule.onNodeWithTag("immersive_style_${style.name}")
            card.assertIsDisplayed()
            card.assertHeightIsAtLeast(88.dp)
            assertTrue("${style.displayName} name visible", hasText(style.displayName))
            assertTrue("${style.displayName} imposed description visible", hasText(style.shortDescription))
        }
        rule.onNodeWithTag("immersive_style_DIRECTOR").assertIsSelected()
        rule.onNodeWithTag("immersive_style_CINEMATIC").assertIsNotSelected()
        rule.onNodeWithTag("immersive_style_DREAMSCAPE").assertIsNotSelected()
        rule.onNodeWithTag("immersive_activate_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Démarrer SMART + activer l'immersive").assertIsDisplayed()
        assertTrue("Section title visible", hasText("SMART IMMERSIVE 2.0"))
        assertTrue("Honest stopped banner", hasText("SMART est arrêté", substring = true))
        assertTrue("Selected but not applied state", hasText("Sélectionné — SMART arrêté, non appliqué"))
    }

    @Test
    fun selectingStyleGivesImmediateVisualFeedbackWithoutPretendingApplied() {
        rule.setContent {
            SonicSphereTheme {
                var selected by remember { mutableStateOf(AtmosphereStyle.DIRECTOR) }
                Box(modifier = Modifier.size(360.dp, 760.dp).background(SonicColors.Graphite900)) {
                    SmartImmersiveV020Panel(
                        running = false, enabled = false, selected = selected,
                        diag = AtmosphereDiagnostics(),
                        onSelectStyle = { selected = it }, onToggleActivation = {},
                    )
                }
            }
        }
        rule.onNodeWithTag("immersive_style_CINEMATIC").performClick()
        rule.onNodeWithTag("immersive_style_CINEMATIC").assertIsSelected()
        rule.onNodeWithTag("immersive_style_DIRECTOR").assertIsNotSelected()
        assertTrue("Banner still says SMART is stopped and style not applied", hasText("SMART est arrêté", substring = true))
        assertTrue("Banner names the newly selected style", hasText("Style sélectionné : CINEMATIC", substring = true))
        assertTrue("No active badge when nothing is applied", !hasText("ACTIF · APPLIQUÉ"))
        assertTrue("State line says selected not applied", hasText("Sélectionné — SMART arrêté, non appliqué"))
    }

    @Test
    fun smartRunningWithDisabledAmbienceExplainsAndOffersExplicitActivation() {
        var toggles = 0
        setPanel(
            running = true, enabled = false, selected = AtmosphereStyle.CINEMATIC,
            diag = AtmosphereDiagnostics(selectedStyle = AtmosphereStyle.CINEMATIC),
            onToggle = { toggles++ },
        )
        assertTrue("Explicit disabled explanation", hasText("SMART Immersive est désactivé", substring = true))
        assertTrue("Says the style is not applied", hasText("n'est pas appliqué", substring = true))
        assertTrue("Asks for explicit activation", hasText("Activez SMART Immersive", substring = true))
        assertTrue("No active badge while disabled", !hasText("ACTIF · APPLIQUÉ"))
        rule.onNodeWithText("Activer SMART Immersive").assertIsDisplayed()
        rule.onNodeWithTag("immersive_activate_button").performClick()
        assertEquals("Activation callback invoked once", 1, toggles)
        assertTrue("Disabled card state", hasText("Sélectionné — ambiance désactivée, non appliqué"))
    }

    @Test
    fun activationButtonDrivesStoppedThenActiveThenDeactivatedFlow() {
        rule.setContent {
            SonicSphereTheme {
                var running by remember { mutableStateOf(false) }
                var enabled by remember { mutableStateOf(false) }
                var diag by remember { mutableStateOf(AtmosphereDiagnostics()) }
                Box(modifier = Modifier.size(360.dp, 760.dp).background(SonicColors.Graphite900)) {
                    SmartImmersiveV020Panel(
                        running = running, enabled = enabled, selected = AtmosphereStyle.DIRECTOR, diag = diag,
                        onSelectStyle = {},
                        onToggleActivation = {
                            if (!running) {
                                running = true; enabled = true
                                diag = AtmosphereDiagnostics(appliedStyle = AtmosphereStyle.DIRECTOR, appliedToAudio = false, phase = "analyse")
                            } else if (enabled) {
                                enabled = false; diag = AtmosphereDiagnostics()
                            } else {
                                enabled = true
                                diag = AtmosphereDiagnostics(appliedStyle = AtmosphereStyle.DIRECTOR, appliedToAudio = true, busEnabled = true, busActive = true, phase = "maintien")
                            }
                        },
                    )
                }
            }
        }
        rule.onNodeWithText("Démarrer SMART + activer l'immersive").performClick()
        rule.onNodeWithText("Désactiver SMART Immersive").assertIsDisplayed()
        assertTrue("Analyzing banner after explicit activation", hasText("Analyse en cours", substring = true))
        rule.onNodeWithText("Désactiver SMART Immersive").performClick()
        rule.onNodeWithText("Activer SMART Immersive").assertIsDisplayed()
        assertTrue("Disabled banner after deactivation", hasText("SMART Immersive est désactivé", substring = true))
    }

    @Test
    fun activeAppliedDreamscapeShowsRealRenderedDiagnosticsAndCapturesScreenshot() {
        val diag = AtmosphereDiagnostics(
            selectedStyle = AtmosphereStyle.DREAMSCAPE, appliedStyle = AtmosphereStyle.DREAMSCAPE,
            engineStyle = AtmosphereStyle.DREAMSCAPE, requestedActive = true, busEnabled = true, busActive = true,
            analysisSource = "Mode local de secours (analyse DSP légère)", analysisConfidence = 0.66f,
            usesLocalFallback = true, phase = "maintien", section = "CHORUS", noOp = false, appliedToAudio = true,
            justification = "Loyer onirique retenu",
            detectedEvent = "Refrain", selectedEvent = "Pluie de cristaux", renderedEvent = "Pluie de cristaux",
            selectedTextures = listOf("Chœur éthéré", "Cristaux cristallins"),
            renderedTextures = listOf("Chœur éthéré", "Cristaux cristallins"),
            requestedLayerGains = "Chœur éthéré 0.140 · Cristaux cristallins 0.110",
            renderedLayerGains = "Chœur éthéré 0.138 · Cristaux cristallins 0.108",
            bedRmsDb = -28.4f, bedPeak = 0.09f, musicPeak = 0.71f, outputPeak = 0.79f, headroomDb = 2.1f,
            limiterActivityPct = 0f, limiterGrDb = 0f, musicDuckDb = -0.35f,
            eventsPlayed = 1, eventsCompleted = 1, activeBlocks = 500, lastActivityAgeMs = 12,
        )
        setPanel(running = true, enabled = true, selected = AtmosphereStyle.DREAMSCAPE, diag = diag)
        rule.onNodeWithTag("immersive_style_DREAMSCAPE").assertIsSelected()
        assertTrue("Active applied badge visible", hasText("ACTIF · APPLIQUÉ"))
        assertTrue("Active banner says really rendered", hasText("ajout réellement rendu par le moteur", substring = true))
        assertTrue("Applied style named", hasText("Style appliqué : DREAMSCAPE", substring = true))
        assertTrue("Rendered textures diagnostic", hasText("Chœur éthéré · Cristaux cristallins"))
        assertTrue("Rendered gains diagnostic", hasText("Chœur éthéré 0.138 · Cristaux cristallins 0.108"))
        assertTrue("Analysis source diagnostic", hasText("Mode local de secours (analyse DSP légère) · 66 % (repli local)"))
        assertTrue("Detected/selected/rendered events", hasText("Refrain / Pluie de cristaux / Pluie de cristaux"))
        assertTrue("Bus RMS diagnostic", hasText("-28.4 dBFS / 0.090 FS"))
        assertTrue("Limiter activity diagnostic", hasText("0.0 % des blocs actifs / 0.00 dB"))
        assertTrue("Ducking diagnostic", hasText("-0.35 dB"))
        assertTrue("Events counters", hasText("1 / 1 · blocs actifs 500", substring = true))

        // Capture a real screenshot of the rendered Compose panel for the v0.20 UI report.
        runCatching {
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir("screenshots")
            if (dir != null) {
                dir.mkdirs()
                FileOutputStream(File(dir, "smart_immersive_compose_active.png")).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
    }

    @Test
    fun noOpAndAnalyzingStatesNeverClaimAnAddition() {
        setPanel(
            running = true, enabled = true, selected = AtmosphereStyle.DIRECTOR,
            diag = AtmosphereDiagnostics(noOp = true, appliedToAudio = false, phase = "abstention"),
        )
        assertTrue("NO_OP banner", hasText("NO_OP", substring = true))
        assertTrue("NO_OP preserves music", hasText("le morceau reste inchangé", substring = true))
        assertTrue("No active badge in NO_OP", !hasText("ACTIF · APPLIQUÉ"))
        assertTrue("NO_OP card state", hasText("Sélectionné — aucun enrichissement nécessaire"))
    }

    @Test
    fun analyzingStateIsHonest() {
        setPanel(
            running = true, enabled = true, selected = AtmosphereStyle.CINEMATIC,
            diag = AtmosphereDiagnostics(
                selectedStyle = AtmosphereStyle.CINEMATIC,
                appliedStyle = AtmosphereStyle.CINEMATIC,
                analysisSource = "Analyse locale légère (DSP)",
                phase = "analyse", appliedToAudio = false, busEnabled = false, busActive = false,
            ),
        )
        assertTrue("Analyzing banner", hasText("Analyse en cours", substring = true))
        assertTrue("Analyzing banner says no enrichment yet", hasText("aucun enrichissement n'est encore rendu", substring = true))
        assertTrue("Selected not applied badge", hasText("EN ATTENTE"))
        assertTrue("No active badge while analyzing", !hasText("ACTIF · APPLIQUÉ"))
    }

    @Test
    fun selectedStyleAndAppliedStyleAreDistinguishedDuringProgressiveChange() {
        setPanel(
            running = true, enabled = true, selected = AtmosphereStyle.DIRECTOR,
            diag = AtmosphereDiagnostics(
                selectedStyle = AtmosphereStyle.DIRECTOR, appliedStyle = AtmosphereStyle.CINEMATIC,
                engineStyle = AtmosphereStyle.CINEMATIC, requestedActive = true, busEnabled = true, busActive = true,
                appliedToAudio = true, phase = "transition",
                selectedTextures = listOf("Voile d'air"), renderedTextures = listOf("Cordes de tension"),
            ),
        )
        rule.onNodeWithTag("immersive_style_DIRECTOR").assertIsSelected()
        assertTrue("Banner shows applied style CINEMATIC", hasText("style appliqué : CINEMATIC", substring = true))
        assertTrue("Banner mentions the selected style in transition", hasText("sélection : DIRECTOR", substring = true))
        assertTrue("Applied card marked ACTIF · APPLIQUÉ", hasText("ACTIF · APPLIQUÉ"))
        assertTrue("Applied card explains transition", hasText("Style encore appliqué pendant la transition"))
        assertTrue("Selected card waiting", hasText("EN ATTENTE"))
        assertTrue("Selected card text shows progressive transition", hasText("Sélectionné — transition progressive en cours"))
    }
}
