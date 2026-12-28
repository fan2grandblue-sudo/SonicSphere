package com.sonicsphere.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v0.21 — UI contract (JVM level): the SMART tab replaces "Visualiseur" in the main navigation,
 * the Visualizer is relocated to Settings, the Plasma smart.html page exposes the v0.21 sections
 * (musical analysis, staging/rest, real rendered state, spherical propagation, style settings,
 * advanced diagnostics) and the Compose panel keeps every v0.20 identifier.
 * Real WebView / Compose rendering is covered by androidTest (not executed on a device here).
 */
class V021UiContractTest {
    private fun source(path: String): String =
        listOf(File(path), File("app/$path")).first { it.isFile }.readText()

    private val plasma = "src/main/assets/plasma"

    @Test
    fun smartTabReplacesVisualizerInEveryMainNavigation() {
        val pages = listOf("home.html", "modes.html", "studio.html", "presets.html", "visualizer.html", "smart.html")
        for (p in pages) {
            val html = source("$plasma/$p")
            val nav = html.substring(html.lastIndexOf("<nav"))
            assertTrue("$p: main nav links to smart.html", nav.contains("href=\"smart.html\""))
            assertTrue("$p: main nav shows the SMART label", nav.contains(">SMART</span>"))
            assertTrue("$p: main nav uses the auto_awesome icon", nav.contains(">auto_awesome</span>"))
            assertFalse("$p: main nav must not link to the Visualizer anymore", nav.contains("visualizer.html"))
            assertFalse("$p: main nav has no Visualiseur label", nav.contains(">Visualis"))
        }
        // smart.html itself highlights the SMART tab; other pages leave it neutral.
        val smartActive = source("$plasma/smart.html")
        assertTrue(smartActive.contains("<a href=\"smart.html\" class=\"flex flex-col items-center justify-center gap-1 py-1 rounded-sm accent-text\">"))
        for (p in pages - "smart.html") {
            val html = source("$plasma/$p")
            val nav = html.substring(html.lastIndexOf("<nav"))
            assertFalse("$p: SMART tab is not the active one", nav.contains("href=\"smart.html\" class=\"flex flex-col items-center justify-center gap-1 py-1 rounded-sm accent-text\""))
        }
    }

    @Test
    fun visualizerIsRelocatedToSettingsSection() {
        val settings = source("$plasma/settings.html")
        assertTrue(settings.contains("VISUALISATION"))
        assertTrue(settings.contains("id=\"st-open-visualizer\""))
        assertTrue(settings.contains("href=\"visualizer.html\""))
        assertTrue("the relocated entry explains what it opens", settings.contains("Visualiseur"))
        // The visualizer page itself still exists with its own nav pointing to SMART.
        val vis = source("$plasma/visualizer.html")
        assertTrue(vis.contains("href=\"smart.html\""))
        // Compose Settings keeps an explicit button to the visualizer screen.
        val screen = source("src/main/java/com/sonicsphere/ui/SettingsScreen.kt")
        assertTrue(screen.contains("Text(\"Visualiseur (rendus temps réel)\")"))
        assertTrue(screen.contains("onNavigate(AppScreen.VISUALIZER)"))
    }

