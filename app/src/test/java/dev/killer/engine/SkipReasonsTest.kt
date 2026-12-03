package dev.killer.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Slice 16 — plain reasons, failure filter, loose title match, cost line. */
class SkipReasonsTest {

    @Test
    fun plainReasons() {
        assertEquals("Restarted itself", plainReason("Restarted itself"))
        assertEquals(
            "Couldn't confirm it stopped",
            plainReason("Could not verify force stop"),
        )
        assertEquals(
            "Couldn't find the stop button",
            plainReason("Force Stop button not found (timed out)"),
        )
        assertEquals(
            "Couldn't tap the stop button",
            plainReason("Force Stop could not be clicked"),
        )
        assertEquals("Couldn't open Settings", plainReason("Settings app not found"))
        assertEquals(
            "Couldn't open Settings",
            plainReason("Failed to open settings: boom"),
        )
        assertEquals(
            "Accessibility isn't running",
            plainReason("Accessibility service not running"),
        )
        // The X-vs-Y detail is already plain words — it passes through.
        assertEquals(
            "Settings showed 'Photos & videos' instead of 'Gallery'",
            plainReason("Settings showed 'Photos & videos' instead of 'Gallery'"),
        )
        // Unknown reasons pass through untouched, never blanked.
        assertEquals("Something odd", plainReason("Something odd"))
    }

    @Test
    fun failureFilter() {
        assertFalse(isFailureReason("Protected"))
        assertFalse(isFailureReason("Already stopped"))
        assertFalse(isFailureReason("Already stopped (Force Stop disabled)"))
        assertTrue(isFailureReason("Restarted itself"))
        assertTrue(isFailureReason("Could not verify force stop"))
        assertTrue(isFailureReason("Force Stop button not found (timed out)"))
    }

    @Test
    fun normalizeTitle() {
        assertEquals("photos videos", normalizeTitle("Photos & videos!"))
        assertEquals("samsung clock", normalizeTitle("  Samsung   Clock "))
    }

    @Test
    fun looseMatch() {
        // Same word, different title — the §5.2 case.
        assertTrue(titlesMatchLoose("Photos", "Photos & videos"))
        assertTrue(titlesMatchLoose("Photos & videos", "Photos"))
        assertTrue(titlesMatchLoose("Chrome", "Chrome"))
        assertTrue(titlesMatchLoose("Clock", "Samsung Clock"))
        // No shared word — must NOT match.
        assertFalse(titlesMatchLoose("Gallery", "Photos & videos"))
        assertFalse(titlesMatchLoose("Maps", "Settings"))
        // Short words never match on their own.
        assertFalse(titlesMatchLoose("TV", "TV app"))
        assertFalse(titlesMatchLoose("", "Photos"))
    }

    @Test
    fun costLineShowsOnce() {
        assertTrue(shouldShowCostLine(costLineSeen = false))
        assertFalse(shouldShowCostLine(costLineSeen = true))
    }
}
