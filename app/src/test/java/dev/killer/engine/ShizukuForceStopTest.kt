package dev.killer.engine

import android.content.ContextWrapper
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slice 12: the Shizuku fast path, decided by the engine with a fake
 * stopper. The real stopper talks to the Shizuku binder and cannot run on
 * the JVM; the fake proves the ordering instead — fast path first, verify,
 * fall back — and that the Settings path is never opened when Shizuku
 * handles an app.
 *
 * The Settings path is detected by counting `startActivityAction` calls:
 * the engine always fires exactly one return intent at the end of a run,
 * so one call means "Settings never opened" and two or more means it did.
 */
class ShizukuForceStopTest {

    /** Hollow Context: the loop never calls a Context method in these tests (protection is injected, the stopped check is overridden). */
    private val context = ContextWrapper(null)

    @After
    fun tearDown() {
        AppKillerEngine.isPackageStoppedOverride = null
    }

    private class FakeStopper(
        val willBind: Boolean = true,
        val forceStopResult: Boolean = true,
    ) : ShizukuForceStopper {
        var bindCalls = 0
        val forceStopCalls = mutableListOf<String>()
        var unbindCalls = 0
        override val isAvailable: Boolean get() = willBind
        override suspend fun bind(): Boolean {
            bindCalls++
            return willBind
        }
        override fun forceStop(packageName: String): Boolean {
            forceStopCalls.add(packageName)
            return forceStopResult
        }
        override fun unbind() {
            unbindCalls++
        }
    }

    private suspend fun runKill(
        packages: List<String>,
        shizuku: ShizukuForceStopper?,
        isProtected: (String) -> Boolean = { false },
        stopped: (call: Int) -> Boolean = { false },
    ): Pair<KillReport, Int> {
        var calls = 0
        AppKillerEngine.isPackageStoppedOverride = { stopped(++calls) }
        var startActivityCalls = 0
        val report = AppKillerEngine.executeKillList(
            context = context,
            packagesToKill = packages,
            appLabels = packages.associateWith { it },
            shizuku = shizuku,
            isProtected = isProtected,
            serviceProvider = { null },
            startActivityAction = { startActivityCalls++ },
        )
        return report to startActivityCalls
    }

    @Test
    fun shizukuKillVerifiesAndNeverOpensSettings() = runTest {
        val stopper = FakeStopper()
        // Call 1 (pre-check): not stopped yet. Call 2 (verify): stopped.
        val (report, startActivityCalls) = runKill(
            packages = listOf("com.example.app1"),
            shizuku = stopper,
            stopped = { call -> call >= 2 },
        )
        assertEquals(listOf("com.example.app1"), report.killed)
        assertTrue(report.skipped.isEmpty())
        assertEquals(listOf("com.example.app1"), stopper.forceStopCalls)
        // Exactly one startActivity call: the return intent. Settings never opened.
        assertEquals(1, startActivityCalls)
        assertEquals(1, stopper.unbindCalls)
    }

    @Test
    fun shizukuCallOkButNotVerifiedSkipsWithoutSettings() = runTest {
        val stopper = FakeStopper()
        val (report, startActivityCalls) = runKill(
            packages = listOf("com.example.app1"),
            shizuku = stopper,
            stopped = { false },
        )
        assertTrue(report.killed.isEmpty())
        // Slice 14 (R16): the Shizuku call ran, yet the app is not stopped —
        // it came back on its own. Say so, instead of "Could not verify".
        assertEquals(listOf("com.example.app1" to "Restarted itself"), report.skipped)
        // The Settings path would fail the same verify — its timeouts are not burned.
        assertEquals(1, startActivityCalls)
    }

    @Test
    fun shizukuCallFailsFallsBackAndSkipsWithoutService() = runTest {
        val stopper = FakeStopper(forceStopResult = false)
        val (report, startActivityCalls) = runKill(
            packages = listOf("com.example.app1"),
            shizuku = stopper,
            stopped = { false },
        )
        assertTrue(report.killed.isEmpty())
        assertEquals(listOf("com.example.app1" to "Accessibility service not running"), report.skipped)
        assertEquals(1, startActivityCalls)
    }

    @Test
    fun noShizukuNoServiceSkipsEveryApp() = runTest {
        val (report, startActivityCalls) = runKill(
            packages = listOf("com.example.app1", "com.example.app2"),
            shizuku = null,
            stopped = { false },
        )
        assertTrue(report.killed.isEmpty())
        assertEquals(
            listOf(
                "com.example.app1" to "Accessibility service not running",
                "com.example.app2" to "Accessibility service not running",
            ),
            report.skipped,
        )
        // Early return: no return intent either.
        assertEquals(0, startActivityCalls)
    }

    @Test
    fun shizukuBindFailsFallsBackCleanly() = runTest {
        val stopper = FakeStopper(willBind = false)
        val (report, startActivityCalls) = runKill(
            packages = listOf("com.example.app1"),
            shizuku = stopper,
            stopped = { false },
        )
        assertEquals(1, stopper.bindCalls)
        assertEquals(0, stopper.unbindCalls)
        assertEquals(0, stopper.forceStopCalls.size)
        assertEquals(listOf("com.example.app1" to "Accessibility service not running"), report.skipped)
        assertEquals(0, startActivityCalls)
    }

    @Test
    fun protectedPackageNeverReachesShizuku() = runTest {
        val stopper = FakeStopper()
        val (report, startActivityCalls) = runKill(
            packages = listOf("com.example.app1"),
            shizuku = stopper,
            isProtected = { true },
            stopped = { false },
        )
        assertEquals(listOf("com.example.app1" to "Protected"), report.skipped)
        // The shell command is never given a protected package — and with
        // nothing eligible, Shizuku is not even bound, and the run returns
        // early (no return intent either).
        assertEquals(0, stopper.forceStopCalls.size)
        assertEquals(0, stopper.bindCalls)
        assertEquals(0, startActivityCalls)
    }

    @Test
    fun shizukuStatusIsNotRunningOnJvm() {
        // No binder exists on the JVM: the status helper must answer
        // NotRunning, never crash.
        assertEquals(ShizukuStatus.NotRunning, shizukuStatus())
    }
}
