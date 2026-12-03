package dev.killer.engine

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import dev.killer.MainActivity
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

sealed class KillResult {
    data class Killed(val packageName: String) : KillResult()
    data class Skipped(val packageName: String, val reason: String) : KillResult()
}

data class KillProgress(
    val current: Int,
    val total: Int,
    val currentPackage: String,
    val currentLabel: String,
)

data class KillReport(
    val totalTargeted: Int,
    val killed: List<String>,
    val skipped: List<Pair<String, String>>, // (packageName, reason)
)

/**
 * Core engine for TRMX App Killer.
 *
 * Privacy & Security Guarantee:
 * STRICTLY ON-DEVICE ONLY. All UsageStats, Accessibility observations, and package metadata
 * are processed solely in local device memory and local private storage. ZERO network calls,
 * zero HTTP requests, zero uploads, zero analytics, zero ad SDKs, and zero telemetry.
 * No data leaves the device.
 */
object AppKillerEngine {

    /**
     * Recent window for UsageStats detection: 7 days.
     * Packages active within this window are detected as running.
     */
    const val USAGE_STATS_WINDOW_MS: Long = 7 * 24 * 60 * 60 * 1000L // 7 days

    /**
     * Slice 18 (R20) — slow-path (Settings/Accessibility) timer budget.
     * Sirf timer hain, behaviour nahi: label guard, second attempt aur
     * FLAG_STOPPED verify jaise ke taise rehte hain. In values ko aur
     * chhota karne se pehle device par check karo — Settings ka page
     * system kholta hai, isliye slow path Shizuku jitna tez kabhi nahi hoga.
     */
    const val SLOW_PATH_POLL_INTERVAL_MS: Long = 50L // tha 100
    const val SLOW_PATH_FIRST_ATTEMPT_TIMEOUT_MS: Long = 2000L // tha 3500
    const val SLOW_PATH_DIALOG_WAIT_TIMEOUT_MS: Long = 1000L // tha 1500
    const val SLOW_PATH_POST_CONFIRM_DELAY_MS: Long = 150L // tha 250
    // Verify budget: 5 checks x 100ms = 500ms (tha 8 x 100ms = 800ms).
    const val SLOW_PATH_VERIFY_CHECKS: Int = 5
    const val SLOW_PATH_VERIFY_INTERVAL_MS: Long = 100L
    const val SLOW_PATH_INTER_APP_DELAY_MS: Long = 100L // tha 150

    private val killedTimestamps = ConcurrentHashMap<String, Long>()

    @Volatile
    var isPackageStoppedOverride: ((String) -> Boolean)? = null

    /**
     * Shared helper to check if an app has ApplicationInfo.FLAG_STOPPED set.
     * Reused across loadInstalledApps and the executeKillList pre-check.
     */
    fun isStopped(flags: Int): Boolean {
        return (flags and ApplicationInfo.FLAG_STOPPED) != 0
    }

    fun isStopped(appInfo: ApplicationInfo?): Boolean {
        if (appInfo == null) return false
        return isStopped(appInfo.flags)
    }

    fun isPackageStopped(context: Context, packageName: String): Boolean {
        isPackageStoppedOverride?.let { return it(packageName) }
        return try {
            val pm = context.packageManager
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            isStopped(appInfo)
        } catch (_: Exception) {
            false
        }
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        if (AppKillerAccessibilityService.isRunning) return true

        val expectedComponentName = ComponentName(context, AppKillerAccessibilityService::class.java)
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        if (am != null) {
            val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            if (enabledServices != null) {
                for (service in enabledServices) {
                    val serviceInfo = service.resolveInfo?.serviceInfo
                    if (serviceInfo != null &&
                        serviceInfo.packageName == expectedComponentName.packageName &&
                        serviceInfo.name == expectedComponentName.className
                    ) {
                        return true
                    }
                }
            }
        }

        try {
            val enabledServicesSetting = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false

            val expectedShort = expectedComponentName.flattenToString()
            val expectedLong = "${expectedComponentName.packageName}/${expectedComponentName.className}"

            val parts = enabledServicesSetting.split(":")
            for (part in parts) {
                if (part.equals(expectedShort, ignoreCase = true) ||
                    part.equals(expectedLong, ignoreCase = true)
                ) {
                    return true
                }
            }
        } catch (_: Exception) {
        }

        return false
    }

