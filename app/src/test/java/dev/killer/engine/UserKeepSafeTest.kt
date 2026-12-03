package dev.killer.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slice 14 (R12) — the user's own Keep Safe list. The persistence itself
 * needs Android, so these tests pin the pure parts: which packages get
 * pre-protected from an installed set, and the toggle rule.
 */
class UserKeepSafeTest {

    @Test
    fun seedPicksOnlyInstalledCandidates() {
        val installed = setOf(
            "com.sec.android.app.clockalarm",
            "com.samsung.android.dialer",
            "com.instagram.android",
        )
        assertEquals(
            setOf("com.sec.android.app.clockalarm", "com.samsung.android.dialer"),
            UserKeepSafe.seedPackages(installed),
        )
    }

    @Test
    fun seedFallsBackToGoogleOrAospClock() {
        assertEquals(
            setOf("com.google.android.deskclock"),
            UserKeepSafe.seedPackages(setOf("com.google.android.deskclock")),
        )
        assertEquals(
            setOf("com.android.deskclock"),
            UserKeepSafe.seedPackages(setOf("com.android.deskclock")),
        )
    }

    @Test
    fun seedWithNothingInstalledSeedsNothing() {
        assertTrue(UserKeepSafe.seedPackages(setOf("com.instagram.android")).isEmpty())
        assertTrue(UserKeepSafe.seedPackages(emptySet()).isEmpty())
    }

    @Test
    fun toggleAddsThenRemoves() {
        val added = UserKeepSafe.toggle(emptySet(), "com.instagram.android")
        assertEquals(setOf("com.instagram.android"), added)
        assertTrue(UserKeepSafe.toggle(added, "com.instagram.android").isEmpty())
    }

    @Test
    fun toggleKeepsOtherPackages() {
        val before = setOf("com.sec.android.app.clockalarm", "com.instagram.android")
        assertEquals(
            setOf("com.sec.android.app.clockalarm"),
            UserKeepSafe.toggle(before, "com.instagram.android"),
        )
    }

    @Test
    fun preProtectCandidatesAreExactlyClockAndPhone() {
        // The brief names the alarm clock (Samsung first, Google/AOSP as
        // fallbacks) and the phone app — nothing else is pre-protected.
        assertEquals(
            listOf(
                "com.sec.android.app.clockalarm",
                "com.google.android.deskclock",
                "com.android.deskclock",
                "com.samsung.android.dialer",
            ),
            UserKeepSafe.PRE_PROTECT_CANDIDATES,
        )
    }

    @Test
    fun corePackageIsNeverASeedCandidate() {
        // Seeding must never protect something the core blocklist owns.
        UserKeepSafe.PRE_PROTECT_CANDIDATES.forEach { pkg ->
            assertFalse("Seed candidate $pkg must not be a core package", AppCategories.isCore(pkg))
        }
    }
}
