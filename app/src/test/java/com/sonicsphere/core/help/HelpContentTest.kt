package com.sonicsphere.core.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpContentTest {

    @Test
    fun guideCoversEveryRequiredTopic() {
        val ids = HelpContent.topics.map { it.id }.toSet()
        for (required in listOf(
            "modes", "head_tracking", "smart", "mix", "eq", "bass", "clarity",
            "visualizers", "profiles", "widget", "overlay", "sources", "advanced", "audio_limits",
        )) {
            assertTrue("missing help topic $required", required in ids)
        }
        assertEquals(ids.size, HelpContent.topics.size)
    }

    @Test
    fun everySheetHasTheSevenRequiredFieldsNonEmpty() {
        for (t in HelpContent.topics) {
            assertTrue("${t.id}: name", t.name.isNotBlank())
            assertTrue("${t.id}: description", t.description.length > 20)
            assertTrue("${t.id}: howItWorks", t.howItWorks.length > 30)
            assertTrue("${t.id}: purpose", t.purpose.length > 15)
            assertTrue("${t.id}: parameters", t.parameters.isNotEmpty() && t.parameters.all { it.isNotBlank() })
            assertTrue("${t.id}: compatibility", t.compatibility.length > 10)
            assertTrue("${t.id}: limitations", t.limitations.isNotEmpty() && t.limitations.all { it.isNotBlank() })
        }
    }

    @Test
    fun discoverStepsAndLookupWork() {
        assertTrue(HelpContent.discoverSteps.size >= 4)
        assertTrue(HelpContent.discoverSteps.all { it.title.isNotBlank() && it.text.length > 40 })
        assertNotNull(HelpContent.topic("head_tracking"))
        assertNull(HelpContent.topic("does_not_exist"))
    }

    @Test
    fun documentationStaysHonestAboutUnavailableFeatures() {
        val head = HelpContent.topic("head_tracking")!!
        val headText = (head.howItWorks + head.limitations.joinToString(" ")).lowercase()
        assertTrue("must say sensors do not measure the head", headText.contains("ne mesurent pas la tête") || headText.contains("approximation"))
        assertTrue("must say camera is not implemented", headText.contains("caméra") && headText.contains("pas implément"))
        assertTrue("must say native is not implemented", headText.contains("natif") && headText.contains("pas implément"))

        val limits = HelpContent.topic("audio_limits")!!
        assertTrue((limits.description + limits.compatibility + limits.parameters.joinToString(" ") + limits.limitations.joinToString(" ")).lowercase().contains("indisponible"))

        val overlay = HelpContent.topic("overlay")!!
        assertTrue(overlay.limitations.any { it.contains("masquer") || it.contains("refuser") })
    }
}