    fun openAccessibilitySettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun hasUsageAccessPermission(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    fun openUsageAccessSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    /**
     * Queries recent app activity via UsageStatsManager on-device.
     *
     * Privacy guarantee: All UsageStats data is strictly queried and processed on-device
     * solely to determine recently active packages for the Kill screen. No usage data leaves the device.
     */
    fun getActivePackagesFromUsageStats(context: Context, windowMs: Long = USAGE_STATS_WINDOW_MS): Set<String> {
        if (!hasUsageAccessPermission(context)) return emptySet()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptySet()
        val now = System.currentTimeMillis()
        val startTime = now - windowMs

        return try {
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, startTime, now) ?: return emptySet()
            val active = mutableSetOf<String>()
            for (usage in stats) {
                val pkg = usage.packageName ?: continue
                val trimmed = pkg.trim()
                if (trimmed.isEmpty() || AppCategories.isCore(trimmed)) continue

                val lastUsed = usage.lastTimeUsed
                val lastVisible = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) usage.lastTimeVisible else 0L
                val mostRecent = maxOf(lastUsed, lastVisible)

                if (mostRecent >= startTime) {
                    val killedAt = getPackageLastKilledTimestamp(trimmed)
                    if (mostRecent > killedAt) {
                        active.add(trimmed)
                    }
                }
            }
            active
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun markPackageKilled(context: Context?, packageName: String) {
        val pkg = packageName.trim()
        if (pkg.isEmpty()) return
        killedTimestamps[pkg] = System.currentTimeMillis()
        AppKillerAccessibilityService.removeObservedPackage(context, pkg)
    }

    fun getPackageLastKilledTimestamp(packageName: String): Long {
        return killedTimestamps[packageName.trim()] ?: 0L
    }

    /**
     * Determines active running packages using a union of two on-device signals:
     * 1. Window events observed by AppKillerAccessibilityService (persisted locally across screen-off).
     * 2. Recent usage stats within the 24-hour window (UsageStatsManager).
     *
     * Core packages are strictly excluded.
     */
    fun getActivePackages(context: Context, installedPackages: Set<String>? = null): Set<String> {
        val active = mutableSetOf<String>()

        // Signal 1: Accessibility service observed foreground packages
        active.addAll(AppKillerAccessibilityService.getObservedPackages(context))

        // Signal 2: UsageStats recent activity (24-hour window)
        active.addAll(getActivePackagesFromUsageStats(context, USAGE_STATS_WINDOW_MS))

        // Fallback: ActivityManager running processes (for older Android / emulators)
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val runningProcesses = am?.runningAppProcesses
            if (runningProcesses != null) {
                for (proc in runningProcesses) {
                    val pkgList = proc.pkgList ?: continue
                    for (pkg in pkgList) {
                        val trimmed = pkg?.trim() ?: continue
                        if (trimmed.isNotEmpty()) {
                            active.add(trimmed)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        // Filter: exclude core packages and uninstalled packages
        val iterator = active.iterator()
        while (iterator.hasNext()) {
            val pkg = iterator.next()
            if (AppCategories.isCore(pkg) || (installedPackages != null && !installedPackages.contains(pkg))) {
                iterator.remove()
            }
        }

        return active
    }

    fun getRunningPackages(context: Context, installedPackages: Set<String>? = null): Set<String> {
        return getActivePackages(context, installedPackages)
    }

    fun loadInstalledApps(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        }

        val installedSet = packages.mapNotNull { it.packageName }.toSet()
        // Prune any uninstalled packages from accessibility cache
        AppKillerAccessibilityService.pruneObservedPackages(context, installedSet)

        val activePackages = getActivePackages(context, installedSet)

        val result = ArrayList<AppInfo>(packages.size)
        for (pkgInfo in packages) {
            val pkg = pkgInfo.packageName ?: continue
            val appInfo = pkgInfo.applicationInfo

            val category = AppCategories.categoryFor(pkg)

            val label = try {
                appInfo?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            } ?: pkg

            val isSystem = appInfo != null && (
                (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            )

            val isStopped = isStopped(appInfo)
            val isActive = activePackages.contains(pkg)
            val isRunning = AppCategories.isRunning(
                packageName = pkg,
                isStopped = isStopped,
                isActive = isActive,
            )

            result.add(
                AppInfo(
                    packageName = pkg,
                    label = label,
                    category = category,
                    isSystem = isSystem,
                    isRunning = isRunning,
                    isStopped = isStopped,
                    isActive = isActive,
                ),
            )
        }

        result.sortBy { it.label.lowercase() }
        return result
    }

    fun isNodeOrAncestorClickable(node: AccessibilityNodeInfo): Boolean {
        var p: AccessibilityNodeInfo? = node
        while (p != null) {
            if (p.isClickable) return true
            p = p.parent
        }
        return false
    }

    fun isNodeAndAncestorsEnabled(node: AccessibilityNodeInfo): Boolean {
        var p: AccessibilityNodeInfo? = node
        while (p != null) {
            if (!p.isEnabled) return false
            if (p.isClickable) {
                return p.isEnabled
            }
            p = p.parent
        }
        return node.isEnabled
    }

    fun hasCancelButton(root: AccessibilityNodeInfo): Boolean {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeFirst()
            val text = node.text?.toString()?.trim()
            val viewId = node.viewIdResourceName
            if ((text != null && text.equals("Cancel", ignoreCase = true)) ||
                (viewId != null && (viewId.endsWith(":id/button2") || viewId.contains("button2", ignoreCase = true)))
            ) {
                return true
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) stack.add(child)
            }
        }
        return false
    }

    fun findForceStopNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)

        var fallbackCandidate: AccessibilityNodeInfo? = null

        while (stack.isNotEmpty()) {
            val node = stack.removeFirst()
            val text = node.text?.toString()?.trim()
            val desc = node.contentDescription?.toString()?.trim()
            val viewId = node.viewIdResourceName

            val isForceStopText = (text != null && text.matches(Regex("(?i)^force[\\s_-]*stop[\\s.!]*(now)?$"))) ||
                (desc != null && desc.matches(Regex("(?i)^force[\\s_-]*stop[\\s.!]*(now)?$")))
            val isForceStopId = viewId != null && (
                viewId.contains("force_stop", ignoreCase = true) ||
                viewId.contains("btn_force_stop", ignoreCase = true)
            )

            if (isForceStopText || isForceStopId) {
                val enabled = isNodeAndAncestorsEnabled(node)
                val clickable = isNodeOrAncestorClickable(node)
                if (enabled && clickable) {
                    return node
                }
                if (fallbackCandidate == null) {
                    fallbackCandidate = node
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    stack.add(child)
                }
            }
        }

        return fallbackCandidate
    }

    fun performClick(node: AccessibilityNodeInfo): Boolean {
        var target: AccessibilityNodeInfo? = node
        while (target != null) {
            if (target.isClickable) {
                return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            target = target.parent
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun findConfirmationDialogButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)

        val dialogPresent = hasCancelButton(root)
        var candidate: AccessibilityNodeInfo? = null

        while (stack.isNotEmpty()) {
            val node = stack.removeFirst()
            val text = node.text?.toString()?.trim()
            val viewId = node.viewIdResourceName

            val isPositiveId = viewId != null && (
                viewId.endsWith(":id/button1") ||
                viewId.contains("button1", ignoreCase = true) ||
                viewId.contains("positive", ignoreCase = true)
            )

            val isPositiveText = text != null && (
                text.equals("OK", ignoreCase = true) ||
                (dialogPresent && text.matches(Regex("(?i)^force[\\s_-]*stop$")))
            )

            if (isPositiveId || isPositiveText) {
                if (isNodeAndAncestorsEnabled(node) && isNodeOrAncestorClickable(node)) {
                    return node
                }
                if (candidate == null) {
                    candidate = node
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    stack.add(child)
                }
            }
        }

        return candidate
    }

    /** Avoid acting on a stale Settings page from the previous queue item. */
    fun containsAppLabel(root: AccessibilityNodeInfo, label: String): Boolean {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeFirst()
            if (node.text?.toString()?.trim()?.equals(label, ignoreCase = true) == true ||
                node.contentDescription?.toString()?.trim()?.equals(label, ignoreCase = true) == true) return true
            for (i in 0 until node.childCount) node.getChild(i)?.let { stack.add(it) }
        }
        return false
    }

    /** Result of checking a Settings page against the expected app label. */
    data class PageCheck(val matches: Boolean, val shownTitle: String?)

    /** Chrome strings that are never the app title on an App info page. */
    private val PAGE_TITLE_EXCLUSIONS = setOf(
        "app info", "force stop", "uninstall", "disable", "enable", "permissions",
        "storage", "notifications", "open", "ok", "cancel", "settings", "version",
        "app settings", "mobile data", "battery", "memory", "storage & cache",
        "app details", "about", "force stop now",
    )

    /**
     * Slice 16 (§5.2) — the title Settings is actually showing, for the
     * "Settings showed 'X' instead of 'Y'" detail. First plausible text on
     * the page: short, not chrome, not a button label. Null when nothing
     * readable is on the page.
     */
    fun settingsShownTitle(root: AccessibilityNodeInfo): String? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeFirst()
            val text = node.text?.toString()?.trim().orEmpty()
            if (text.length in 2..60 && normalizeTitle(text) !in PAGE_TITLE_EXCLUSIONS) {
                return text
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { stack.add(it) }
        }
        return null
    }

