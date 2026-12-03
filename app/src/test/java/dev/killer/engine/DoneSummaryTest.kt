package dev.killer.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Slice 14 (R13) — the Done screen counts only verified states.
 * "Already stopped" is already closed, never a failure (F2: one skip is
 * counted in exactly one place).
 */
class DoneSummaryTest {

    private fun report(
        killed: List<String> = emptyList(),
        skipped: List<Pair<String, String>> = emptyList(),
        total: Int = 0,
    ) = KillReport(totalTargeted = total, killed = killed, skipped = skipped)

    @Test
    fun allClosedWhenEverythingKilled() {
        val summary = summarizeKillReport(report(killed = listOf("a", "b"), total = 2))
        assertEquals(2, summary.closed)
        assertEquals(0, summary.skipped)
        assertEquals(DoneState.All, summary.state)
        assertEquals("Done.", summary.title())
    }

    @Test
    fun alreadyStoppedCountsAsClosedNotSkipped() {
        val summary = summarizeKillReport(
            report(
                killed = listOf("a"),
                skipped = listOf("b" to "Already stopped", "c" to "Already stopped (Force Stop disabled)"),
                total = 3,
            ),
        )
        assertEquals(3, summary.closed)
        assertEquals(2, summary.alreadyStopped)
        assertEquals(0, summary.skipped)
        assertEquals(DoneState.All, summary.state)
        assertEquals("Done.", summary.title())
    }

    @Test
    fun partialCountsClosedOfTotal() {
        val summary = summarizeKillReport(
            report(
                killed = listOf("a", "b"),
                skipped = listOf("c" to "Restarted itself", "d" to "Protected"),
                total = 4,
            ),
        )
        // Protected is kept safe, not a failure — only the restart is skipped.
        assertEquals(2, summary.closed)
        assertEquals(1, summary.skipped)
        assertEquals(DoneState.Partial, summary.state)
        assertEquals("Closed 2 of 4", summary.title())
    }

    @Test
    fun noneClosedWhenNothingKilledAndNothingAlreadyStopped() {
        val summary = summarizeKillReport(
            report(skipped = listOf("a" to "Restarted itself"), total = 1),
        )
        assertEquals(0, summary.closed)
        assertEquals(1, summary.skipped)
        assertEquals(DoneState.None, summary.state)
        assertEquals("Couldn't close them", summary.title())
    }

    @Test
    fun protectedSkipsAreNeverFailures() {
        val summary = summarizeKillReport(
            report(skipped = listOf("a" to "Protected"), total = 1),
        )
        assertEquals(0, summary.closed)
        assertEquals(0, summary.skipped)
        assertEquals(DoneState.None, summary.state)
    }

    @Test
    fun pluralizeNeverSaysOneApps() {
        assertEquals("1 app", pluralize(1, "app"))
        assertEquals("2 apps", pluralize(2, "app"))
        assertEquals("0 apps", pluralize(0, "app"))
        assertEquals("12 apps", pluralize(12, "app"))
    }

    @Test
    fun doneStateOfMatchesSummary() {
        assertEquals(DoneState.All, doneStateOf(3, 3))
        assertEquals(DoneState.All, doneStateOf(0, 0))
        assertEquals(DoneState.Partial, doneStateOf(1, 3))
        assertEquals(DoneState.None, doneStateOf(0, 3))
    }

    @Test
    fun doneTitleOfIsTheOneTitleWording() {
        // Slice 20: the Done screen and the summary share this one function,
        // so the wording can never drift apart again.
        assertEquals("Done.", doneTitleOf(2, 2))
        assertEquals("Closed 2 of 4", doneTitleOf(2, 4))
        assertEquals("Couldn't close them", doneTitleOf(0, 3))
        assertEquals(doneTitleOf(2, 4), DoneSummary(closed = 2, alreadyStopped = 0, skipped = 1, total = 4).title())
    }
}
