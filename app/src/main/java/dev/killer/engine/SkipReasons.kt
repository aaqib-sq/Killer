package dev.killer.engine

/**
 * Slice 16 — plain words for the "Not closed" details, and the loose
 * title match for the slow path (§5.2). All pure, so they can be
 * unit-tested without Android.
 */

/**
 * Raw engine reasons are written for logs ("Force Stop button not found
 * (timed out)"). The details dialog shows the plain form instead —
 * never a raw engine string in front of the user.
 */
fun plainReason(reason: String): String = when {
    reason == "Restarted itself" -> "Restarted itself"
    reason == "Could not verify force stop" -> "Couldn't confirm it stopped"
    reason == "Force Stop button not found (timed out)" -> "Couldn't find the stop button"
    reason == "Force Stop could not be clicked" -> "Couldn't tap the stop button"
    reason.startsWith("Settings showed ") -> reason
    reason.startsWith("Failed to open settings") -> "Couldn't open Settings"
    reason == "Settings app not found" -> "Couldn't open Settings"
    reason == "Accessibility service not running" -> "Accessibility isn't running"
    reason == "Cancelled by user" -> "Cancelled"
    else -> reason
}

/**
 * Only real failures belong in the "Not closed" details. "Protected" and
 * "Already stopped" are not failures — "Already stopped" already counts
 * as closed (R13) — so they are filtered out before the details are built.
 */
fun isFailureReason(reason: String): Boolean =
    reason != "Protected" &&
        reason != "Already stopped" &&
        reason != "Already stopped (Force Stop disabled)"

/** Lowercase, letters and digits only, single spaces — for title comparison. */
fun normalizeTitle(text: String): String =
    text.lowercase()
        .replace(Regex("[^a-z0-9 ]"), " ")
        .split(" ")
        .filter { it.isNotEmpty() }
        .joinToString(" ")

/**
 * Slice 16 (§5.2) — the slow path's label guard, loosened WITHOUT being
 * dropped. The exact match still runs first; this is only the fallback:
 * the expected label and the shown title share a whole word of 4+ letters
 * ("Photos" in "Photos & videos"). A shared short word never matches, and
 * the caller also rejects a title that exactly matches some OTHER queued
 * app — so a stale page for another app can never pass.
 */
fun titlesMatchLoose(expected: String, shown: String): Boolean {
    val e = normalizeTitle(expected)
    val s = normalizeTitle(shown)
    if (e.isEmpty() || s.isEmpty()) return false
    if (e == s) return true
    val eWords = e.split(" ").filter { it.length >= 4 }.toSet()
    val sWords = s.split(" ").filter { it.length >= 4 }.toSet()
    return eWords.any { it in s.split(" ").toSet() } || sWords.any { it in e.split(" ").toSet() }
}

/** Slice 16 (L) — the closing-cost line shows once, until the first run starts. */
fun shouldShowCostLine(costLineSeen: Boolean): Boolean = !costLineSeen