    @Test
    fun smartHtmlPageIsAutonomousWithCompactTitleAndAllV021Sections() {
        val html = source("$plasma/smart.html")
        assertTrue(html.contains("<title>Sonic Sphere — SMART</title>"))
        assertEquals("a single compact <h1> outside <main>", 1, Regex("<h1").findAll(html).count())
        val h1 = html.indexOf("<h1")
        val main = html.indexOf("<main")
        assertTrue("h1 is before <main>", h1 in 0 until main)
        assertTrue("title text", html.contains(">SMART</h1>"))
        assertTrue("subtitle", html.contains("Direction musicale, mise en scène et immersion."))
        assertTrue("smart-root container", html.contains("id=\"smart-root\""))
        assertTrue("smart-list inside main", html.indexOf("id=\"smart-list\"") > main)
        // Sections and their visible labels.
        val sections = linkedMapOf(
            "smart-analysis-panel" to "ANALYSE MUSICALE",
            "smart-scene-panel" to "MISE EN SCÈNE",
            "smart-state-panel" to "ÉTAT RÉEL DES EFFETS",
            "smart-spatial-panel" to "SPATIALISATION SPHÉRIQUE",
            "smart-styles-panel" to "RÉGLAGES DES STYLES",
            "smart-advanced-panel" to "DIAGNOSTICS — SECTION AVANCÉE (HORS TEMPS RÉEL)",
        )
        var last = -1
        for ((id, label) in sections) {
            val at = html.indexOf("id=\"$id\"")
            assertTrue("section $id present", at > main)
            assertTrue("section $id is after the previous one", at > last)
            last = at
            assertTrue("section $id shows '$label'", html.contains(label))
        }
        assertTrue("advanced diagnostics uses a collapsed details", html.contains("<details id=\"smart-advanced-panel\""))
        assertTrue("advanced diagnostics pre", html.contains("id=\"sonic-imm-diag2\""))
        // Honest wording: heuristics (not emotion AI) and stereo illusion (not binaural).
        assertTrue(html.contains("aucune prétention au binaural 3D"))
        assertTrue(html.contains("Source centrée") || html.contains("source centrée"))
        assertTrue(html.contains("repos artistique"))
        // All dynamic fields are present for bridge.js.
        for (id in listOf(
            "smart-an-char-badge", "smart-an-char", "smart-an-reason", "smart-an-metrics",
            "smart-scene-badge", "smart-scene-line", "smart-scene-rest",
            "smart-state-badge", "smart-state-textures", "smart-state-events", "smart-state-bus", "smart-state-note",
            "smart-sphere-badge", "smart-sphere-line",
        )) assertTrue("smart.html must contain #$id", html.contains("id=\"$id\""))
        // Selection never activates SMART.
        assertTrue(html.contains("La sélection d'un style n'active jamais SMART ni l'ambiance"))
    }

    @Test
    fun plasmaBridgeDrivesTheSmartPageAndLeavesModesLight() {
        val bridge = source("$plasma/bridge.js")
        assertTrue(bridge.contains("function setupSmartPage()"))
        assertTrue(bridge.contains("if (page !== 'smart') return;"))
        assertTrue("v0.20 immersive panel still mounted on the SMART page", bridge.contains("setupImmersive2Panel(document.querySelector('main'), list.parentNode)"))
        assertTrue("anchor rule kept", bridge.contains("anchor.insertBefore(im, anchor.firstChild)"))
        assertTrue("automation panel inserted before the rich sections", bridge.contains("list.parentNode.insertBefore(box, list)"))
        // v0.21 fields displayed by renderSmart / diagnostics.
        for (k in listOf(
            "smartAtmoCharacter", "smartAtmoCharacterConfidence", "smartAtmoCharacterReason",
            "smartAtmoScene", "smartAtmoSceneRemainingSec", "smartAtmoRest", "smartAtmoRestRemainingSec",
            "smartAtmoSphereSelected", "smartAtmoSphereRendered", "smartAtmoSpheresPlayed", "smartAtmoSpheresCompleted",
        )) assertTrue("bridge.js must read $k", bridge.contains(k))
        for (id in listOf(
            "smart-an-char", "smart-an-char-badge", "smart-an-reason", "smart-an-metrics",
            "smart-scene-line", "smart-scene-rest", "smart-scene-badge",
            "smart-state-textures", "smart-state-events", "smart-state-bus", "smart-state-badge",
            "smart-sphere-line", "smart-sphere-badge", "sonic-imm-diag2",
        )) assertTrue("bridge.js must render #$id", bridge.contains("'$id'"))
        // renderImmersive2 keeps accepting the 'smart' page.
        val render = bridge.substring(bridge.indexOf("function renderImmersive2(s) {"), bridge.indexOf("function renderSmart(s) {"))
        assertTrue(render.contains("page !== 'smart'"))
        assertTrue(render.contains("smartAtmoCharacterConfidence"))
        // Modes tab stays light: setupModesExtras no longer builds anything.
        val modes = bridge.substring(bridge.indexOf("function setupModesExtras() {"), bridge.indexOf("function renderSmart(s) {"))
        assertTrue(modes.contains("v0.21"))
        assertFalse("setupModesExtras must not create DOM", modes.contains("createElement"))
        assertFalse("setupModesExtras must not inject HTML", modes.contains("innerHTML"))
    }

