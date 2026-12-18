package com.foamplayer.app.ui.screens.queue

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseOutQuint
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.foamplayer.app.data.mix.Mix
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamMotion
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.foamSurface

/**
 * The mix picker's anchor: the queue header's clicked title container's center,
 * in the window's root coordinates, so the dialog can scale in from it.
 */
internal data class QueueMixModalRequest(
    val anchorCenter: Offset,
)

/** Scrim behind the dialog, drawn by us — same reasoning as the mode pickers' scrim. */
private val QueueMixModalScrim = Color.Black.copy(alpha = 0.5f)

/** The rows' ripple is bounded to this rounded rectangle instead of the card's edges. */
private val QueueMixModalRippleShape = RoundedCornerShape(FoamDimens.buttonRounding)

/** Fixed resting size of the dialog card, matching the mode pickers'. */
private val QueueMixModalWidth = 300.dp
private val QueueMixModalRowHeight = 48.dp

/**
 * Max fraction of the window the card may occupy before it stops growing and
 * scrolls instead (the pivot math uses the same cap, so it stays exact).
 */
private const val QueueMixModalMaxHeightFraction = 0.7f

/**
 * The resting height of the card: every mix row plus the card's vertical padding.
 */
private fun queueMixModalCardHeight(rowCount: Int): Dp =
    QueueMixModalRowHeight * rowCount + FoamDimens.spacingSmall * 2

/**
 * The queue header's mix picker, on the mode pickers' anchored-[Dialog] pattern
 * (see [QueueModeModalOverlay]): a small centered dialog listing every preset
 * and custom mix, the active one ringed with an accent check. The dialog window
 * is full-screen (edge-to-edge, like the activity), so the anchor maps 1:1 and
 * the card grows out of the clicked title container; dismissing shrinks it back
 * into the same container.
 *
 * Picking a mix selects it for the auxiliary queue; the engine regenerates the
 * suggestions from the new mix right away (see AudioEngine.observeListenedThreshold's
 * mixChanged branch).
 */
