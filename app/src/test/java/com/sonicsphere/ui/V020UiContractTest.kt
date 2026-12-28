package com.sonicsphere.ui

import com.sonicsphere.core.atmosphere.AtmosphereDiagnostics
import com.sonicsphere.core.atmosphere.AtmosphereStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v0.20 — contract tests for the SMART Immersive 2.0 UI (JVM level). Real Compose and WebView
 * rendering tests live in androidTest; these tests lock the imposed texts, bridges, ordering and
 * the pure state-machine helpers that separate selection / activation / applied style.
 */
class V020UiContractTest {
    private fun source(path: String): String =
        listOf(File(path), File("app/$path")).first { it.isFile }.readText()

    @Test
    fun imposedStyleNamesAndDescriptionsAreExact() {
        assertEquals(listOf("DIRECTOR", "CINEMATIC", "DREAMSCAPE"), AtmosphereStyle.entries.map { it.displayName })
        assertEquals("Enrichissement subtil et naturel. Préservation maximale du morceau.", AtmosphereStyle.DIRECTOR.shortDescription)
        assertEquals("Profondeur, ampleur, tension musicale et accents cinématographiques.", AtmosphereStyle.CINEMATIC.shortDescription)
        assertEquals("Atmosphère aérienne, onirique et spatialisée.", AtmosphereStyle.DREAMSCAPE.shortDescription)
        val bridge = source("src/main/assets/plasma/bridge.js")
        for (s in AtmosphereStyle.entries) {
            assertTrue("bridge.js must contain ${s.displayName}", bridge.contains("name: '${s.displayName}'"))
            assertTrue("bridge.js must contain the imposed description of ${s.displayName}", bridge.contains("desc: '${s.shortDescription}'"))
        }
    }

    @Test
    fun plasmaBridgeExposesImmersive2SectionAtTopWithSeparateActions() {
        val bridge = source("src/main/assets/plasma/bridge.js")
        assertTrue(bridge.contains("sonic-immersive2-panel"))
        assertTrue(bridge.contains("SMART IMMERSIVE 2.0"))
        assertTrue(bridge.contains("setupImmersive2Panel(document.querySelector('main'), list.parentNode)"))
        assertTrue("panel inserted as first child of main", bridge.contains("anchor.insertBefore(im, anchor.firstChild)"))
        for (s in AtmosphereStyle.entries) assertTrue(bridge.contains("data-sonic-style=\"' + st.id + '\""))
        assertTrue(bridge.contains("post('smartStyle', styleId)"))
        assertTrue(bridge.contains("data-sonic-act=\"smartImmersive\""))
        assertTrue(bridge.contains("post('smartImmersive'"))
        // The click handler must NOT also send a SMART start for a style selection.
        val styleBranch = bridge.substring(bridge.indexOf("if ((el = t.closest('[data-sonic-style]')))"), bridge.indexOf("if ((el = t.closest('[data-sonic-act]')))"))
        assertTrue(styleBranch.contains("post('smartStyle', styleId)"))
        assertFalse("style selection must not post smart on", styleBranch.contains("post('smart'"))
        assertTrue(bridge.contains("role=\"radiogroup\""))
        assertTrue(bridge.contains("role=\"radio\""))
        assertTrue(bridge.contains("aria-checked"))
        assertTrue(bridge.contains("aria-live=\"polite\""))
        // Diagnostics are exposed outside the real-time thread.
        for (k in listOf(
            "smartAtmoDetectedEvent", "smartAtmoSelectedEvent", "smartAtmoRenderedEvent",
            "smartAtmoSelectedTextures", "smartAtmoRenderedTextures", "smartAtmoRequestedGains",
            "smartAtmoRenderedGains", "smartAtmoBedRmsDb", "smartAtmoBedPeak", "smartAtmoMusicPeak",
            "smartAtmoOutputPeak", "smartAtmoHeadroomDb", "smartAtmoLimiterActivityPct",
            "smartAtmoLimiterGrDb", "smartAtmoDuckDb", "smartAtmoActiveBlocks",
            "smartAtmoBusEnabled", "smartAtmoBusActive", "smartAtmoSource",
        )) assertTrue("bridge must display diagnostic $k", bridge.contains(k))
    }