    @Test
    fun composeNavigationPromotesSmartAndKeepsVisualizerAsSecondaryScreen() {
        val root = source("src/main/java/com/sonicsphere/ui/SonicAppRoot.kt")
        assertTrue(root.contains("SMART(\"SMART\", \"Direction musicale & immersive\", Icons.Default.Star, true)"))
        assertTrue(root.contains("VISUALIZER(\"Visualiseur\", \"Six rendus temps réel\", Icons.Default.Star, false)"))
        val smart = root.substring(root.indexOf("SMART(\"SMART\""), root.indexOf("VISUALIZER(\"Visualiseur\""))
        assertTrue("SMART is a main tab", smart.contains("true)"))
        val vis = root.substring(root.indexOf("VISUALIZER(\"Visualiseur\""), root.indexOf("VISUALIZER(\"Visualiseur\"") + 140)
        assertTrue("VISUALIZER is not a main tab", vis.contains("false)"))
        assertTrue("mainTabs only filters isMainTab", root.contains("AppScreen.entries.filter { it.isMainTab }"))
        assertTrue("SMART screen is routed", root.contains("AppScreen.SMART -> SmartScreen(hub, state, notify = notify)"))
        assertTrue("Visualizer screen is still routed", root.contains("AppScreen.VISUALIZER -> VisualizerScreen(hub, state)"))
    }

    @Test
    fun plasmaScreenRoutesSmartHtmlAndPublishesV021Diagnostics() {
        val screen = source("src/main/java/com/sonicsphere/ui/PlasmaScreen.kt")
        assertTrue(screen.contains("\"smart.html\", \"plasma_smart.html\" -> \"smart\""))
        for (k in listOf(
            "smartAtmoCharacter", "smartAtmoCharacterConfidence", "smartAtmoCharacterReason",
            "smartAtmoScene", "smartAtmoSceneRemainingSec", "smartAtmoRest", "smartAtmoRestRemainingSec",
            "smartAtmoSphereSelected", "smartAtmoSphereRendered", "smartAtmoSpheresPlayed", "smartAtmoSpheresCompleted",
        )) assertTrue("Plasma JSON must expose $k", screen.contains("o.put(\"$k\""))
        // v0.20 contract (unchanged): selection and activation are separate messages.
        assertTrue(screen.contains("\"smartStyle\" -> styleForName(arg)?.let { hub.selectAtmosphereStyle(it) }"))
        assertTrue(screen.contains("\"smartImmersive\" -> hub.toggleSmartImmersive()"))
    }

    @Test
    fun composeSmartPanelAddsV021BlocksAfterExistingDiagnosticsAndKeepsV020Tags() {
        val panel = source("src/main/java/com/sonicsphere/ui/SmartImmersivePanel.kt")
        // v0.23: the Compose SMART panel now shows the event-driven staging diagnostics
        // (selected vs really rendered); the v0.21 static labels were replaced by the v0.23 ones.
        for (needle in listOf(
            "Mise en scène événementielle (v0.23)",
            "Événement détecté",
            "Scène choisie · repos / NO_OP",
            "Mouvement spatial choisi",
            "Effet réellement rendu",
            "Bus de scène (état / RMS / crête)",
            "Repos artistique",
            "NO_OP",
        )) assertTrue("panel must contain $needle", panel.contains(needle))
        // All v0.20 identifiers/texts are kept.
        for (needle in listOf(
            "heightIn(min = 88.dp)", "heightIn(min = 52.dp)", "immersive_style_", "immersive_activate_button",
            "immersive_status_banner", ".selectable(selected = isSelected, role = Role.RadioButton",
            "smart_immersive_2_0_panel", "SMART IMMERSIVE 2.0",
        )) assertTrue("v0.20 panel contract broken: $needle", panel.contains(needle))
        val screen = source("src/main/java/com/sonicsphere/ui/SmartScreen.kt")
        assertTrue("panel before legacy sections", screen.indexOf("SmartImmersiveV020Panel(") in 0 until screen.indexOf("SMART — analyse locale du signal"))
    }
}
