package dev.killer.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 *
 * Slice 16: lock clarity (open vs closed glyph, R18), the Select-all row
 * pinned with the tabs (R17), honest "Select all • N", tap targets ≥ 56dp,
 * proper loading/empty states, built-in list animation, min-height rows,
 * the closing-cost line once, and the Close button fading over the list.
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
    /** Slice 16 (G): a refresh is in flight — the Refresh button says so. */
    refreshing: Boolean,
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
    /** Slice 16 (L): the closing-cost line, shown once until the first run starts. */
    showCostLine: Boolean,
) {
    // Slice 10: the depth canvas — true black + red halo behind the content.
    // Slice 16 (J): the Close button floats over the list on a fade, not a
    // hard black bar — so the list scrolls under it and the bottom padding
    // below keeps the last card clear of the button.
    Box(modifier = Modifier.fillMaxSize().background(KillerColors.Background)) {
        DepthHalo()
        LazyColumn(
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(
                start = KillerDimens.PagePadding,
                end = KillerDimens.PagePadding,
                bottom = if (showCostLine) 148.dp else 100.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(KillerDimens.BetweenCards),
        ) {
            item {
                Column {
                    Spacer(Modifier.height(3.dp))
                    // Header keeps the concept's exact chrome: logo + wordmark + pill.
                    // Slice 16 (F): when Shizuku is on, the pill says so —
                    // it replaces the duplicate count pill.
                    KillerHeader(
                        trailingPill = if (shizukuStatus == ShizukuStatus.Ready) {
                            "⚡ Fast close on"
                        } else {
                            "$runningCount to close"
                        },
                        markSize = 32,
                        wordmarkSize = 19,
                    )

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
                            // Slice 16 (O): the list is apps used recently, not live "running" apps.
                            AppTab.Running -> "Apps you used recently. Tap ✕ to close one, or close them all at once."
                            AppTab.SystemApps -> "System apps that aren't active right now."
                            AppTab.Protected -> "These stay open to keep your phone safe."
                        },
                        color = KillerColors.TextSecondary,
                        fontSize = KillerType.Body,
                    )

                    Spacer(Modifier.height(12.dp))
                }
            }

            // Slice 14 (R15, F4) + Slice 16 (R17): the tabs AND the select
            // row are pinned — the select row never scrolls away. The search
            // and the Shizuku card scroll with the list so it gets the screen.
            stickyHeader {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(KillerColors.Background)
                        .padding(vertical = 4.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppTab.entries.forEach { option ->
                            val interaction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .height(KillerDimens.MinTapTarget)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (tab == option) KillerColors.Accent else KillerColors.Surface2)
                                    .clickableNoRipple(true, interaction) { onTab(option) }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = option.label,
                                    color = if (tab == option) KillerColors.TextPrimary else KillerColors.TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    // Slice 16 (B, R17): one slim pinned row, every control 56dp.
                    // "Select all • N" says exactly how many it will tick —
                    // only bulk-closable apps; system and kept apps have no checkbox.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().height(KillerDimens.MinTapTarget),
                    ) {
                        val (selectScale, selectInteraction) = tapScale()
                        val (refreshScale, refreshInteraction) = tapScale()
                        if (tab == AppTab.Running) {
                            Box(
                                modifier = Modifier
                                    .height(KillerDimens.MinTapTarget)
                                    .then(selectScale)
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickableNoRipple(true, selectInteraction) {
                                        if (selectedRunning.isNotEmpty()) onClearRunning() else onSelectRunning()
                                    }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (selectedRunning.isNotEmpty()) {
                                        "Deselect all • ${selectedRunning.size}"
                                    } else {
                                        "Select all • $closableCount"
                                    },
                                    color = KillerColors.TextPrimary,
                                    fontSize = KillerType.Body,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .height(KillerDimens.MinTapTarget)
                                .then(refreshScale)
                                .clip(RoundedCornerShape(20.dp))
                                .clickableNoRipple(!refreshing, refreshInteraction, onRefresh)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (refreshing) "Refreshing…" else "Refresh",
                                color = KillerColors.TextSecondary,
                                fontSize = KillerType.Body,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            item {
                // Slice 16 (E): rounded 24dp, "Search apps" — never "packages".
                OutlinedTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    label = { Text("Search apps") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Slice 16 (F): when Shizuku is on there is no big card and no
            // "On ✓" button that looks tappable but isn't — the header pill
            // already says "⚡ Fast close on". The card stays for the other
            // two states, where there is something to do.
            if (shizukuStatus != ShizukuStatus.Ready) {
                item {
                    ShizukuHomeCard(status = shizukuStatus, onEnableShizuku = onEnableShizuku)
                }
            }

            // The list settles gently: cards fade + slide out, never just vanish.
            if (loading) {
                item {
                    // Slice 16 (G): a real loading state, not bare text.
                    KillerCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        ) {
                            CircularProgressIndicator(
                                color = KillerColors.Mint,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(Modifier.size(16.dp))
                            Column {
                                Text(
                                    text = "Loading apps…",
                                    color = KillerColors.TextPrimary,
                                    fontSize = KillerType.Body,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "This takes a moment.",
                                    color = KillerColors.TextSecondary,
                                    fontSize = KillerType.BodySmall,
                                )
                            }
                        }
                    }
                }
            } else if (apps.isEmpty() && tab == AppTab.Running && query.isBlank()) {
                item {
                    Box(modifier = Modifier.fillParentMaxHeight(0.6f)) {
                        EmptyState()
                    }
                }
            } else if (apps.isEmpty()) {
                item {
                    // Slice 16 (G): a real empty state, not bare text.
                    KillerCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "No apps found",
                                color = KillerColors.TextPrimary,
                                fontSize = KillerType.Body,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (query.isNotBlank()) {
                                    "Nothing matches “$query”."
                                } else {
                                    "There is nothing here."
                                },
                                color = KillerColors.TextSecondary,
                                fontSize = KillerType.BodySmall,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                // Slice 16 (H): no per-item animation at all. The old
                // AnimatedVisibility wrapper never ran its exit (visible was
                // always true) and replayed its enter on every scroll. The
                // built-in replacement is NOT usable on this BOM: in
                // foundation 1.7.0 (BOM 2024.06.00) `animateItem` is
                // internal and `animateItemPlacement` is gone — a BOM bump
                // would be needed, and that is out of scope for this slice.
                items(apps, key = { it.packageName }) { app ->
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
                item { Spacer(Modifier.height(8.dp)) }
            }
        }

        // Sticky, never scrolls away. Running tab only: the System apps tab
        // has no bulk close (R16) and the Protected tab has nothing to close.
        if (tab == AppTab.Running) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.45f to KillerColors.Background,
                        )
                    )
                    .padding(horizontal = KillerDimens.PagePadding, vertical = 12.dp),
            ) {
                Column {
                    // Slice 16 (L): the cost, in plain words, once — never a nag.
                    if (showCostLine) {
                        Text(
                            text = "Closing an app stops its notifications and messages until you open it again. Alarms can be cancelled too.",
                            color = KillerColors.TextSecondary,
                            fontSize = KillerType.Pill,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        )
                    }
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
    modifier: Modifier = Modifier,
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
        modifier = modifier
            .fillMaxWidth()
            // Slice 16 (I): a MINIMUM height, not fixed 76dp — at the largest
            // font the text wraps instead of clipping.
            .defaultMinSize(minHeight = KillerDimens.AppCardHeight)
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

        // Slice 16 (B): the checkbox is 56dp and sits clearly apart from
        // the X, so a tap never lands on the wrong one.
        if (onSelect != null) {
            androidx.compose.material3.Checkbox(
                checked = selected,
                onCheckedChange = { onSelect() },
                modifier = Modifier.size(KillerDimens.MinTapTarget),
            )
            Spacer(Modifier.size(12.dp))
        }

        if (app.isKept) {
            // Slice 16 (R18): a protected row keeps the CLOSED lock, mint
            // when the user protected it. Tap again to unprotect. A core
            // row's lock is fixed: core apps are never closable.
            Box(
                modifier = Modifier
                    .size(KillerDimens.MinTapTarget)
                    .then(lockScale)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(KillerColors.Surface2)
                    .clickableNoRipple(
                        enabled = app.userProtected,
                        interaction = lockInteraction,
                        onClick = { onToggleKeepSafe(app.packageName) },
                    )
                    .semantics {
                        contentDescription = if (app.userProtected) {
                            "Unprotect ${app.label}"
                        } else {
                            "Protected — ${app.label}"
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                KillerIcons.Draw(
                    KillerIcons.Lock, 20,
                    if (app.userProtected) KillerColors.Mint else KillerColors.TextSecondary,
                )
            }
        } else {
            // Slice 16 (R18): an unprotected row shows an OPEN padlock in
            // grey — it reads as "not protected, tap to protect", never as
            // "already locked".
            Box(
                modifier = Modifier
                    .size(KillerDimens.MinTapTarget)
                    .then(lockScale)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(KillerColors.Surface2)
                    .clickableNoRipple(enabled = true, interaction = lockInteraction, onClick = { onToggleKeepSafe(app.packageName) })
                    .semantics { contentDescription = "Protect ${app.label}" },
                contentAlignment = Alignment.Center,
            ) {
                KillerIcons.Draw(KillerIcons.LockOpen, 20, KillerColors.TextSecondary)
            }

            Spacer(Modifier.size(8.dp))

            // One big X in a soft circle. No swipe, no long-press, no checkbox.
            Box(
                modifier = Modifier
                    .size(KillerDimens.MinTapTarget)
                    .then(xScale)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(KillerColors.Surface2)
                    .clickableNoRipple(enabled = true, interaction = xInteraction, onClick = onClose)
                    .semantics { contentDescription = "Close ${app.label}" },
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
 *
 * Slice 16 (F): this card only renders when Shizuku is NOT ready. When it
 * is ready, the header pill says "⚡ Fast close on" and there is no card
 * at all — no big "On ✓" button that looks tappable but isn't.
 */
@Composable
private fun ShizukuHomeCard(
    status: ShizukuStatus,
    onEnableShizuku: () -> Unit,
) {
    val buttonBackground by animateColorAsState(
        targetValue = if (status == ShizukuStatus.Ready) KillerColors.Mint else KillerColors.ButtonFill,
        animationSpec = tween(KillerMotion.STANDARD_MS),
        label = "shizukuHomeButton",
    )
    val buttonTextColor by animateColorAsState(
        targetValue = if (status == ShizukuStatus.Ready) KillerColors.Background else KillerColors.TextPrimary,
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
                    // Slice 16 (F): NotRunning text and button say the same thing.
                    text = when (status) {
                        ShizukuStatus.Ready -> "Shizuku is on — closing is much faster."
                        ShizukuStatus.NeedsPermission -> "Tap Enable — Shizuku asks once, then closing is much faster."
                        ShizukuStatus.NotRunning -> "Shizuku isn't running — open Shizuku to start it."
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
                    .clickableNoRipple(enabled = status != ShizukuStatus.Ready, interaction = interaction, onClick = onEnableShizuku)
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
