package com.sonicsphere.ui

import com.sonicsphere.core.modes.ModeId
import com.sonicsphere.core.modes.Modes
import com.sonicsphere.service.EngineHub
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4: the HTML controls are mapped to real engine features, never to invented values. */
class PlasmaControlTest {

    @Test
    fun fiveModeButtonsMapToFiveDistinctRealModes() {
        val labels = linkedMapOf(
            "3D Spatial" to ModeId.SPATIAL_3D,
            "4D Motion" to ModeId.MOTION_4D,
            "8D Orbit" to ModeId.ORBIT_8D,
            "16D Multilayer" to ModeId.MULTILAYER_16D,
            "360 Field" to ModeId.IMMERSIVE_360,
        )
        for ((label, id) in labels) assertEquals(id, PlasmaControl.modeForCode(label))
        assertEquals(5, labels.values.toSet().size)
        for (id in labels.values) assertTrue("mode $id must have real DSP layers", Modes.spec(id).layers.isNotEmpty())
        // Short data-code / data-mode values used by the cards and widget buttons.
        assertEquals(ModeId.SPATIAL_3D, PlasmaControl.modeForCode("3D"))
        assertEquals(ModeId.MOTION_4D, PlasmaControl.modeForCode("4D"))
        assertEquals(ModeId.ORBIT_8D, PlasmaControl.modeForCode("8D"))
        assertEquals(ModeId.MULTILAYER_16D, PlasmaControl.modeForCode("16D"))
        assertEquals(ModeId.IMMERSIVE_360, PlasmaControl.modeForCode("360"))
        assertNull(PlasmaControl.modeForCode("99D"))
        assertNull(PlasmaControl.modeForCode(""))
    }

    @Test
    fun presetCardsMapOnlyToRealBuiltInAudioProfiles() {
        assertEquals("ap_music", PlasmaControl.presetIdFor("Music"))
        assertEquals("ap_cinema", PlasmaControl.presetIdFor("Cinema"))
        assertEquals("ap_gaming", PlasmaControl.presetIdFor("Gaming"))
        assertEquals("ap_night", PlasmaControl.presetIdFor("Night"))
        assertEquals("ap_music", PlasmaControl.presetIdFor("ap_music"))
        // Fictional example cards must never resolve to a profile.
        assertNull(PlasmaControl.presetIdFor("My Bass Boost"))
        assertNull(PlasmaControl.presetIdFor("Vocal Focus"))
        assertNull(PlasmaControl.presetIdFor(""))
    }

    @Test
    fun visualizerButtonsMapToRealVisualizerKeys() {
        assertEquals("sonic_core", PlasmaControl.visualKey("plasma"))
        assertEquals("particles", PlasmaControl.visualKey("particles"))
        assertEquals("spectrum", PlasmaControl.visualKey("bars"))
        assertEquals("orbital", PlasmaControl.visualKey("rings"))
        assertNull(PlasmaControl.visualKey("unknown"))
    }

    @Test
    fun everyNavigationLinkOfTheSevenPagesResolvesOrIsBlocked() {
        // Real hrefs found in the supplied HTML files.
        assertEquals("home", PlasmaControl.pageForUrl("../anim-plasma-orb/SonicPlasmaWave.html"))
        assertEquals("modes", PlasmaControl.pageForUrl("../plasma-modes/PlasmaModes.html"))
        assertEquals("modes", PlasmaControl.pageForUrl("PlasmaModes.html"))
        assertEquals("studio", PlasmaControl.pageForUrl("../plasma-studio/PlasmaStudio.html"))
        assertEquals("studio", PlasmaControl.pageForUrl("PlasmaStudio.html"))
        assertEquals("presets", PlasmaControl.pageForUrl("../plasma-presets/PlasmaPresets.html"))
        assertEquals("presets", PlasmaControl.pageForUrl("PlasmaPresets.html"))
        assertEquals("visualizer", PlasmaControl.pageForUrl("../plasma-visualizer/PlasmaVisualizer.html"))
        assertEquals("visualizer", PlasmaControl.pageForUrl("PlasmaVisualizer.html"))
        assertEquals("settings", PlasmaControl.pageForUrl("../plasma-settings/PlasmaSettings.html"))
        assertEquals("settings", PlasmaControl.pageForUrl("PlasmaSettings.html"))
        // SonicSphereHome.html was not supplied: the home Orb page stands in for it.
        assertEquals("home", PlasmaControl.pageForUrl("../sonic-sphere-home/SonicSphereHome.html"))
        assertEquals("home", PlasmaControl.pageForUrl("file:///android_asset/plasma/home.html"))
        assertEquals("widget", PlasmaControl.pageForUrl("file:///android_asset/plasma/widget.html"))
        // Unknown pages and any external link are refused (never navigated).
        assertNull(PlasmaControl.pageForUrl("../inconnu/Missing.html"))
        assertNull(PlasmaControl.pageForUrl("https://example.com/index.html"))
        assertNull(PlasmaControl.pageForUrl("http://example.com"))
        assertNull(PlasmaControl.pageForUrl("javascript:alert(1)"))
        assertNull(PlasmaControl.pageForUrl(""))
    }

    @Test
    fun studioEqColumnsMapToRealTenBandIndices() {
        assertEquals(listOf(1, 3, 5, 7, 9), EngineHub.STUDIO_EQ_MAP.toList())
        for (col in 0..4) assertEquals(EngineHub.STUDIO_EQ_MAP[col], PlasmaControl.studioBandForColumn(col))
        assertNull(PlasmaControl.studioBandForColumn(5))
        assertNull(PlasmaControl.studioBandForColumn(-1))
    }

    @Test
    fun quickToneStepsWrapInsideSafeRanges() {
        assertEquals(2f, PlasmaControl.nextBassDb(0f), 0f)
        assertEquals(12f, PlasmaControl.nextBassDb(10f), 0f)
        assertEquals(0f, PlasmaControl.nextBassDb(12f), 0f)
        assertEquals(0.9f, PlasmaControl.nextUnit(0.78f), 1e-6f)
        assertEquals(0.9f, PlasmaControl.nextUnit(0.8f), 1e-6f)
        assertEquals(0f, PlasmaControl.nextUnit(1.0f), 1e-6f)
        // Negative input is clamped to 0 and then advances to the next step.
        assertEquals(0.1f, PlasmaControl.nextUnit(-0.5f), 1e-6f)
    }
}
