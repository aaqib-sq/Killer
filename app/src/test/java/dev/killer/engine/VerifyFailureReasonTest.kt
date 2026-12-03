package dev.killer.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Slice 14 (R16, F5) — "Restarted itself" is earned, not assumed. Only a
 * stop that was actually attempted (a shell force-stop that returned
 * success, or a Settings confirmation that was actually clicked) may be
 * reported as a restart. Anything else stays "Could not verify force stop".
 */
class VerifyFailureReasonTest {

    @Test
    fun attemptedStopThatDidNotStickIsARestart() {
        assertEquals("Restarted itself", AppKillerEngine.verifyFailureReason(stopAttempted = true))
    }

    @Test
    fun unattemptedStopStaysCouldNotVerify() {
        assertEquals(
            "Could not verify force stop",
            AppKillerEngine.verifyFailureReason(stopAttempted = false),
        )
    }
}
