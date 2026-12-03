package dev.killer.engine

/**
 * Slice 14 (R13) — the Done screen counts only verified states.
 *
 * "Already stopped" is already closed, not a failure: an app that was
 * already stopped when its turn came needed no closing, so it counts
 * toward "closed". "Protected" skips are not failures either and are not
 * counted here at all — the Done screen shows them separately as kept
 * safe. Everything else in the report's skipped list is a real failure.
 *
 * Pure, so the counts can be unit-tested without Android.
 */
enum class DoneState { All, Partial, None }

/** "1 app" / "2 apps" — the Done screen and the confirm dialog never say "1 apps". */
fun pluralize(count: Int, singular: String): String =
    if (count == 1) "1 $singular" else "$count ${singular}s"

data class DoneSummary(
    val closed: Int,
    val alreadyStopped: Int,
    val skipped: Int,
    val total: Int,
) {
    val state: DoneState get() = doneStateOf(closed, total)

    /** All closed → mint "Done."; partial → amber "Closed X of Y"; none → "Couldn't close them". */
    fun title(): String = doneTitleOf(closed, total)
}

/** The Done title from counts alone — the one wording, shared by the summary and the Done screen. */
fun doneTitleOf(closed: Int, total: Int): String = when (doneStateOf(closed, total)) {
    DoneState.All -> "Done."
    DoneState.Partial -> "Closed $closed of $total"
    DoneState.None -> "Couldn't close them"
}

/** State from counts alone, for the Done screen (which only knows closed/total). */
fun doneStateOf(closed: Int, total: Int): DoneState = when {
    total <= 0 || closed >= total -> DoneState.All
    closed > 0 -> DoneState.Partial
    else -> DoneState.None
}

fun summarizeKillReport(report: KillReport): DoneSummary {
    val alreadyStopped = report.skipped.count {
        it.second == "Already stopped" || it.second == "Already stopped (Force Stop disabled)"
    }
    val skipped = report.skipped.count { isFailureReason(it.second) }
    return DoneSummary(
        closed = report.killed.size + alreadyStopped,
        alreadyStopped = alreadyStopped,
        skipped = skipped,
        total = report.totalTargeted,
    )
}
