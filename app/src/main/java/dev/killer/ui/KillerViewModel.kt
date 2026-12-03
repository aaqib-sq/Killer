package dev.killer.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.killer.MainActivity
import dev.killer.engine.AppCategories
import dev.killer.engine.AppInfo
import dev.killer.engine.AppKillerAccessibilityService
import dev.killer.engine.AppKillerEngine
import dev.killer.engine.KeepReason
import dev.killer.engine.KeepSafe
import dev.killer.engine.SHIZUKU_PACKAGE
import dev.killer.engine.SHIZUKU_REQUEST_CODE
import dev.killer.engine.ShizukuForceStopperImpl
import dev.killer.engine.ShizukuStatus
import dev.killer.engine.isFailureReason
import dev.killer.engine.plainReason
import dev.killer.engine.shizukuStatus
import dev.killer.engine.summarizeKillReport
import dev.killer.ui.overlay.ClosingOverlayController
import dev.killer.ui.overlay.hasOverlayPermission
import rikka.shizuku.Shizuku
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Exactly three screens. No nav library: three destinations and one back rule is less machinery than a graph. */
enum class Screen { Permissions, Home, Closing }

/** Slice 14: Core → "Protected", Other → "System apps" (Claude review mistake 4). Slice 16 (O): Running → "Recent" — the list is apps used recently, not live "running" apps. The label is what the tab shows. */
enum class AppTab(val label: String) {
    Running("Recent"),
    SystemApps("System apps"),
    Protected("Protected"),
}

/** Closing screen phases, matching the concept's idle → running → done. */
enum class ClosingPhase { Running, Done, Idle }

/** One row on Home, derived from the extracted engine's AppInfo. */
data class HomeApp(
    val packageName: String,
    val label: String,
    val runningMinutes: Long,
    val keepReason: KeepReason?,
    /** Slice 14 (R16): system apps are never bulk-closed, only single-X. */
    val isSystem: Boolean = false,
    /** Slice 14 (R12): protected by the user's own tap on the row's lock. */
    val userProtected: Boolean = false,
) {
    val isKept: Boolean get() = keepReason != null

    /**
     * Slice 14 (R14): "N min this week", no "Detected". A kept row leads
     * with its reason ("Core app" / "Kept safe"); a row with no minutes and
     * no reason shows nothing rather than an invented label.
     */
    fun detail(): String {
        val minutes = if (runningMinutes > 0) "$runningMinutes min this week" else null
        return when {
            keepReason != null && minutes != null -> "${keepReason.label} • $minutes"
            keepReason != null -> keepReason.label
            minutes != null -> minutes
            else -> ""
        }
    }
}

/** Slice 14 (R16, F3): only these apps can ever enter a bulk queue (Close All / Close selected). System apps close one by one with the X; kept apps never close. */
fun bulkClosable(app: HomeApp): Boolean = !app.isKept && !app.isSystem

data class KillerUiState(
    val screen: Screen = Screen.Home,
    val usageAccess: Boolean = false,
    val accessibility: Boolean = false,
    /** Optional: only keeps the closing progress visible above Settings. Never gates closing. */
    val overlayPermission: Boolean = false,
    /** Slice 12: Shizuku fast close. Optional, never gates closing or Continue. */
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NotRunning,
    val apps: List<HomeApp> = emptyList(),
    val otherApps: List<HomeApp> = emptyList(),
    val coreApps: List<HomeApp> = emptyList(),
    val tab: AppTab = AppTab.Running,
    val loading: Boolean = true,
    val phase: ClosingPhase = ClosingPhase.Idle,
    val closingLabel: String = "",
    val closingIndex: Int = 0,
    val closingTotal: Int = 0,
    val ringProgress: Float = 0f,
    val closedCount: Int = 0,
    val keptSafeCount: Int = 0,
    val skippedCount: Int = 0,
    val skippedDetails: List<String> = emptyList(),
    /** Slice 14 (R14): true when Shizuku was Ready at the start of this run, so the fast path was used and no Settings screens appeared. */
    val fastPath: Boolean = false,
    /** True when the progress overlay window was actually shown for this run. False means closing fell back to the in-app screen (usually the overlay permission is off on this install) — the Done screen says so. */
    val toast: String? = null,
    /** Slice 16 (C): a toast wears ✓ only when the action succeeded. */
    val toastSuccess: Boolean = false,
    /** Slice 16 (L): the closing-cost line shows once, until the first run starts. */
    val costLineSeen: Boolean = false,
    /** Slice 16 (G): a refresh is in flight — the Refresh button says so. */
    val refreshing: Boolean = false,
    val query: String = "",
    val selectedRunning: Set<String> = emptySet(),
    val pendingTargets: List<HomeApp> = emptyList(),
    val pendingKept: List<HomeApp> = emptyList(),
) {
    val count: Int get() = apps.size
    /** Slice 14 (R16, F3): Close All's queue and its button count are this one list — system apps and kept apps can never enter it. */
    val closable: List<HomeApp> get() = apps.filter(::bulkClosable)
    val keptRows: List<HomeApp> get() = apps.filter { it.isKept }
    val visibleApps: List<HomeApp> get() = when (tab) {
        AppTab.Running -> apps
        AppTab.SystemApps -> otherApps
        AppTab.Protected -> coreApps
    }
}

