package com.sonicsphere.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Static verification of the HTML assets: Settings links, real visualizers, no synthetic loops. */
class NavigationAssetsTest {

    private val dir: File = listOf(File("src/main/assets/plasma"), File("app/src/main/assets/plasma")).firstOrNull { it.isDirectory }
        ?: error("plasma assets not found from ${File(".").absolutePath}")

    private val pages = listOf("home", "modes", "studio", "presets", "visualizer", "settings", "widget")

    @Test
    fun everyPageHasARealSettingsEntryPoint() {
        for (p in pages - "settings") {
            val html = File(dir, "$p.html").readText()
            assertTrue("$p.html must link to settings.html", html.contains("href=\"settings.html\""))
            assertTrue("$p.html Settings control must have an accessible label", html.contains("aria-label=\"Settings\""))
            assertFalse("$p.html must not use a dead Settings button", Regex("<button[^>]*aria-label=\"Settings\"").containsMatchIn(html))
            assertEquals("settings", PlasmaControl.pageForUrl("settings.html"))
        }
    }

    @Test
    fun settingsBackControlUsesRealHistoryAndEveryPageIsRoutable() {
        val settings = File(dir, "settings.html").readText()
        assertTrue(settings.contains("data-sonic-back"))
        for (p in pages) assertEquals(p, PlasmaControl.pageForUrl("$p.html"))
        val bridge = File(dir, "bridge.js").readText()
        assertTrue("bridge must call native back", bridge.contains("NB.back"))
        val settingsHandler = bridge.indexOf("closest('a[href][aria-label=\"Settings\"]")
        val guard = bridge.indexOf("if (!S) return;", settingsHandler)
        assertTrue("bridge must handle Settings inside the click handler before the state guard", settingsHandler > 0 && guard > settingsHandler)
        assertTrue("bridge must keep native navigation", bridge.contains("NB.nav"))
    }

    @Test
    fun syntheticCanvasLoopsAreRemovedFromSuppliedPages() {
        // home/modes/visualizer/widget used to run requestAnimationFrame loops with fake beat
        // animations. They must now be driven only by bridge.js with real engine data.
        for (p in listOf("home", "modes", "visualizer", "widget")) {
            val html = File(dir, "$p.html").readText()
            assertFalse("$p.html must not contain its synthetic inline script", html.contains("<script>\n"))
            assertFalse("$p.html must reference bridge.js", !html.contains("bridge.js"))
        }
    }

    @Test
    fun allSixVisualizerStylesArePresentAndMapped() {
        val html = File(dir, "visualizer.html").readText()
        for (style in listOf("plasma", "particles", "bars", "rings", "waveform", "neural")) {
            assertTrue("visualizer.html must offer $style", html.contains("data-style=\"$style\""))
        }
        val bridge = File(dir, "bridge.js").readText()
        for (token in listOf("'sonic_core'", "'particles'", "'spectrum'", "'orbital'", "'waveform'", "'neural'")) {
            assertTrue("bridge must map $token", bridge.contains(token))
        }
        assertTrue("waveform must be drawn from real PCM frames", bridge.contains("A.waveform"))
        assertTrue("visualizer must show an empty state", bridge.contains("EN VEILLE"))
        assertFalse("bypass must not freeze visualizers", bridge.contains("S.playing && !S.bypass"))
    }

    @Test
    fun outputControlsAreInjectedOnHomeAndSettings() {
        val bridge = File(dir, "bridge.js").readText()
        for (token in listOf("sonic-output-panel", "data-sonic-slider=\"volume\"", "data-sonic-norm=\"TRACK\"", "data-sonic-norm=\"SMART\"", "normTarget", "normTransition", "normPeak", "volumeStep", "volumeMute")) {
            assertTrue("bridge must provide $token", bridge.contains(token))
        }
        assertTrue("home and settings must host the output panel", bridge.contains("page !== 'home' && page !== 'settings'"))
    }

    @Test
    fun outputSlidersReactLiveAndNeverDrawStaleWaveform() {
        val bridge = File(dir, "bridge.js").readText()
        assertTrue("volume slider must post on live input", bridge.contains("document.addEventListener('input', onOutputSlider"))
        assertFalse("focused slider must stay in sync with external state", bridge.contains("document.activeElement !== outEls.volRange"))
        assertFalse("dead sliderMax residue", bridge.contains("sliderMax"))
        assertTrue("paused waveform must not draw a stale buffer", bridge.contains("var wave = on ? (A.waveform || []) : []"))
    }
}