    /**
     * Slice 16 (§5.2) — the label guard, loosened WITHOUT being dropped.
     * Exact match first, as before. Otherwise the shown title may match
     * loosely (a shared 4+ letter word, e.g. "Photos" in "Photos &
     * videos") — but NEVER when the shown title exactly matches some OTHER
     * queued app: that is a stale page for another app, and proceeding
     * would stop the wrong app. The guard (Settings package + title
     * evidence) always stays.
     */
    fun checkSettingsPage(
        root: AccessibilityNodeInfo,
        label: String,
        otherLabels: Set<String> = emptySet(),
    ): PageCheck {
        if (containsAppLabel(root, label)) return PageCheck(true, label)
        val shown = settingsShownTitle(root) ?: return PageCheck(false, null)
        if (!titlesMatchLoose(label, shown)) return PageCheck(false, shown)
        if (otherLabels.any { normalizeTitle(it) == normalizeTitle(shown) }) {
            return PageCheck(false, shown)
        }
        return PageCheck(true, shown)
    }

    /** Null means the package manager failed; callers must fail closed. */
    fun launcherPackages(context: Context): Set<String>? = try {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        context.packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            .mapNotNull { it.activityInfo?.packageName }.toSet()
    } catch (_: Exception) {
        null
    }

    fun isLauncher(context: Context, packageName: String): Boolean =
        launcherPackages(context)?.contains(packageName) ?: true