@Composable
internal fun QueueMixModalOverlay(
    request: QueueMixModalRequest?,
    mixes: List<Mix>,
    selectedId: String,
    rootSize: IntSize,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // The request/mixes/selection shown while animating out: the state nulls
    // immediately on dismiss, the dialog must keep rendering the same content and
    // shrink back toward the same container until it's fully gone.
    val shownRequest = remember { mutableStateOf(request) }
    val shownMixes = remember { mutableStateOf(mixes) }
    val shownSelectedId = remember { mutableStateOf(selectedId) }
    if (request != null) {
        shownRequest.value = request
        shownMixes.value = mixes
        shownSelectedId.value = selectedId
    }
    val shown = shownRequest.value ?: return

    // Initial false ON PURPOSE: an AnimatedVisibility first-composed with its target
    // already visible skips the enter animation entirely (initial state == target
    // state). Starting the state at false forces the enter transition to run on the
    // dialog's first composition, and keeps the dialog composed while the exit plays
    // out (the same choreography the mode pickers use).
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = request != null
    if (!transitionState.currentState && !transitionState.targetState) return

    // The resting card's height counts toward the scale-in pivot so it stays exact;
    // capped at a fraction of the window, where the card scrolls instead of growing.
    val cardHeight = with(LocalDensity.current) {
        val contentHeight = queueMixModalCardHeight(shownMixes.value.size)
        val maxHeight = (rootSize.height * QueueMixModalMaxHeightFraction).toDp()
        if (contentHeight > maxHeight) maxHeight else contentHeight
    }
    val transformOrigin = mixModalTransformOrigin(
        anchorCenter = shown.anchorCenter,
        rootSize = rootSize,
        cardHeight = cardHeight
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            // Full-screen window: its coordinate space is the activity root's, so the
            // anchor (container center in the activity root) maps 1:1 and the card
            // centers on the actual screen. The platform's outside-tap dismissal is
            // dead on a full-screen window, so the host Box below dismisses on tap.
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // The platform window dim holds at full strength while the card's exit plays
        // and only vanishes with the dialog itself — zeroed out and replaced by our
        // own scrim below, which fades in and out together with the card.
        val dialogView = LocalView.current
        SideEffect {
            (dialogView.parent as? DialogWindowProvider)?.window?.let { window ->
                window.setDimAmount(0f)
                window.setWindowAnimations(0)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            // Scrim: shares the card's transition state, so the darkening fades in
            // and out together with the card instead of outliving its exit.
            AnimatedVisibility(
                visibleState = transitionState,
                enter = fadeIn(tween(FoamMotion.Duration.STANDARD)),
                // Front-loaded: drops fast at the start, in step with the card.
                exit = fadeOut(tween(FoamMotion.Duration.SWIFT, easing = FoamMotion.Easings.EXIT)),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize().background(QueueMixModalScrim))
            }

            AnimatedVisibility(
                visibleState = transitionState,
                enter = scaleIn(
                    initialScale = 0f,
                    transformOrigin = transformOrigin,
                    animationSpec = tween(
                        FoamMotion.Duration.STANDARD,
                        easing = FoamMotion.Easings.DECELERATE
                    )
                ) + fadeIn(tween(FoamMotion.Duration.STANDARD)),
                exit = scaleOut(
                    targetScale = 0f,
                    transformOrigin = transformOrigin,
                    animationSpec = tween(
                        FoamMotion.Duration.SWIFT,
                        easing = FoamMotion.Easings.EXIT
                    )
                ) + fadeOut(tween(FoamMotion.Duration.SWIFT, easing = EaseOutQuint))
            ) {
                QueueMixModalCard(
                    mixes = shownMixes.value,
                    selectedId = shownSelectedId.value,
                    maxHeight = cardHeight,
                    onSelect = onSelect,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

/**
 * The dialog card: flat surface, one label row per mix, the active one ringed
 * with an accent check. Each row's ripple is clipped to a rounded rectangle
 * inset from the card's edges. Tapping a row applies it (a no-op for the
 * current mix) and closes.
 */
@Composable
private fun QueueMixModalCard(
    mixes: List<Mix>,
    selectedId: String,
    maxHeight: Dp,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(QueueMixModalWidth)
            .heightIn(max = maxHeight)
            .clip(RoundedCornerShape(FoamDimens.cornerRadiusMedium))
            .foamSurface()
            .verticalScroll(rememberScrollState())
            .padding(vertical = FoamDimens.spacingSmall)
    ) {
        mixes.forEach { mix ->
            QueueMixModalRow(
                label = mix.nameRes?.let { stringResource(it) } ?: mix.name,
                isSelected = mix.id == selectedId,
                onClick = {
                    onSelect(mix.id)
                    onDismiss()
                }
            )
        }
    }
}

/**
 * One row of the mix picker card: the mix's label, the active mix ringed with
 * an accent check. The ripple is clipped to a rounded rectangle inset from the
 * card's edges.
 */
@Composable
private fun QueueMixModalRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    // The outer padding insets the ripple from the card's edges; the clip
    // bounds it to a rounded rectangle.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(QueueMixModalRowHeight)
            .padding(horizontal = FoamDimens.spacingSmall)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(QueueMixModalRippleShape)
                .clickable(
                    interactionSource = remember(label) { MutableInteractionSource() },
                    indication = ripple(color = FoamTheme.colors.textPrimary),
                    onClick = onClick
                )
                .padding(horizontal = FoamDimens.spacingMedium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                text = label,
                style = FoamTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Normal,
                    color = FoamTheme.colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = FoamTheme.accentColor,
                    modifier = Modifier
                        .padding(start = FoamDimens.spacingSmall)
                        .size(FoamDimens.iconSmall)
                )
            }
        }
    }
}

/**
 * The scale's transform origin: the anchor (title container's center, in the
 * window's root coordinates) expressed as fractions of the resting card's
 * bounds. The dialog window is full-screen, so the card rests centered in the
 * root: its top-left is (rootSize - cardSize) / 2. The fractions run outside
 * 0..1 whenever the container sits outside the card — the usual case — which
 * places the pivot at the container and the card grows out of it.
 */
@Composable
private fun mixModalTransformOrigin(
    anchorCenter: Offset,
    rootSize: IntSize,
    cardHeight: Dp
): TransformOrigin {
    val density = LocalDensity.current
    val cardWidth = with(density) { QueueMixModalWidth.toPx() }
    val cardHeightPx = with(density) { cardHeight.toPx() }
    if (rootSize.width <= 0 || rootSize.height <= 0) {
        return TransformOrigin(0.5f, 0.5f)
    }
    val cardTopLeft = Offset(
        x = (rootSize.width - cardWidth) / 2f,
        y = (rootSize.height - cardHeightPx) / 2f
    )
    return TransformOrigin(
        pivotFractionX = (anchorCenter.x - cardTopLeft.x) / cardWidth,
        pivotFractionY = (anchorCenter.y - cardTopLeft.y) / cardHeightPx
    )
}
