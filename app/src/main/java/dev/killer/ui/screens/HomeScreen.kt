package dev.killer.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.killer.engine.ShizukuStatus
import dev.killer.ui.HomeApp
import dev.killer.ui.AppTab
import dev.killer.ui.bulkClosable
import dev.killer.ui.components.DepthHalo
import dev.killer.ui.components.KillerCard
import dev.killer.ui.components.KillerHeader
import dev.killer.ui.components.Pill
import dev.killer.ui.components.PrimaryButton
import dev.killer.ui.components.clickableNoRipple
import dev.killer.ui.components.tapScale
import dev.killer.ui.icons.KillerIcons
import dev.killer.ui.theme.KillerColors
import dev.killer.ui.theme.KillerDimens
import dev.killer.ui.theme.KillerMotion
import dev.killer.ui.theme.KillerType

/**
 * Screen 2 — Home. The list.
 *
 * Slice 14 (R14/R15/R16): true words ("{n} apps to close", "Nothing to
 * close right now", "N min this week"), the header lives INSIDE the
 * scrolling list with only the tabs pinned (stickyHeader) so 5+ rows are
 * visible, `imePadding()` keeps search results above the keyboard, and
 * bulk close never touches system apps — the System apps tab has no
 * selection and no Close button; a system app closes one by one with its X.
 * The lock on a row toggles that app's Keep Safe protection (R12).
 * Slice 15 (R17): the Select-all + Refresh row is pinned with the tabs too
 * — Slice 14 left it in the scrolling list and it scrolled off-screen.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    apps: List<HomeApp>,
    query: String,
    onQuery: (String) -> Unit,
    selectedRunning: Set<String>,
    onToggleRunning: (String) -> Unit,
    onSelectRunning: () -> Unit,
    onClearRunning: () -> Unit,
    onCloseSelectedRunning: () -> Unit,
    onRefresh: () -> Unit,
    runningCount: Int,
    closableCount: Int,
    loading: Boolean,
    tab: AppTab,
    onTab: (AppTab) -> Unit,
    onCloseOne: (HomeApp) -> Unit,
    onCloseAll: () -> Unit,
    onToggleKeepSafe: (String) -> Unit,
    // Slice 13: the Shizuku fast-close card lives on Home too — the
    // Permissions screen is first-run only, so existing users never see it
    // there. Same state the Permissions card uses, refreshed on resume.
    shizukuStatus: ShizukuStatus,
    onEnableShizuku: () -> Unit,
) {
    // Slice 10: the depth canvas — true black + red halo behind the content.
    Box(modifier = Modifier.fillMaxSize().background(KillerColors.Background)) {
        DepthHalo()
        Column(modifier = Modifier.fillMaxSize()) {

        // Slice 14 (R15) + Slice 15 (R17): the header scrolls with the list
        // — only the tabs and the Select-all row stay pinned. The sticky
        // Close button below is the one thing that never scrolls away.
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().imePadding(),
            contentPadding = PaddingValues(horizontal = KillerDimens.PagePadding),
            verticalArrangement = Arrangement.spacedBy(KillerDimens.BetweenCards),
        ) {
            item {
                Column {
                    Spacer(Modifier.height(3.dp))
                    // Header keeps the concept's exact chrome: logo + wordmark + "{n} to close".
                    KillerHeader(trailingPill = "$runningCount to close", markSize = 32, wordmarkSize = 19)

                    Spacer(Modifier.height(24.dp))

                    Text(
                        text = when (tab) {
                            AppTab.Running -> "$runningCount apps to close"
                            AppTab.SystemApps -> "System apps"
                            AppTab.Protected -> "Protected"
                        },
                        color = KillerColors.TextPrimary,
                        fontSize = KillerType.HeadlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = KillerType.TightTracking.sp,
                        lineHeight = 32.sp,
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = when (tab) {
                            // Slice 14 (R14): a row tap does nothing — only the X closes one app.
                            AppTab.Running -> "Tap ✕ to close one app, or close them all at once."
                            AppTab.SystemApps -> "System apps that aren't active right now."
                            AppTab.Protected -> "These stay open to keep your phone safe."
                        },
                        color = KillerColors.TextSecondary,
                        fontSize = KillerType.Body,
                    )

                    Spacer(Modifier.height(12.dp))
                }
            }

            // Slice 14 (R15, F4) + Slice 15 (R17): the tabs AND the Select-all
            // row are pinned — the search and the Shizuku card scroll away so
            // the list gets the screen. Slice 14 put the select row in the
            // scrolling list and it scrolled off-screen; the user read it as
            // broken. Keep this pinned area slim (one row) so 5+ rows fit.
            stickyHeader {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(KillerColors.Background)
                        .padding(vertical = 4.dp),
                ) {
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppTab.entries.forEach { option ->
                                val interaction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                Text(
                                    text = option.label,
                                    color = if (tab == option) KillerColors.TextPrimary else KillerColors.TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clip(RoundedCornerShape(20.dp))
                                        .background(if (tab == option) KillerColors.Accent else KillerColors.Surface2)
                                        .clickableNoRipple(true, interaction) { onTab(option) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                        // Slice 15 (R17): one toggle button, pinned with the
                        // tabs — it selects all, and the same button deselects
                        // all. Running tab only — the System apps tab has no
                        // bulk close, so there is nothing to select.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (tab == AppTab.Running) {
                                TextButton(onClick = if (selectedRunning.isNotEmpty()) onClearRunning else onSelectRunning) {
                                    Text(if (selectedRunning.isNotEmpty()) "Deselect all" else "Select all")
                                }
                            }
                            TextButton(onClick = onRefresh) { Text("Refresh") }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(value = query, onValueChange = onQuery, singleLine = true,
                    label = { Text("Search apps or packages") }, modifier = Modifier.fillMaxWidth())
            }

            // Slice 13: fast-close card, above the list on every tab. It
            // never gates closing — it only turns the fast path on or off.
            item {
                ShizukuHomeCard(status = shizukuStatus, onEnableShizuku = onEnableShizuku)
            }

            // The list settles gently: cards fade + slide out, never just vanish.
            if (loading) {
                item {
                    Text("Loading apps…", color = KillerColors.TextSecondary, modifier = Modifier.padding(24.dp))
                }
            } else if (apps.isEmpty() && tab == AppTab.Running && query.isBlank()) {
                item {
                    Box(modifier = Modifier.fillParentMaxHeight(0.6f)) {
                        EmptyState()
                    }
                }
            } else if (apps.isEmpty()) {
                item {
                    Text("No apps found", color = KillerColors.TextSecondary, modifier = Modifier.padding(24.dp))
                }
            } else {
                items(apps, key = { it.packageName }) { app ->
                    // Explicit receiver: LazyItemScope is not a ColumnScope.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = true,
                        enter = fadeIn(tween(KillerMotion.STANDARD_MS)) +
                            slideInVertically(tween(KillerMotion.STANDARD_MS)) { it / 6 },
                        exit = fadeOut(tween(KillerMotion.STANDARD_MS)) +
                            shrinkVertically(tween(KillerMotion.STANDARD_MS)),
                    ) {
                        AppCard(
                            app = app,
                            onClose = { onCloseOne(app) },
                            selected = tab == AppTab.Running && app.packageName in selectedRunning,
                            // Slice 14 (R16): only bulk-closable rows on the
                            // Running tab get a checkbox — a system app's
                            // checkbox would promise a bulk close that never happens.
                            onSelect = if (tab == AppTab.Running && bulkClosable(app)) {
                                { onToggleRunning(app.packageName) }
                            } else null,
                            onToggleKeepSafe = onToggleKeepSafe,
                        )
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }

        // Sticky, never scrolls away. Running tab only: the System apps tab
        // has no bulk close (R16) and the Protected tab has nothing to close.
        if (tab == AppTab.Running) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KillerColors.Background)
                    .padding(horizontal = KillerDimens.PagePadding, vertical = 12.dp),
            ) {
                PrimaryButton(
                    label = if (selectedRunning.isNotEmpty()) "Close selected • ${selectedRunning.size}" else "Close All • $closableCount",
                    enabled = !loading && (selectedRunning.isNotEmpty() || closableCount > 0),
                    onClick = if (selectedRunning.isNotEmpty()) onCloseSelectedRunning else onCloseAll,
                    height = KillerDimens.PrimaryButtonHeight.value.toInt(),
                )
            }
        }
        }
    }
}

@Composable
private fun AppCard(
    app: HomeApp,
    onClose: () -> Unit,
    selected: Boolean,
    onSelect: (() -> Unit)?,
    onToggleKeepSafe: (String) -> Unit,
) {
    val (cardScale, cardInteraction) = tapScale()
    val (xScale, xInteraction) = tapScale()
    val (lockScale, lockInteraction) = tapScale()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(KillerDimens.AppCardHeight)
            .then(cardScale)
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(KillerDimens.CardRadius),
                ambientColor = Color.Black.copy(alpha = 0.6f),
                spotColor = Color.Black.copy(alpha = 0.6f),
            )
            .clip(RoundedCornerShape(KillerDimens.CardRadius))
            // Slice 10: layered card — light from above (Surface2 fading to Surface).
            .background(
                Brush.verticalGradient(
                    listOf(KillerColors.Surface2, KillerColors.Surface),
                )
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIconTile(app)

        Spacer(Modifier.size(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                color = KillerColors.TextPrimary,
                fontSize = KillerType.AppName,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = app.detail(),
                color = KillerColors.TextSecondary,
                fontSize = KillerType.Pill,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (onSelect != null) {
            androidx.compose.material3.Checkbox(checked = selected, onCheckedChange = { onSelect() })
        }

        if (app.isKept) {
            // Slice 14 (R12): the lock sits in the X slot. A user-protected
            // row's lock is mint and tappable — tap again to unprotect. A
            // core row's lock is fixed: core apps are never closable.
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .then(lockScale)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(KillerColors.Surface2)
                    .clickableNoRipple(
                        enabled = app.userProtected,
                        interaction = lockInteraction,
                        onClick = { onToggleKeepSafe(app.packageName) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                KillerIcons.Draw(
                    KillerIcons.Lock, 20,
                    if (app.userProtected) KillerColors.Mint else KillerColors.TextSecondary,
                )
            }
        } else {
            // Slice 14 (R12): a closable row carries its own lock toggle
            // next to the X — tap it to protect this app.
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(lockScale)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(KillerColors.Surface2)
                    .clickableNoRipple(enabled = true, interaction = lockInteraction, onClick = { onToggleKeepSafe(app.packageName) }),
                contentAlignment = Alignment.Center,
            ) {
                KillerIcons.Draw(KillerIcons.Lock, 20, KillerColors.TextSecondary)
            }

            Spacer(Modifier.size(8.dp))

            // One big X in a soft circle. No swipe, no long-press, no checkbox.
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .then(xScale)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(KillerColors.Surface2)
                    .clickableNoRipple(enabled = true, interaction = xInteraction, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                KillerIcons.Draw(KillerIcons.X, 20, KillerColors.TextSecondary)
            }
        }
    }
}

/** The real app icon when the system will give it to us, a stable monogram otherwise. */
@Composable
private fun AppIconTile(app: HomeApp) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val drawable = androidx.compose.runtime.remember(app.packageName) {
        runCatching { context.packageManager.getApplicationIcon(app.packageName) }.getOrNull()
    }
    val color = androidx.compose.runtime.remember(app.packageName) {
        // Deterministic, calm tile colour when no icon is available.
        val palette = listOf(0xFF1E1E20, 0xFF232326, 0xFF1A1A1D)
        androidx.compose.ui.graphics.Color(palette[app.packageName.hashCode().mod(palette.size)])
    }

    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(KillerDimens.IconRadius))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        if (drawable != null) {
            androidx.compose.foundation.Image(
                bitmap = drawable.toBitmap(104, 104).asImageBitmap(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.size(44.dp),
            )
        } else {
            Text(
                text = app.label.take(1).uppercase(),
                color = KillerColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

/**
 * Slice 13 — the fast-close card on Home. Same three states as the
 * Permissions screen card, same routing (`onEnableShizuku` asks once when
 * permission is missing, opens the Shizuku app when it is not running).
 * Compact single row so the list stays the hero: icon + words + one button.
 * It never gates closing — Close All works with or without Shizuku.
 */
@Composable
private fun ShizukuHomeCard(
    status: ShizukuStatus,
    onEnableShizuku: () -> Unit,
) {
    val ready = status == ShizukuStatus.Ready
    val buttonBackground by animateColorAsState(
        targetValue = if (ready) KillerColors.Mint else KillerColors.Accent,
        animationSpec = tween(KillerMotion.STANDARD_MS),
        label = "shizukuHomeButton",
    )
    val buttonTextColor by animateColorAsState(
        targetValue = if (ready) KillerColors.Background else KillerColors.TextPrimary,
        animationSpec = tween(KillerMotion.STANDARD_MS),
        label = "shizukuHomeButtonText",
    )
    val (scaleModifier, interaction) = tapScale()

    KillerCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(KillerDimens.IconRadius))
                    .background(KillerColors.Surface2),
                contentAlignment = Alignment.Center,
            ) {
                KillerIcons.Draw(KillerIcons.Zap, 24, KillerColors.TextPrimary)
            }

            Spacer(Modifier.size(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Close apps fast",
                    color = KillerColors.TextPrimary,
                    fontSize = KillerType.CardTitle,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    // Slice 14 (R14): "instant" is not true — the fast path is much faster, not instant.
                    text = when (status) {
                        ShizukuStatus.Ready -> "Shizuku is on — closing is much faster."
                        ShizukuStatus.NeedsPermission -> "Tap Enable — Shizuku asks once, then closing is much faster."
                        ShizukuStatus.NotRunning -> "Start Shizuku first, then tap Enable here."
                    },
                    color = KillerColors.TextSecondary,
                    fontSize = KillerType.BodySmall,
                    lineHeight = 20.sp,
                )
            }

            Spacer(Modifier.size(12.dp))

            Box(
                modifier = Modifier
                    .height(KillerDimens.MinTapTarget)
                    .then(scaleModifier)
                    .clip(RoundedCornerShape(KillerDimens.CardInnerRadius))
                    .background(buttonBackground)
                    .clickableNoRipple(enabled = !ready, interaction = interaction, onClick = onEnableShizuku)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = when (status) {
                        ShizukuStatus.Ready -> "On ✓"
                        ShizukuStatus.NeedsPermission -> "Enable"
                        ShizukuStatus.NotRunning -> "Open Shizuku"
                    },
                    color = buttonTextColor,
                    fontSize = KillerType.Button,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = KillerDimens.PagePadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        KillerCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(KillerColors.Mint.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    KillerIcons.Draw(KillerIcons.Check, 32, KillerColors.Mint)
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "All quiet.",
                    color = KillerColors.TextPrimary,
                    fontSize = KillerType.Title,
                    fontWeight = FontWeight.ExtraBold,
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    // Slice 14 (R14): the list is a 7-day usage guess, not a live "running" list.
                    text = "Nothing to close right now.",
                    color = KillerColors.TextSecondary,
                    fontSize = KillerType.BodySmall,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
