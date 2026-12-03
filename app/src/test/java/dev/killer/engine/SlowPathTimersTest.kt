package dev.killer.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slice 18 (R20) — slow-path (Settings/Accessibility) timer budget.
 * Sirf timer hain, behaviour nahi: label guard, second attempt aur
 * FLAG_STOPPED verify in values se bandhe nahi hain — ye test sirf
 * timer constants ko pin karta hai, taaki koi aage inhe chupchaap
 * aur chhota (ya bada) na kar de bina soche.
 */
class SlowPathTimersTest {

    @Test
    fun pollIntervalIs50ms() {
        assertEquals(50L, AppKillerEngine.SLOW_PATH_POLL_INTERVAL_MS)
    }

    @Test
    fun firstAttemptTimeoutIs2000ms() {
        assertEquals(2000L, AppKillerEngine.SLOW_PATH_FIRST_ATTEMPT_TIMEOUT_MS)
    }

    @Test
    fun dialogWaitTimeoutIs1000ms() {
        assertEquals(1000L, AppKillerEngine.SLOW_PATH_DIALOG_WAIT_TIMEOUT_MS)
    }

    @Test
    fun postConfirmDelayIs150ms() {
        assertEquals(150L, AppKillerEngine.SLOW_PATH_POST_CONFIRM_DELAY_MS)
    }

    @Test
    fun verifyBudgetIs500ms() {
        assertEquals(5, AppKillerEngine.SLOW_PATH_VERIFY_CHECKS)
        assertEquals(100L, AppKillerEngine.SLOW_PATH_VERIFY_INTERVAL_MS)
        val budgetMs = AppKillerEngine.SLOW_PATH_VERIFY_CHECKS * AppKillerEngine.SLOW_PATH_VERIFY_INTERVAL_MS
        assertEquals(500L, budgetMs)
    }

    @Test
    fun interAppDelayIs100ms() {
        assertEquals(100L, AppKillerEngine.SLOW_PATH_INTER_APP_DELAY_MS)
    }

    @Test
    fun trimsAreStrictlyFasterThanBefore() {
        // Pehle wale values (Slice 18 se pehle) — inmein se koi bhi
        // wapas bada ho to test fail hoga, taaki trim ulat na jaye.
        assertTrue(AppKillerEngine.SLOW_PATH_POLL_INTERVAL_MS < 100L)
        assertTrue(AppKillerEngine.SLOW_PATH_FIRST_ATTEMPT_TIMEOUT_MS < 3500L)
        assertTrue(AppKillerEngine.SLOW_PATH_DIALOG_WAIT_TIMEOUT_MS < 1500L)
        assertTrue(AppKillerEngine.SLOW_PATH_POST_CONFIRM_DELAY_MS < 250L)
        assertTrue(AppKillerEngine.SLOW_PATH_INTER_APP_DELAY_MS < 150L)
    }
}