    @Test
    fun plasmaScreenRoutesStyleAndActivationSeparatelyAndPublishesDiagnostics() {
        assertEquals(AtmosphereStyle.DIRECTOR, PlasmaControl.styleForName("DIRECTOR"))
        assertEquals(AtmosphereStyle.CINEMATIC, PlasmaControl.styleForName("cinematic"))
        assertEquals(AtmosphereStyle.DREAMSCAPE, PlasmaControl.styleForName("DREAMSCAPE"))
        assertNull(PlasmaControl.styleForName(""))
        assertNull(PlasmaControl.styleForName("UNKNOWN"))
        val screen = source("src/main/java/com/sonicsphere/ui/PlasmaScreen.kt")
        assertTrue(screen.contains("\"smartStyle\" -> styleForName(arg)?.let { hub.selectAtmosphereStyle(it) }"))
        assertTrue(screen.contains("\"smartImmersive\" -> hub.toggleSmartImmersive()"))
        for (k in listOf(
            "smartAtmoEnabled", "smartAtmoSelectedStyle", "smartAtmoAppliedStyle", "smartAtmoEngineStyle",
            "smartAtmoRequestedActive", "smartAtmoBusEnabled", "smartAtmoBusActive", "smartAtmoNoOp",
            "smartAtmoAppliedToAudio", "smartAtmoDetectedEvent", "smartAtmoRenderedEvent",
            "smartAtmoRenderedTextures", "smartAtmoRenderedGains", "smartAtmoBedRmsDb",
            "smartAtmoOutputPeak", "smartAtmoHeadroomDb", "smartAtmoLimiterActivityPct",
            "smartAtmoDuckDb", "smartAtmoLastActivityAgeMs",
        )) assertTrue("Plasma JSON must expose $k", screen.contains("o.put(\"$k\""))
    }

    @Test
    fun engineHubSelectionDoesNotSilentlyEnableOrStartSmart() {
        val hub = source("src/main/java/com/sonicsphere/service/EngineHub.kt")
        val start = hub.indexOf("fun selectAtmosphereStyle(style: AtmosphereStyle)")
        val end = hub.indexOf("fun toggleSmartImmersive()", start)
        assertTrue(start > 0 && end > start)
        val selectBody = hub.substring(start, end)
        assertTrue("select persists the style", selectBody.contains("smartConfig.copy(atmosphereStyle = style)"))
        assertFalse("select must not force atmosphereEnabled = true", selectBody.contains("atmosphereEnabled = true"))
        assertFalse("select must not force atmosphereEnabled = false", selectBody.contains("atmosphereEnabled = false"))
        assertFalse("select must not start SMART", selectBody.contains("automation = \"SMART\""))
        val toggleBody = hub.substring(end, hub.indexOf("fun setSmartPersonality", end))
        assertTrue("explicit activation exists", toggleBody.contains("smartConfig.copy(atmosphereEnabled = next)"))
        assertTrue("activation starts SMART when stopped", toggleBody.contains("automation = \"SMART\""))
        assertTrue("deactivation stops the bus immediately", toggleBody.contains("engine.setAtmosphere(false, null)"))
        assertTrue("deactivation is reliable (no stale wake-up)", toggleBody.contains("lastAtmoPushed = false"))
    }

