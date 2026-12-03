package dev.killer.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Slice 14 (R12) — the user's own Keep Safe list.
 *
 * The user taps the lock on a row to protect that app; the choice is
 * persisted in SharedPreferences, so it survives a reboot. A protected app
 * is NEVER closed — the ViewModel filters it out of every bulk queue, the
 * single-X path refuses it, and the engine re-checks it right before every
 * close (both paths), exactly like the core blocklist.
 *
 * F1: there is no async load to race. Every protection check reads the
 * persisted set synchronously from SharedPreferences, and [ensureSeeded]
 * runs in the ViewModel's init before the first list is built — so Close
 * All can never run before this list exists.
 */
object UserKeepSafe {

    private const val PREFS_NAME = "killer_keep_safe"
    private const val KEY_PROTECTED = "user_protected"
    private const val KEY_SEEDED = "seeded"

    /**
     * Alarm clock + phone packages pre-protected on first run (R12). The
     * Samsung clock is the one on the user's phone; the other two are
     * fallbacks for other devices. Only packages that are actually
     * installed get seeded — see [seedPackages].
     */
    val PRE_PROTECT_CANDIDATES: List<String> = listOf(
        "com.sec.android.app.clockalarm", // Samsung Clock (alarm)
        "com.google.android.deskclock", // Google Clock
        "com.android.deskclock", // AOSP Clock
        "com.samsung.android.dialer", // Samsung Phone
    )

    /** Pure: which pre-protect candidates are actually installed. */
    fun seedPackages(installedPackages: Set<String>): Set<String> =
        PRE_PROTECT_CANDIDATES.filter { it in installedPackages }.toSet()

    /** Pure: toggle one package in a set. Returns the new set. */
    fun toggle(set: Set<String>, packageName: String): Set<String> =
        if (packageName in set) set - packageName else set + packageName

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun userProtectedPackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_PROTECTED, emptySet()) ?: emptySet()

    fun isUserProtected(context: Context, packageName: String): Boolean =
        packageName in userProtectedPackages(context)

    /** Returns true when the package is protected after this call. */
    fun toggleUserProtected(context: Context, packageName: String): Boolean {
        val updated = toggle(userProtectedPackages(context), packageName)
        prefs(context).edit().putStringSet(KEY_PROTECTED, updated).apply()
        return packageName in updated
    }

    /**
     * First-run seeding (R12): protect the alarm clock and the phone app
     * before the first list is built. Runs once — the seeded flag is set
     * even when nothing matched, so a later install is the user's own
     * choice, not a silent re-seed.
     */
    fun ensureSeeded(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(KEY_SEEDED, false)) return
        val installed = try {
            val pm = context.packageManager
            val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }
            packages.mapNotNull { it.packageName }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
        p.edit()
            .putStringSet(KEY_PROTECTED, seedPackages(installed))
            .putBoolean(KEY_SEEDED, true)
            .apply()
    }
}
