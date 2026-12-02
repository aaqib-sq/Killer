package dev.killer.engine

import android.util.Log
import java.util.concurrent.TimeUnit

/**
 * Slice 12 — the privileged half of the Shizuku fast path.
 *
 * Shizuku starts this class in its own user-service process, running as the
 * shell user (UID 2000) — NOT in Killer's process. Two consequences:
 *  - The constructor receives a plain `android.app.Application`; Killer's
 *    own Application subclass is never created and `onCreate()` never runs.
 *    Nothing in here may touch KillerApp, a ViewModel, a singleton, a
 *    ContentResolver, or any Context-based API.
 *  - Hidden Android APIs have no restrictions in this process, but this
 *    service does not need any: it runs the same `am force-stop` command the
 *    shell itself runs, and reports only the exit code.
 *
 * The engine still verifies FLAG_STOPPED after the call (rule R3): an exit
 * code of 0 alone is never treated as proof that the app stopped.
 */
class ShizukuKillerService : IShizukuKillerService.Stub() {

    companion object {
        const val CONTRACT_VERSION = 1
        const val FORCE_STOP_TIMEOUT_SECONDS = 5L
    }

    override fun forceStopPackage(packageName: String): Boolean {
        val pkg = packageName.trim()
        if (pkg.isEmpty()) return false
        return try {
            val process = ProcessBuilder("/system/bin/am", "force-stop", pkg)
                .redirectErrorStream(true)
                .start()
            // `am force-stop` prints almost nothing; wait first (bounded),
            // then drain. A hung command is killed and reported as failure.
            val finished = process.waitFor(FORCE_STOP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                Log.d("Killer", "ShizukuKillerService: force-stop timed out for $pkg")
                return false
            }
            process.inputStream.bufferedReader().use { it.readText() }
            process.exitValue() == 0
        } catch (e: Exception) {
            Log.d("Killer", "ShizukuKillerService: force-stop failed for $pkg: $e")
            false
        }
    }

    override fun getContractVersion(): Int = CONTRACT_VERSION
}
