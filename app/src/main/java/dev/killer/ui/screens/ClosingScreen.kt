package dev.killer.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.killer.engine.DoneState
import dev.killer.engine.doneStateOf
import dev.killer.engine.doneTitleOf
import dev.killer.engine.pluralize
import dev.killer.ui.ClosingPhase
import dev.killer.ui.components.DepthHalo
import dev.killer.ui.components.KillerDialog
import dev.killer.ui.components.OutlineButton
import dev.killer.ui.components.PrimaryButton
import dev.killer.ui.icons.KillerIcons
import dev.killer.ui.overlay.overlayPositionText
import dev.killer.ui.theme.KillerColors
import dev.killer.ui.theme.KillerDimens
import dev.killer.ui.theme.KillerMotion
import dev.killer.ui.theme.KillerType

/**
 * Screen 3 — Closing. A full-screen moment, never a toast.
 * 220dp ring, 48sp percentage, the app being closed right now, a seek line
 * for the queue (Slice 7 — the dots are gone), Cancel while running;
 * Done state with mint ring + check.
 */
@Composable
fun ClosingScreen(
    phase: ClosingPhase,
    currentLabel: String,
    index: Int,
    total: Int,
    progress: Float,
    closedCount: Int,
    keptSafeCount: Int,
    skippedCount: Int,
    skippedDetails: List<String>,
    /** Slice 14 (R14): on the fast path no Settings screens appear, so the running line says so. */
    fastPath: Boolean,
    onCancel: () -> Unit,
    onBackHome: () -> Unit,
) {
    val done = phase == ClosingPhase.Done
    // Slice 14 (R13): the Done screen reports only verified states — all
    // closed is mint "Done.", partial is amber "Closed X of Y", none is
    // "Couldn't close them". The ring and the centre icon follow the state.
    val doneState = doneStateOf(closedCount, total)
    // Slice 20: the Done title lives in one place (doneTitleOf) — the screen
    // and the summary can never drift apart again.
    val doneTitle = doneTitleOf(closedCount, total)
    val doneColor = when (doneState) {
        DoneState.All -> KillerColors.Mint
        DoneState.Partial -> KillerColors.Amber
        DoneState.None -> KillerColors.Accent
    }
    var showDetails by remember { mutableStateOf(false) }
    if (showDetails) {
        // Slice 16 (D): the app's own dialog — big Done button, plain reasons.
        KillerDialog(
            onDismissRequest = { showDetails = false },
            title = "Not closed",
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                skippedDetails.forEach {
                    Text(it, color = KillerColors.TextSecondary, fontSize = KillerType.Body)
                }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(label = "Done", onClick = { showDetails = false })
        }
    }

    // The ring eases; it never jumps.
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = KillerMotion.STANDARD_MS),
        label = "ringProgress",
    )

    // Slice 10: the depth canvas — true black + red halo behind the content.
    // Slice 16 (I): the screen scrolls — at the largest font nothing clips.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KillerColors.Background),
    ) {
        DepthHalo()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = KillerDimens.PagePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        Spacer(Modifier.height(32.dp))

        Text(
            text = if (done) "Finished" else "Closing apps",
            color = KillerColors.TextSecondary,
            fontSize = KillerType.Pill,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
        )

        Spacer(Modifier.height(32.dp))

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(KillerDimens.RingSize)) {
            ProgressRing(progress = if (done) 1f else animated, ringColor = if (done) doneColor else KillerColors.Accent)

            if (done) {
                // Explicit receiver: this Box is not a ColumnScope — the
                // fully-qualified call is load-bearing (Slice 20: the plain
                // name does NOT compile here), not a style choice.
                androidx.compose.animation.AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(tween(KillerMotion.STANDARD_MS)) +
                        scaleIn(tween(KillerMotion.STANDARD_MS), initialScale = 0.96f),
                ) {
                    // Slice 14 (R13): a check only when something actually
                    // closed — "Couldn't close them" never wears a mint check.
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(doneColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        KillerIcons.Draw(
                            if (closedCount > 0) KillerIcons.Check else KillerIcons.X,
                            36,
                            doneColor,
                        )
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${(animated * 100).toInt()}%",
                        color = KillerColors.TextPrimary,
                        fontSize = KillerType.ClosingPercent,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = KillerType.TightTracking.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Closing…",
                        color = KillerColors.TextSecondary,
                        fontSize = KillerType.Pill,
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = if (done) doneTitle else "Closing $currentLabel…",
            color = if (done) doneColor else KillerColors.TextPrimary,
            fontSize = KillerType.Headline,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = KillerType.TightTracking.sp,
            textAlign = TextAlign.Center,
            lineHeight = 31.sp,
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = if (done) {
                // Slice 14 (R13): "1 app closed", never "1 apps closed".
                "${pluralize(closedCount, "app")} closed • $keptSafeCount kept safe" +
                    if (skippedCount > 0) " • ${pluralize(skippedCount, "app")} not closed" else ""
            } else if (fastPath) {
                // Slice 14 (R14): on the fast path no Settings screens appear at all.
                "Closing fast with Shizuku — no Settings screens."
            } else {
                "Settings screens appear while apps are closed."
            },
            color = KillerColors.TextSecondary,
            fontSize = KillerType.Body,
            textAlign = TextAlign.Center,
        )

        if (done && skippedDetails.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            // Slice 16 (B): a real button, not a small text tap.
            OutlineButton(label = "See details", onClick = { showDetails = true })
        }
        Spacer(Modifier.height(20.dp))

        if (!done) {
            Text(
                text = overlayPositionText(index, total),
                color = KillerColors.TextSecondary,
                fontSize = KillerType.Pill,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
        }

        SeekLine(progress = if (done) 1f else animated, done = done)

        // Slice 16 (I): no weight spacer inside a scrolling column — it
        // collapses to zero there. A fixed gap keeps the layout honest.
        Spacer(Modifier.height(24.dp))

        if (!done) {
            OutlineButton(label = "Cancel", onClick = onCancel)
        } else {
            PrimaryButton(label = "Back to Home", onClick = onBackHome)
        }

        Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ProgressRing(progress: Float, ringColor: Color) {
    Canvas(modifier = Modifier.size(KillerDimens.RingSize)) {
        val stroke = 14.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)

        // Track
        drawArc(
            color = KillerColors.Surface2,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke),
        )
        // Progress — starts at 12 o'clock because of the −90° rotation.
        drawArc(
            color = ringColor,
            startAngle = -90f,
            sweepAngle = 360f * progress,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/**
 * Seek line (Slice 7 — replaces the dots): a full-width track with a fill
 * proportional to the ring progress, like a video seek bar. Accent while
 * closing, mint when finished. Same geometry as the overlay's seek line.
 */
@Composable
private fun SeekLine(progress: Float, done: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(KillerColors.Surface2),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(8.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(if (done) KillerColors.Mint else KillerColors.Accent),
        )
    }
}
