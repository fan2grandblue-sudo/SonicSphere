package com.sonicsphere.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.7.2 navigation: Settings from every screen, real back stack, no duplicates, restoration. */
class NavigationHistoryTest {

    private val pages = listOf("home", "modes", "studio", "presets", "visualizer", "widget", "settings")

    @Test
    fun settingsOpensFromEveryPlasmaScreenAndBackReturnsToIt() {
        for (page in pages - "settings") {
            val h = NavigationHistory.of("home")
            h.push(page)
            assertTrue("navigation to $page", h.push("settings"))
            assertEquals("settings", h.current)
            assertEquals("back from Settings must restore $page", page, h.back())
            assertEquals(page, h.current)
        }
    }

    @Test
    fun settingsFromHomeReturnsHome() {
        val h = NavigationHistory.of("home")
        assertTrue(h.push("settings"))
        assertEquals("settings", h.current)
        assertEquals("home", h.back())
        assertEquals("home", h.current)
    }

    @Test
    fun backAtRootReturnsNullAndAndroidBackExits() {
        val h = NavigationHistory.of("home")
        assertFalse(h.canGoBack)
        assertNull(h.back())
        assertEquals("home", h.current)
        assertEquals(1, h.size)
    }

    @Test
    fun navigatingToCurrentPageIsANoOp() {
        val h = NavigationHistory.of("home")
        assertTrue(h.push("modes"))
        assertFalse(h.push("modes"))
        assertEquals(2, h.size)
        assertEquals(listOf("home", "modes"), h.snapshot())
    }

    @Test
    fun noDuplicateScreensInTheStack() {
        val h = NavigationHistory.of("home")
        h.push("modes"); h.push("settings"); h.push("studio"); h.push("settings")
        assertEquals("settings", h.current)
        assertEquals(listOf("home", "modes", "settings"), h.snapshot())
        assertEquals("modes", h.back())
        assertEquals("home", h.back())
        assertNull(h.back())
    }

    @Test
    fun nestedBackRestoresPreviousScreensInOrder() {
        val h = NavigationHistory.of("home")
        for (p in listOf("modes", "studio", "presets", "visualizer", "widget", "settings")) h.push(p)
        assertEquals("settings", h.current)
        val visited = mutableListOf<String>()
        while (h.canGoBack) visited += h.back()!!
        assertEquals(listOf("widget", "visualizer", "presets", "studio", "modes", "home"), visited)
    }

    @Test
    fun snapshotCanBeRestoredAfterProcessDeath() {
        val h = NavigationHistory.of("home")
        h.push("modes"); h.push("settings")
        val restored = NavigationHistory.restore(h.snapshot())
        assertEquals("settings", restored.current)
        assertEquals(listOf("home", "modes", "settings"), restored.snapshot())
        assertEquals("modes", restored.back())

        // Duplicate / blank entries in corrupted saved state are dropped.
        assertEquals(listOf("home", "studio"), NavigationHistory.restore(listOf("", "home", "home", "studio", "  ")).snapshot())
        assertEquals(listOf("home"), NavigationHistory.restore(emptyList()).snapshot())
        assertEquals(listOf("home"), NavigationHistory.restore(null).snapshot())
    }

    @Test
    fun depthIsBoundedAndResetClearsHistory() {
        val h = NavigationHistory.of("home")
        for (i in 0 until 40) h.push("p$i")
        assertTrue(h.size <= NavigationHistory.MAX_DEPTH)
        assertEquals("p39", h.current)
        h.reset("home")
        assertEquals(listOf("home"), h.snapshot())
        assertFalse(h.canGoBack)
    }

    @Test
    fun legacyScreensUseTheSameRules() {
        // Legacy Compose screens are stored by enum name.
        val h = NavigationHistory.restore(listOf("HOME"), "HOME")
        assertTrue(h.push("STUDIO"))
        assertTrue(h.push("SETTINGS"))
        assertFalse(h.push("SETTINGS"))
        assertEquals("STUDIO", h.back())
        assertEquals("HOME", h.back())
    }
}
