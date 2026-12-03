package dev.killer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import dev.killer.ui.screens.ClosingScreen
import dev.killer.ui.screens.HomeScreen
import dev.killer.ui.screens.PermissionsScreen
import dev.killer.engine.pluralize
import dev.killer.ui.theme.KillerColors
import dev.killer.ui.theme.KillerMotion
import kotlinx.coroutines.delay

/**
 * Navigation across exactly three screens. No nav library: three destinations and
 * one back rule is less machinery than a graph.
 */
@Composable
fun KillerRoot(viewModel: KillerViewModel = viewModel()) {
    // Slice 9: collectAsState(), NOT collectAsStateWithLifecycle(). The
    // lifecycle-gated version pauses while MainActivity is STOPPED (Settings
    // in the foreground) and freezes the Closing screen at App 4 — exactly
    // the frozen frame the user saw during transitions. The Closing screen
    // must keep updating while Settings is in front.
    val state by viewModel.state.collectAsState()

    BackHandler(enabled = state.screen == Screen.Closing) {
        when (state.screen) {
            Screen.Closing -> if (state.phase == ClosingPhase.Running) viewModel.cancelClosing() else viewModel.goHome()
            Screen.Permissions -> if (state.usageAccess && state.accessibility) viewModel.continueFromPermissions()
            Screen.Home -> Unit
        }
    }

    // Returning from a system settings page must re-read the permissions.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
        if (state.screen == Screen.Home) {
            viewModel.loadApps()
        }
    }

    // Toasts are short and calm, never a system dialog.
    LaunchedEffect(state.toast) {
        if (state.toast != null) {
            delay(2400)
            viewModel.dismissToast()
        }
    }

    if (state.pendingTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::dismissConfirmation,
            // Slice 14 (R13): "Force stop 1 app?", never "1 apps?".
            title = { Text("Force stop ${pluralize(state.pendingTargets.size, "app")}?") },
            text = { Text("Killer force-stops the selected apps — fast with Shizuku, or through Settings otherwise. You can cancel the queue.") },
            confirmButton = { TextButton(onClick = viewModel::confirmClosing) { Text("Continue") } },
            dismissButton = { TextButton(onClick = viewModel::dismissConfirmation) { Text("Cancel") } },
        )
    }

    Box(modifier = Modifier.fillMaxSize().background(KillerColors.Background)) {
        Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
            AnimatedContent(
                targetState = state.screen,
                transitionSpec = {
                    fadeIn(tween(KillerMotion.STANDARD_MS)) togetherWith
                        fadeOut(tween(KillerMotion.STANDARD_MS))
                },
                label = "screen",
            ) { screen ->
                when (screen) {
                    Screen.Permissions -> PermissionsScreen(
                        usageAccess = state.usageAccess,
                        accessibility = state.accessibility,
                        overlayPermission = state.overlayPermission,
                        shizukuStatus = state.shizukuStatus,
                        onEnableUsage = viewModel::openUsageAccessSettings,
                        onEnableAccessibility = viewModel::openAccessibilitySettings,
                        onEnableOverlay = viewModel::openOverlayPermissionSettings,
                        onEnableShizuku = viewModel::onEnableShizuku,
                        onContinue = viewModel::continueFromPermissions,
                    )

                    Screen.Home -> HomeScreen(
                        apps = state.visibleApps.filter { it.label.contains(state.query, true) || it.packageName.contains(state.query, true) },
                        query = state.query,
                        onQuery = viewModel::setQuery,
                        selectedRunning = state.selectedRunning,
                        onToggleRunning = viewModel::toggleRunning,
                        onSelectRunning = viewModel::selectRunning,
                        onClearRunning = viewModel::clearRunning,
                        onCloseSelectedRunning = viewModel::closeSelectedRunning,
                        onRefresh = viewModel::loadApps,
                        runningCount = state.apps.size,
                        closableCount = state.closable.size,
                        loading = state.loading,
                        tab = state.tab,
                        onTab = viewModel::setTab,
                        onCloseOne = viewModel::closeOne,
                        onCloseAll = viewModel::closeAll,
                        // Slice 14 (R12): the row's lock toggles Keep Safe.
                        onToggleKeepSafe = viewModel::toggleKeepSafe,
                        // Slice 13: the fast-close card needs the same state
                        // the Permissions screen already shows.
                        shizukuStatus = state.shizukuStatus,
                        onEnableShizuku = viewModel::onEnableShizuku,
                    )

                    Screen.Closing -> ClosingScreen(
                        phase = state.phase,
                        currentLabel = state.closingLabel,
                        index = state.closingIndex,
                        total = state.closingTotal,
                        progress = state.ringProgress,
                        closedCount = state.closedCount,
                        keptSafeCount = state.keptSafeCount,
                        skippedCount = state.skippedCount,
                        skippedDetails = state.skippedDetails,
                        // Slice 14 (R14): the running line differs on the fast path — no Settings screens appear there.
                        fastPath = state.fastPath,
                        onCancel = viewModel::cancelClosing,
                        onBackHome = viewModel::goHome,
                    )

                }
            }
        }

        state.toast?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 88.dp)
                    .background(KillerColors.Surface2, shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "✓ $message",
                    color = KillerColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                )
            }
        }
    }
}