    @Test
    fun bannerTextDistinguishesStoppedDisabledNoOpAnalyzingAndActive() {
        val diagOff = AtmosphereDiagnostics()
        val stopped = smartImmersiveBannerText(false, false, AtmosphereStyle.CINEMATIC, diagOff)
        assertTrue(stopped.contains("SMART est arrêté"))
        assertTrue(stopped.contains("CINEMATIC"))
        assertTrue(stopped.contains("Activez SMART Immersive"))

        val disabled = smartImmersiveBannerText(true, false, AtmosphereStyle.DREAMSCAPE, diagOff)
        assertTrue(disabled.contains("désactivé"))
        assertTrue(disabled.contains("pas appliqué"))
        assertTrue(disabled.contains("Activez SMART Immersive"))

        val noOp = smartImmersiveBannerText(true, true, AtmosphereStyle.DIRECTOR, AtmosphereDiagnostics(noOp = true, appliedToAudio = false))
        assertTrue(noOp.contains("NO_OP"))
        assertTrue(noOp.contains("inchangé"))

        val analyzing = smartImmersiveBannerText(true, true, AtmosphereStyle.DIRECTOR, AtmosphereDiagnostics(phase = "analyse", appliedToAudio = false))
        assertTrue(analyzing.contains("Analyse en cours"))
        assertTrue(analyzing.contains("aucun enrichissement"))

        val active = smartImmersiveBannerText(
            true, true, AtmosphereStyle.DREAMSCAPE,
            AtmosphereDiagnostics(appliedStyle = AtmosphereStyle.DREAMSCAPE, appliedToAudio = true, busActive = true),
        )
        assertTrue(active.contains("style appliqué : DREAMSCAPE"))
        assertTrue(active.contains("réellement rendu"))
    }

    @Test
    fun cardStateTextSeparatesSelectedAppliedAndInactive() {
        val sel = smartImmersiveCardStateText(AtmosphereStyle.CINEMATIC, false, false, AtmosphereStyle.CINEMATIC, AtmosphereDiagnostics())
        assertTrue(sel.contains("Sélectionné"))
        assertTrue(sel.contains("non appliqué"))
        val other = smartImmersiveCardStateText(AtmosphereStyle.DIRECTOR, false, false, AtmosphereStyle.CINEMATIC, AtmosphereDiagnostics())
        assertTrue(other.contains("Non sélectionné"))
        assertTrue(other.contains("inactif"))
        val disabled = smartImmersiveCardStateText(AtmosphereStyle.CINEMATIC, true, false, AtmosphereStyle.CINEMATIC, AtmosphereDiagnostics())
        assertTrue(disabled.contains("ambiance désactivée"))
        assertTrue(disabled.contains("non appliqué"))
        val applied = smartImmersiveCardStateText(
            AtmosphereStyle.DREAMSCAPE, true, true, AtmosphereStyle.DREAMSCAPE,
            AtmosphereDiagnostics(appliedStyle = AtmosphereStyle.DREAMSCAPE, appliedToAudio = true, busActive = true),
        )
        assertTrue(applied.contains("Actif"))
        assertTrue(applied.contains("rendu réellement"))
        val waiting = smartImmersiveCardStateText(
            AtmosphereStyle.DREAMSCAPE, true, true, AtmosphereStyle.DREAMSCAPE,
            AtmosphereDiagnostics(appliedStyle = AtmosphereStyle.DREAMSCAPE, appliedToAudio = true, busActive = false),
        )
        assertTrue(waiting.contains("Appliqué"))
        assertTrue(waiting.contains("en attente"))
    }

    @Test
    fun composeSmartScreenPutsPanelFirstAndKeepsExistingSections() {
        val screen = source("src/main/java/com/sonicsphere/ui/SmartScreen.kt")
        val panel = source("src/main/java/com/sonicsphere/ui/SmartImmersivePanel.kt")
        val panelCall = screen.indexOf("SmartImmersiveV020Panel(")
        val transport = screen.indexOf("SMART — analyse locale du signal")
        assertTrue("panel call before transport", panelCall in 0 until transport)
        for (needle in listOf(
            "heightIn(min = 88.dp)", "heightIn(min = 52.dp)", "immersive_style_", "immersive_activate_button",
            "immersive_status_banner", ".selectable(selected = isSelected, role = Role.RadioButton",
        )) assertTrue("panel must contain $needle", panel.contains(needle))
        // Existing legacy features preserved.
        for (needle in listOf(
            "Décision en cours", "Direction artistique", "IA musicale locale", "Verrouillage manuel",
            "Réglages SMART", "Auto EQ", "Historique SMART", "Démarrer SMART",
        )) assertTrue("SmartScreen must keep $needle", screen.contains(needle))
    }
}