    /**
     * Slice 14 (F5): only call a verify failure "Restarted itself" when the
     * stop was actually attempted — a shell force-stop that returned success,
     * or a Settings confirmation that was actually clicked. A stop that was
     * never attempted stays "Could not verify force stop": relabelling it
     * would blame the app for something it did not do.
     */
    fun verifyFailureReason(stopAttempted: Boolean): String =
        if (stopAttempted) "Restarted itself" else "Could not verify force stop"

    suspend fun executeKillList(
        context: Context,
        packagesToKill: List<String>,
        appLabels: Map<String, String>,
        protectedPackages: Set<String> = emptySet(),
        onProgress: (KillProgress) -> Unit = {},
        serviceProvider: () -> AppKillerAccessibilityService? = { AppKillerAccessibilityService.instance },
        startActivityAction: (Intent) -> Unit = { context.startActivity(it) },
        // Slice 12: fast path via Shizuku. Null = unavailable; the engine
        // falls back to the Settings path. Injectable so tests can fake it.
        shizuku: ShizukuForceStopper? = null,
        // Protection check, injectable for the same reason. The default is
        // exactly the checks the loop used before Slice 12.
        isProtected: (String) -> Boolean = { pkg ->
            AppCategories.isCore(pkg) || isLauncher(context, pkg) || pkg in protectedPackages ||
                KeepSafe.reasonToKeep(context, pkg) != null
        },
    ): KillReport {
        val eligible = mutableListOf<String>()
        val skipped = mutableListOf<Pair<String, String>>()
        val killed = mutableListOf<String>()

        // 1. Enforce CORE blocklist in engine
        for (pkg in packagesToKill) {
            if (isProtected(pkg)) {
                skipped.add(pkg to "Protected")
            } else {
                eligible.add(pkg)
            }
        }

        // 2. Slice 12: try the Shizuku fast path first — it needs no
        // accessibility service at all. Any bind failure means the Settings
        // path, never a stall. The session is unbound in the finally below,
        // on every exit path including cancellation.
        val service = serviceProvider()
        var shizukuSession: ShizukuForceStopper? = null
        try {
            // Nothing to close: binding Shizuku would be a pointless IPC.
            if (shizuku != null && eligible.isNotEmpty()) {
                try {
                    if (shizuku.bind()) shizukuSession = shizuku
                } catch (_: Exception) {
                    shizukuSession = null
                }
            }

            // 3. Verify accessibility service instance — only required when
            // the fast path is unavailable.
            if (service == null && shizukuSession == null) {
                for (pkg in eligible) {
                    skipped.add(pkg to "Accessibility service not running")
                }
                return KillReport(
                    totalTargeted = packagesToKill.size,
                    killed = killed,
                    skipped = skipped,
                )
            }

            val total = eligible.size
            for ((index, pkg) in eligible.withIndex()) {
                if (!coroutineContext.isActive) {
                    for (remIndex in index until eligible.size) {
                        skipped.add(eligible[remIndex] to "Cancelled by user")
                    }
                    break
                }

                val label = appLabels[pkg] ?: pkg
                onProgress(KillProgress(current = index + 1, total = total, currentPackage = pkg, currentLabel = label))

                // Recheck live signals immediately before closing, not just at queue creation.
                if (isProtected(pkg)) {
                    skipped.add(pkg to "Protected")
                    continue
                }

                // Pre-check: if already stopped, skip immediately WITHOUT opening Settings
                if (isPackageStopped(context, pkg)) {
                    markPackageKilled(context, pkg)
                    skipped.add(pkg to "Already stopped")
                    Log.d("Killer", "engine: $label already stopped")
                    continue
                }

                // Slice 12: fast path — Shizuku force-stops the app with no
                // Settings UI at all. The protection recheck above already ran,
                // so the shell command can only ever name an eligible package.
                val session = shizukuSession
                if (session != null) {
                    val fastOk = try {
                        session.forceStop(pkg)
                    } catch (_: Exception) {
                        false
                    }
                    if (fastOk) {
                        // R3: the call succeeding is not proof — verify FLAG_STOPPED,
                        // exactly like the Settings path does below.
                        var confirmed = isPackageStopped(context, pkg)
                        repeat(8) {
                            if (!confirmed) {
                                delay(100)
                                confirmed = isPackageStopped(context, pkg)
                            }
                        }
                        if (confirmed) {
                            markPackageKilled(context, pkg)
                            killed.add(pkg)
                            Log.d("Killer", "engine: $label killed (shizuku)")
                            continue
                        }
                        // The call succeeded but the app is not stopped: the
                        // shell force-stop ran, so the app came back on its
                        // own (a system app that auto-restarts). Skip without
                        // burning the Settings path's timeouts.
                        skipped.add(pkg to verifyFailureReason(stopAttempted = true))
                        Log.d("Killer", "engine: $label could not verify force stop (shizuku)")
                        continue
                    }
                    // The call itself failed (binder died, service gone): fall
                    // through to the Settings path (R7).
                }

                // The Settings path needs the accessibility service; the fast
                // path above already ran when it could.
                if (service == null) {
                    skipped.add(pkg to "Accessibility service not running")
                    continue
                }

                val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", pkg, null)
                }
                val settingsPackage = context.packageManager.resolveActivity(
                    details, PackageManager.ResolveInfoFlags.of(0L)
                )?.activityInfo?.packageName
                if (settingsPackage == null) {
                    skipped.add(pkg to "Settings app not found")
                    continue
                }

                // On Android 13+ (API 33+), allow 1 repeat-on-timeout (max 2 attempts) with 2000ms timeout each (Slice 18: tha 3500ms)
                val maxAttempts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 2 else 1
                var attempt = 0
                var forceStopFound = false
                var forceStopClicked = false
                var forceStopDisabled = false
                // Slice 14 (F5): only a confirmation click that actually
                // happened counts as an attempted stop.
                var confirmClicked = false
                // Slice 16 (§5.2): the title Settings actually showed, for
                // the "Settings showed 'X' instead of 'Y'" detail.
                var shownTitle: String? = null
                val otherLabels = appLabels.values.filter { it != label }.toSet()

                while (attempt < maxAttempts && !forceStopFound && !forceStopDisabled) {
                    attempt++
                    if (!coroutineContext.isActive) break

                    try {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", pkg, null)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                        startActivityAction(intent)
                    } catch (e: Exception) {
                        if (attempt >= maxAttempts) {
                            skipped.add(pkg to "Failed to open settings: ${e.message ?: "Unknown error"}")
                        }
                        continue
                    }

                    val startTime = System.currentTimeMillis()
                    while (System.currentTimeMillis() - startTime < SLOW_PATH_FIRST_ATTEMPT_TIMEOUT_MS) {
                        if (!coroutineContext.isActive) break
                        delay(SLOW_PATH_POLL_INTERVAL_MS)

                        val root = service.rootInActiveWindow ?: continue
                        // Require the resolved Settings package AND title
                        // evidence for this app. If an OEM hides the title,
                        // skip rather than stop the wrong app.
                        if (root.packageName?.toString() != settingsPackage) continue
                        val check = checkSettingsPage(root, label, otherLabels)
                        if (!check.matches) {
                            check.shownTitle?.let { shownTitle = it }
                            continue
                        }
                        val forceStopNode = findForceStopNode(root)
                        if (forceStopNode != null) {
                            forceStopFound = true
                            if (!isNodeAndAncestorsEnabled(forceStopNode)) {
                                forceStopDisabled = true
                                break
                            }
                            // Signals can change while Settings is opening.
                            if (KeepSafe.reasonToKeep(context, pkg) != null ||
                                isLauncher(context, pkg) || pkg in protectedPackages) {
                                skipped.add(pkg to "Protected")
                                forceStopFound = true
                                break
                            }
                            val clicked = performClick(forceStopNode)
                            if (clicked) {
                                forceStopClicked = true
                                break
                            }
                        }
                    }
                }

                if (forceStopDisabled) {
                    markPackageKilled(context, pkg)
                    skipped.add(pkg to "Already stopped (Force Stop disabled)")
                    continue
                }

                if (!forceStopFound) {
                    // Slice 16 (§5.2): say what Settings actually showed, so
                    // the real mismatch is visible instead of a bare timeout.
                    val reason = shownTitle?.let { "Settings showed '$it' instead of '$label'" }
                        ?: "Force Stop button not found (timed out)"
                    skipped.add(pkg to reason)
                    Log.d("Killer", "engine: $label Force Stop button not found (timed out)")
                    continue
                }

                if (!forceStopClicked) {
                    if (skipped.none { it.first == pkg }) skipped.add(pkg to "Force Stop could not be clicked")
                    continue
                }

                if (forceStopClicked) {
                    val dialogStart = System.currentTimeMillis()
                    delay(150)
                    while (System.currentTimeMillis() - dialogStart < SLOW_PATH_DIALOG_WAIT_TIMEOUT_MS) {
                        if (!coroutineContext.isActive) break
                        val root = service.rootInActiveWindow ?: run {
                            delay(100)
                            null
                        } ?: continue

                        if (root.packageName?.toString() != settingsPackage) {
                            delay(100)
                            continue
                        }
                        if (KeepSafe.reasonToKeep(context, pkg) != null ||
                            isLauncher(context, pkg) || pkg in protectedPackages) break
                        val confirmBtn = if (hasCancelButton(root)) findConfirmationDialogButton(root) else null
                        if (confirmBtn != null && isNodeAndAncestorsEnabled(confirmBtn)) {
                            if (performClick(confirmBtn)) confirmClicked = true
                            delay(SLOW_PATH_POST_CONFIRM_DELAY_MS)
                            break
                        }
                        delay(100)
                    }
                    // A click alone is not evidence of a successful stop (e.g. an
                    // unrecognized confirmation dialog). Count only FLAG_STOPPED.
                    var confirmed = isPackageStopped(context, pkg)
                    repeat(SLOW_PATH_VERIFY_CHECKS) {
                        if (!confirmed) {
                            delay(SLOW_PATH_VERIFY_INTERVAL_MS)
                            confirmed = isPackageStopped(context, pkg)
                        }
                    }
                    if (confirmed) {
                        markPackageKilled(context, pkg)
                        killed.add(pkg)
                        Log.d("Killer", "engine: $label killed")
                    } else {
                        // Slice 14 (F5): "Restarted itself" only when the
                        // confirmation was actually clicked; a dialog that
                        // never appeared stays "Could not verify".
                        skipped.add(pkg to verifyFailureReason(stopAttempted = confirmClicked))
                        Log.d("Killer", "engine: $label could not verify force stop")
                    }
                    delay(SLOW_PATH_INTER_APP_DELAY_MS)
                }
            }

            try {
                val returnIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivityAction(returnIntent)
            } catch (_: Exception) {
            }

            return KillReport(
                totalTargeted = packagesToKill.size,
                killed = killed,
                skipped = skipped,
            )
        } finally {
            try {
                shizukuSession?.unbind()
            } catch (_: Exception) {
            }
        }
    }
}
