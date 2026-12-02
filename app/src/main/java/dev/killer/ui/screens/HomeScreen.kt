package dev.killer.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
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
 * Copy from the concept: "{n} apps running", "Tap one to close it. Or close them all at once.",
 * sticky "Close All • {n}", empty state "All quiet."
 */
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
    selectedOther: Set<String>,
    onToggleOther: (String) -> Unit,
    onSelectOther: () -> Unit,
    onClearOther: () -> Unit,
    onCloseSelected: () -> Unit,
    onRefresh: () -> Unit,
    runningCount: Int,
    closableCount: Int,
    loading: Boolean,
    tab: AppTab,
    onTab: (AppTab) -> Unit,
    onCloseOne: (HomeApp) -> Unit,
    onCloseAll: () -> Unit,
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

        Column(modifier = Modifier.padding(horizontal = KillerDimens.PagePadding)) {
            Spacer(Modifier.height(3.dp))
            // Header keeps the concept's exact chrome: logo + wordmark + "{n} running".
            KillerHeader(trailingPill = "$runningCount running", markSize = 32, wordmarkSize = 19)

            Spacer(Modifier.height(24.dp))

            Text(
                text = if (tab == AppTab.Running) "$runningCount apps running" else if (tab == AppTab.Other) "Other apps" else "Core apps",
                color = KillerColors.TextPrimary,
                fontSize = KillerType.HeadlineLarge,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = KillerType.TightTracking.sp,
                lineHeight = 32.sp,
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Tap one to close it. Or close them all at once.",
                color = KillerColors.TextSecondary,
                fontSize = KillerType.Body,
            )

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTab.entries.forEach { option ->
                    val interaction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    Text(
                        text = option.name,
                        color = if (tab == option) KillerColors.TextPrimary else KillerColors.TextSecondary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp))
                            .background(if (tab == option) KillerColors.Accent else KillerColors.Surface2)
                            .clickableNoRipple(true, interaction) { onTab(option) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = query, onValueChange = onQuery, singleLine = true,
                label = { Text("Search apps or packages") }, modifier = Modifier.fillMaxWidth())
            // One toggle button above the list, on Running and Other alike:
            // it selects all, and the same button deselects all.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (tab == AppTab.Running) {
                    TextButton(onClick = if (selectedRunning.isNotEmpty()) onClearRunning else onSelectRunning) {
                        Text(if (selectedRunning.isNotEmpty()) "Deselect all" else "Select all")
                    }
                }
                if (tab == AppTab.Other) {
                    TextButton(onClick = if (selectedOther.isNotEmpty()) onClearOther else onSelectOther) {
                        Text(if (selectedOther.isNotEmpty()) "Deselect all" else "Select all")
                    }
                }
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }

            // Slice 13: fast-close card, above the list on every tab. It
            // never gates closing — it only turns the fast path on or off.
            Spacer(Modifier.height(12.dp))
            ShizukuHomeCard(status = shizukuStatus, onEnableShizuku = onEnableShizuku)
            Spacer(Modifier.height(12.dp))
        }

        // The list settles gently: cards fade + slide out, never just vanish.
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (loading) {
                Text("Loading apps…", color = KillerColors.TextSecondary, modifier = Modifier.padding(24.dp))
            } else if (apps.isEmpty() && tab == AppTab.Running && query.isBlank()) {
                EmptyState()
            } else if (apps.isEmpty()) {
                Text("No apps found", color = KillerColors.TextSecondary, modifier = Modifier.padding(24.dp))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = KillerDimens.PagePadding),
                    verticalArrangement = Arrangement.spacedBy(KillerDimens.BetweenCards),
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        // Explicit receiver: LazyItemScope is not a ColumnScope.
                        androidx.compose.animation.AnimatedVisibility(
                            visible = true,
                            enter = fadeIn(tween(KillerMotion.STANDARD_MS)) +
                                slideInVertically(tween(KillerMotion.STANDARD_MS)) { it / 6 },
                            exit = fadeOut(tween(KillerMotion.STANDARD_MS)) +
                                shrinkVertically(tween(KillerMotion.STANDARD_MS)),
                        ) {
                            AppCard(app = app, onClose = { onCloseOne(app) },
                                selected = (tab == AppTab.Running && app.packageName in selectedRunning) ||
                                    (tab == AppTab.Other && app.packageName in selectedOther),
                                onSelect = if (!app.isKept && (tab == AppTab.Running || tab == AppTab.Other)) {
                                    if (tab == AppTab.Running) ({ onToggleRunning(app.packageName) }) else ({ onToggleOther(app.packageName) })
                                } else null)
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }

        // Sticky, never scrolls away.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(KillerColors.Background)
                .padding(horizontal = KillerDimens.PagePadding, vertical = 12.dp),
        ) {
            PrimaryButton(
                label = when (tab) {
                    AppTab.Running -> if (selectedRunning.isNotEmpty()) "Close selected • ${selectedRunning.size}" else "Close All • $closableCount"
                    AppTab.Other -> "Close selected • ${selectedOther.size}"
                    AppTab.Core -> "Close All • $closableCount"
                },
                enabled = !loading && ((tab == AppTab.Running && closableCount > 0) || (tab == AppTab.Other && selectedOther.isNotEmpty())),
                onClick = when (tab) {
                    AppTab.Running -> if (selectedRunning.isNotEmpty()) onCloseSelectedRunning else onCloseAll
                    AppTab.Other -> onCloseSelected
                    AppTab.Core -> onCloseAll
                },
                height = KillerDimens.PrimaryButtonHeight.value.toInt(),
            )
        }
        }
    }
}

@Composable
private fun AppCard(app: HomeApp, onClose: () -> Unit, selected: Boolean, onSelect: (() -> Unit)?) {
    val (cardScale, cardInteraction) = tapScale()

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
        // One big X in a soft circle. No swipe, no long-press, no checkbox.
        val (xScale, xInteraction) = tapScale()
        Box(
            modifier = Modifier
                .size(44.dp)
                .then(xScale)
                .clip(RoundedCornerShape(percent = 50))
                .background(KillerColors.Surface2)
                .clickableNoRipple(enabled = !app.isKept, interaction = xInteraction, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            KillerIcons.Draw(if (app.isKept) KillerIcons.Lock else KillerIcons.X, 20, KillerColors.TextSecondary)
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
                    text = when (status) {
                        ShizukuStatus.Ready -> "Shizuku is on — closing is instant."
                        ShizukuStatus.NeedsPermission -> "Tap Enable — Shizuku asks once, then closing is instant."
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
                    text = "Nothing is running in the background.",
                    color = KillerColors.TextSecondary,
                    fontSize = KillerType.BodySmall,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