class KillerViewModel(app: Application) : AndroidViewModel(app) {

    private val context: Context = app.applicationContext
    private val prefs = context.getSharedPreferences("killer_setup", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(KillerUiState())
    val state: StateFlow<KillerUiState> = _state.asStateFlow()

    private var closeJob: Job? = null
    private var loadJob: Job? = null
    // Slice 16 (D): once per session, by design — the user is asked once,
    // then never nagged again in this run of the app. `confirmedInSession`
    // is set on confirm and never reset until the process dies.
    private var confirmedInSession = false

    /**
     * Slice 3: floats the closing progress above Settings while apps close.
     * Mirrors this ViewModel's progress state; Cancel routes to [cancelClosing].
     */
    private val overlayController = ClosingOverlayController(
        context = context,
        state = _state,
        onCancel = { cancelClosing() },
    )

    init {
        _state.update {
            it.copy(
                screen = startScreen(),
                // Slice 16 (L): the cost line shows until the first closing run starts.
                costLineSeen = prefs.getBoolean("cost_line_seen", false),
            )
        }
        refreshPermissions()
        // Slice 14 (R12, F1): seed the alarm clock + phone as protected
        // BEFORE the first list is built — synchronously, so Close All can
        // never run before the persisted list exists.
        dev.killer.engine.UserKeepSafe.ensureSeeded(context)
        loadApps()
    }

    // ------------------------------------------------------------ permissions

    fun refreshPermissions() {
        val usage = AppKillerEngine.hasUsageAccessPermission(context)
        val a11y = AppKillerEngine.isAccessibilityEnabled(context)
        // Re-checked on every return from Settings, like the other two. The
        // overlay permission never forces the Permissions screen: closing
        // works with or without it.
        val overlay = hasOverlayPermission(context)
        // Slice 12: re-checked on every resume too, so the card follows the
        // Shizuku app being started or granted while Killer is in the back.
        val shizuku = shizukuStatus()
        _state.update {
            it.copy(
                usageAccess = usage,
                accessibility = a11y,
                overlayPermission = overlay,
                shizukuStatus = shizuku,
                screen = if ((!usage || !a11y) && it.screen != Screen.Closing) Screen.Permissions else it.screen,
            )
        }
    }

    fun openUsageAccessSettings() = AppKillerEngine.openUsageAccessSettings(context)

    fun openAccessibilitySettings() = AppKillerEngine.openAccessibilitySettings(context)

    fun openOverlayPermissionSettings() = dev.killer.ui.overlay.openOverlayPermissionSettings(context)

    /**
     * Slice 12: the Shizuku card's Enable button routes by status. Ready
     * does nothing (the card already shows Enabled); NeedsPermission asks
     * Shizuku once; NotRunning opens the Shizuku app so the user can start
     * it, or says so when it is not installed.
     */
    fun onEnableShizuku() {
        when (_state.value.shizukuStatus) {
            ShizukuStatus.Ready -> Unit
            ShizukuStatus.NeedsPermission -> requestShizukuPermission()
            ShizukuStatus.NotRunning -> openShizukuApp()
        }
    }

    fun requestShizukuPermission() {
        try {
            if (Shizuku.isPreV11() || !Shizuku.pingBinder()) {
                showToast("Shizuku isn't running — start it first.")
                refreshPermissions()
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                refreshPermissions()
                return
            }
            Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
        } catch (_: Exception) {
            refreshPermissions()
        }
    }

    /** Called from MainActivity when Shizuku answers the permission request. */
    fun onShizukuPermissionResult(granted: Boolean) {
        refreshPermissions()
        if (!granted) {
            showToast("Shizuku permission denied — Killer will use the slower Settings way.")
        }
    }

    fun openShizukuApp() {
        val intent = try {
            context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        } catch (_: Exception) {
            null
        }
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                showToast("Couldn't open Shizuku.")
            }
        } else {
            showToast("Shizuku isn't installed — install it first, then start it.")
        }
    }

    fun continueFromPermissions() {
        if (!_state.value.usageAccess || !_state.value.accessibility) return
        markSetupDone()
        _state.update { it.copy(screen = Screen.Home) }
        loadApps()
    }

    private fun setupDone(): Boolean = prefs.getBoolean("completed", false)

    private fun markSetupDone() = prefs.edit().putBoolean("completed", true).apply()

    private fun startScreen(): Screen = if (setupDone()) Screen.Home else Screen.Permissions

    // ------------------------------------------------------------------ apps

    fun loadApps() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) {
                // The extracted engine does detection: core filter, stopped check,
                // accessibility observations, UsageStats window, ActivityManager union.
                val installed = AppKillerEngine.loadInstalledApps(context)
                val minutes = foregroundMinutes()
                val launchers = AppKillerEngine.launcherPackages(context)
                fun isLauncher(packageName: String) = launchers?.contains(packageName) ?: true
                fun row(info: AppInfo): HomeApp {
                    val reason = if (AppCategories.isCore(info.packageName) || isLauncher(info.packageName))
                        KeepReason.KillerItself else KeepSafe.reasonToKeep(context, info.packageName)
                    return HomeApp(
                        packageName = info.packageName,
                        label = info.label,
                        runningMinutes = minutes[info.packageName] ?: 0L,
                        keepReason = reason,
                        isSystem = info.isSystem,
                        // Slice 14 (R12): only the user's own tap protects; core/launcher rows carry KillerItself above.
                        userProtected = reason == KeepReason.UserProtected,
                    )
                }
                // Slice 16 (J): locked/protected apps sort LAST, not top.
                val running = installed.filter { AppCategories.isRunning(it) && !isLauncher(it.packageName) }
                    .map(::row).sortedWith(compareBy<HomeApp> { it.isKept }.thenBy { it.label.lowercase() })
                val other = installed.filter { AppCategories.belongsToOtherTab(it) && !isLauncher(it.packageName) }.map(::row)
                val core = installed.filter { it.packageName != context.packageName && (AppCategories.isCore(it.packageName) || isLauncher(it.packageName)) }.map(::row)
                Triple(running, other, core)
            }
            _state.update { it.copy(apps = rows.first, otherApps = rows.second, coreApps = rows.third, loading = false, refreshing = false,
                // Slice 14 (R16): a selection can only ever hold bulk-closable apps — a system app must never sit in "Close selected • N".
                selectedRunning = it.selectedRunning.intersect(rows.first.filter(::bulkClosable).map { row -> row.packageName }.toSet())) }
        }
    }

    /** Slice 16 (G): Refresh gives visible feedback while the list reloads. */
    fun refreshApps() {
        _state.update { it.copy(refreshing = true) }
        loadApps()
    }

    /** Real foreground minutes in the extracted engine's 7-day usage window. */
    private fun foregroundMinutes(): Map<String, Long> {
        if (!AppKillerEngine.hasUsageAccessPermission(context)) return emptyMap()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE)
            as? android.app.usage.UsageStatsManager ?: return emptyMap()
        val now = System.currentTimeMillis()
        return try {
            val stats = usm.queryUsageStats(
                android.app.usage.UsageStatsManager.INTERVAL_BEST,
                now - AppKillerEngine.USAGE_STATS_WINDOW_MS,
                now,
            ) ?: return emptyMap()
            val out = HashMap<String, Long>()
            for (u in stats) {
                val pkg = u.packageName?.trim().orEmpty()
                if (pkg.isEmpty()) continue
                val mins = u.totalTimeInForeground / 60_000L
                if (mins > 0) out[pkg] = (out[pkg] ?: 0L) + mins
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun goHome() {
        _state.update { it.copy(screen = if (it.usageAccess && it.accessibility) Screen.Home else Screen.Permissions, phase = ClosingPhase.Idle, tab = AppTab.Running) }
        loadApps()
    }

    fun setQuery(query: String) = _state.update { it.copy(query = query) }

    /**
     * Slice 14 (R12): tap the lock on a row toggles that app's protection.
     * The choice persists (reboot-safe); the list reloads so the row flips
     * to locked/unlocked at once. Core apps have no toggle and are refused
     * here as well — the lock on a core row is never tappable.
     */
    fun toggleKeepSafe(packageName: String) {
        if (AppCategories.isCore(packageName)) return
        viewModelScope.launch {
            val nowProtected = withContext(Dispatchers.IO) {
                dev.killer.engine.UserKeepSafe.toggleUserProtected(context, packageName)
            }
            showToast(if (nowProtected) "Kept safe — Killer won't close it." else "Removed from Keep Safe.", success = true)
            loadApps()
        }
    }

    fun toggleRunning(packageName: String) = _state.update {
        // Slice 14 (R16): a system app can never be selected for bulk close — its checkbox is not shown at all.
        val app = it.apps.find { row -> row.packageName == packageName }
        if (app == null || !bulkClosable(app)) it else it.copy(
            selectedRunning = if (packageName in it.selectedRunning) it.selectedRunning - packageName else it.selectedRunning + packageName,
        )
    }
    fun selectRunning() = _state.update { it.copy(selectedRunning = it.apps.filter(::bulkClosable).map { row -> row.packageName }.toSet()) }
    fun clearRunning() = _state.update { it.copy(selectedRunning = emptySet()) }
    fun closeSelectedRunning() {
        val s = _state.value
        startClosing(s.apps.filter { it.packageName in s.selectedRunning && bulkClosable(it) }, s.keptRows)
    }
    fun setTab(tab: AppTab) = _state.update { it.copy(tab = tab) }

    /** Slice 16 (C): ✓ only on success — errors and info never wear one. */
    fun showToast(text: String?, success: Boolean = false) =
        _state.update { it.copy(toast = text, toastSuccess = success) }

    // --------------------------------------------------------------- closing

    /** Per-app close uses the same protected engine and report as Close All. */
    fun closeOne(app: HomeApp) {
        if (!app.isKept) startClosing(listOf(app), _state.value.keptRows)
    }

    fun closeAll() = startClosing(_state.value.closable, _state.value.keptRows)

    fun dismissConfirmation() = _state.update { it.copy(pendingTargets = emptyList(), pendingKept = emptyList()) }
    fun confirmClosing() {
        val s = _state.value
        confirmedInSession = true
        dismissConfirmation()
        startClosing(s.pendingTargets, s.pendingKept)
    }

    private fun startClosing(targets: List<HomeApp>, kept: List<HomeApp>) {
        if (closeJob?.isActive == true || targets.isEmpty()) return
        if (!confirmedInSession) {
            _state.update { it.copy(pendingTargets = targets, pendingKept = kept) }
            return
        }
        if (!_state.value.usageAccess || !_state.value.accessibility) {
            _state.update { it.copy(screen = Screen.Permissions) }
            return
        }

        _state.update {
            it.copy(
                screen = Screen.Closing,
                phase = ClosingPhase.Running,
                closingTotal = targets.size,
                closingIndex = 0,
                ringProgress = 0f,
                closingLabel = targets.firstOrNull()?.label ?: "",
                closedCount = 0,
                skippedCount = 0,
                skippedDetails = emptyList(),
                keptSafeCount = kept.size,
                // Slice 14 (R14): Shizuku Ready means the fast path runs and no Settings screens appear.
                fastPath = it.shizukuStatus == ShizukuStatus.Ready,
                // Slice 16 (L): the cost line has now been stated once — it never nags again.
                costLineSeen = true,
            )
        }
        // Slice 16 (L): persist the once-shown cost line.
        prefs.edit().putBoolean("cost_line_seen", true).apply()

        closeJob = viewModelScope.launch {
            try {
                // Show the progress overlay and confirm it is drawn BEFORE the
                // first Settings intent fires. Without the overlay permission
                // this returns false at once and closing falls back to the
                // in-app Closing screen, exactly as before.
                // Slice 9: point the window at the running AccessibilityService
                // (TYPE_ACCESSIBILITY_OVERLAY — the only type the system does
                // not hide over Settings). Without the service, fall back to
                // the app-context overlay; the engine fails the run anyway
                // when the service is not running.
                overlayController.resetRunStats()
                val service = AppKillerAccessibilityService.instance
                if (service != null) {
                    overlayController.useServiceContext(service)
                } else {
                    overlayController.useAppContext()
                }
                val overlayShown = overlayController.showAndAwait()
                Log.d("Killer", "startClosing: overlay shown=$overlayShown")
                // Let the Closing UI render before launching the system Settings UI.
                delay(400)
                val labels = targets.associate { it.packageName to it.label }

                val report = withContext(Dispatchers.IO) {
                    // The extracted engine runs the loop, cancels cleanly, and counts
                    // only dismissals that actually happened.
                    AppKillerEngine.executeKillList(
                        context = context,
                        packagesToKill = targets.map { it.packageName },
                        appLabels = labels,
                        protectedPackages = kept.map { it.packageName }.toSet(),
                        // Slice 12: the fast path. The engine binds Shizuku
                        // at the start of the run and falls back to Settings
                        // whenever it is unavailable.
                        shizuku = ShizukuForceStopperImpl(context),
                        onProgress = { p ->
                            val fraction = if (p.total == 0) 0f else (p.current - 1).toFloat() / p.total
                            Log.d("Killer", "progress: app ${p.current}/${p.total} ${p.currentLabel}")
                            // Slice 8: if the overlay window vanished mid-loop, bring it
                            // back now — the next app's Settings must never be visible.
                            overlayController.ensureShown()
                            _state.update {
                                it.copy(
                                    closingIndex = p.current,
                                    closingLabel = p.currentLabel,
                                    ringProgress = fraction.coerceIn(0f, 1f),
                                )
                            }
                        },
                    )
                }

                // The ring never jumps: ease the last leg to 100% over one app's pace.
                animateRingTo(1f)

                // At Done the overlay goes away and the Done screen shows.
                overlayController.hide("done")

                // Slice 14 (R13): "Already stopped" counts as closed, never as skipped.
                val summary = summarizeKillReport(report)
                _state.update {
                    it.copy(
                        phase = ClosingPhase.Done,
                        selectedRunning = emptySet(),
                        ringProgress = 1f,
                        closedCount = summary.closed,
                        skippedCount = summary.skipped,
                        // Slice 16 (D): only real failures, in plain words —
                        // "Protected" and "Already stopped" never appear under "Not closed".
                        skippedDetails = report.skipped
                            .filter { isFailureReason(it.second) }
                            .map { (pkg, reason) -> "${labels[pkg] ?: pkg}: ${plainReason(reason)}" },
                        keptSafeCount = kept.size + report.skipped.count { it.second == "Protected" },
                    )
                }
                loadApps()
            } finally {
                // Every exit path (Done, Cancel, error) removes the overlay.
                overlayController.hide("finally")
            }
        }
    }

    private suspend fun animateRingTo(target: Float) {
        val from = _state.value.ringProgress
        val steps = 12
        for (i in 1..steps) {
            delay(25)
            val v = from + (target - from) * (i.toFloat() / steps)
            _state.update { it.copy(ringProgress = v) }
        }
    }

    /** Cancel stops cleanly and returns to Home with whatever is left. */
    fun cancelClosing() {
        // The overlay's Cancel lands here too: stop immediately, drop the card.
        overlayController.hide("cancel")
        closeJob?.cancel()
        closeJob = null
        // Slice 16 (M): on the slow path Settings is in front — changing
        // Compose state alone leaves the user staring at Settings. Bring
        // Killer back to the front, on every cancel path.
        bringKillerToFront()
        _state.update {
            it.copy(
                screen = Screen.Home,
                phase = ClosingPhase.Idle,
                ringProgress = 0f,
                toast = "Closing stopped — the rest stayed open.",
            )
        }
        loadApps()
    }

    /** Best effort: MainActivity to the front (SINGLE_TOP — a no-op when already front). */
    private fun bringKillerToFront() {
        try {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    fun dismissToast() = _state.update { it.copy(toast = null) }

    override fun onCleared() {
        overlayController.hide("cleared")
        closeJob?.cancel()
        super.onCleared()
    }
}
