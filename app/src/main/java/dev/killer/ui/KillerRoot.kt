package dev.killer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import dev.killer.ui.components.KillerDialog
import dev.killer.ui.components.OutlineButton
import dev.killer.ui.components.PrimaryButton
import dev.killer.ui.screens.ClosingScreen
import dev.killer.ui.screens.HomeScreen
import dev.killer.ui.screens.PermissionsScreen
import dev.killer.engine.pluralize
import dev.killer.engine.shouldShowCostLine
import dev.killer.ui.theme.KillerColors
import dev.killer.ui.theme.KillerMotion
import dev.killer.ui.theme.KillerType
import kotlinx.coroutines.delay

/** Slice 16 (C): long toasts stay up ~4s so they can be read; short ones 2.5s. Pure, for tests. */
fun toastDurationMs(message: String): Long = if (message.length > 45) 4000 else 2500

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
    // Slice 16 (C): long messages stay up ~4s, not 2.4s.
    LaunchedEffect(state.toast) {
        if (state.toast != null) {
            delay(toastDurationMs(state.toast!!))
            viewModel.dismissToast()
        }
    }

    if (state.pendingTargets.isNotEmpty()) {
        // Slice 16 (D): the app's own dialog — big buttons, plain words.
        // Slice 14 (R13): "Force stop 1 app?", never "1 apps?".
        // The confirm appears once per session, by design (see ViewModel).
        KillerDialog(
            onDismissRequest = viewModel::dismissConfirmation,
            title = "Force stop ${pluralize(state.pendingTargets.size, "app")}?",
        ) {
            Text(
                text = "Killer force-stops the selected apps — fast with Shizuku, or through Settings otherwise. You can cancel the queue.",
                color = KillerColors.TextSecondary,
                fontSize = KillerType.Body,
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton(label = "Continue", onClick = viewModel::confirmClosing)
            Spacer(Modifier.height(12.dp))
            OutlineButton(label = "Cancel", onClick = viewModel::dismissConfirmation)
        }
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
                        selectedRecent = state.selectedRecent,
                        onToggleRecent = viewModel::toggleRecent,
                        onSelectRecent = viewModel::selectRecent,
                        onClearRecent = viewModel::clearRecent,
                        onCloseSelectedRecent = viewModel::closeSelectedRecent,
                        onRefresh = viewModel::refreshApps,
                        refreshing = state.refreshing,
                        recentCount = state.apps.size,
                        closableCount = state.closable.size,
                        loading = state.loading,
                        tab = state.tab,
                        onTab = viewModel::setTab,
                        onCloseOne = viewModel::closeOne,
                        onCloseAll = viewModel::closeAll,
                        // Slice 13: the fast-close card needs the same state
                        // the Permissions screen already shows.
                        shizukuStatus = state.shizukuStatus,
                        onEnableShizuku = viewModel::onEnableShizuku,
                        // Slice 16 (L): the cost line shows once, until the first run.
                        // Slice 20: the helper says it — the call site no longer inlines the check.
                        showCostLine = shouldShowCostLine(state.costLineSeen),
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
                    // Slice 16 (C, J): clear of the Close button — it never overlaps it.
                    .padding(bottom = 104.dp)
                    .background(KillerColors.Surface2, shape = RoundedCornerShape(percent = 50))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    // Slice 16 (C): ✓ only when the action succeeded.
                    text = if (state.toastSuccess) "✓ $message" else message,
                    color = KillerColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
