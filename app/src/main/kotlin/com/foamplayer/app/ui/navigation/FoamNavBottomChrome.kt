package com.foamplayer.app.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import com.foamplayer.app.audio.engine.PlaybackState
import com.foamplayer.app.constants.NavigationBarMode
import com.foamplayer.app.data.settings.AppSettings
import com.foamplayer.app.data.settings.PlayerMode
import com.foamplayer.app.ui.components.MiniPlayer
import com.foamplayer.app.ui.components.ToastStack
import com.foamplayer.app.ui.components.TrackCenterRequest
import com.foamplayer.app.ui.components.collectionHeroOverlayLayer
import com.foamplayer.app.ui.screens.player.MiniPlayerSwipeController
import com.foamplayer.app.ui.screens.player.PlayerViewModel
import com.foamplayer.app.ui.screens.player.progress
import com.foamplayer.app.ui.theme.BackgroundAccentTint
import com.foamplayer.app.ui.theme.FoamMotion
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.LocalAccentTintState
import com.foamplayer.app.ui.theme.foamBackdropOutsideContent
import com.foamplayer.app.ui.utils.consumeTaps

/**
 * Bottom chrome of the app: the nav bar (docked, floating or attached), the
 * mini player card and the toast stack. Hidden on onboarding.
 *
 * The scrim behind it is drawn separately by [FoamBottomScrim] in the unscaled
 * root layer, so it stays full-bleed while a modal shrinks the chrome.
 *
 * The host owns the state (expansion, presence fraction, geometry) so both the
 * player and the chrome can react to it; this composable only lays it out.
 */
@Composable
internal fun BoxScope.FoamBottomChrome(
    currentRoute: String?,
    navigationBarMode: NavigationBarMode,
    transition: Transition<Boolean>,
    playerTransitionState: SeekableTransitionState<Boolean>,
    isTransitionAnimated: Boolean,
    navBarExpandFraction: Float,
    playerClosedFraction: () -> Float,
    isBottomChromeLifted: () -> Boolean,
    onToggleNavBarExpand: () -> Unit,
    onNavigate: (String) -> Unit,
    settings: AppSettings,
    hasCurrentTrack: Boolean,
    cardPresenceFraction: () -> Float,
    miniPlayerSwipeController: MiniPlayerSwipeController,
    miniPlayerTopPx: () -> Float?,
    miniPlayerBoxHeight: Dp,
    sharedTransitionScope: SharedTransitionScope,
    playerViewModel: PlayerViewModel,
    onBackgroundTransition: (front: String?, back: String?, fraction: Float) -> Unit,
    onOpenPlayer: () -> Unit,
    trackListTransitionTrackId: Long?,
    centerTrackRequest: TrackCenterRequest?,
    skipMiniPlayerTrackAnimation: Boolean,
    isAnimateSeekBarEnabled: Boolean,
    navBarTransparentWhenPlayerOpen: Boolean,
    toastViewModel: ToastViewModel,
    onNavZoneHeightChange: (Int) -> Unit,
    onMiniPlayerTopChange: (Float) -> Unit,
    onMiniPlayerHeightChange: (Int) -> Unit,
) {
    val livePlaybackState by playerViewModel.playbackState.collectAsState()
    var lastPlayingState by remember { mutableStateOf<PlaybackState?>(null) }
    // Shared by the bar's gestures and the attached card's mirror layer: while a
    // finger presses or drags on the bar the whole bottom chrome shrinks toward the
    // bubble and springs back on release (see NavBarShrinkState). The bar's gestures
    // drive the scale; the card only reads it.
    val navBarShrink = remember { NavBarShrinkState() }
    // Root position of the attached card, for mirroring the shrink pivot (published
    // in root coordinates by the bar's draw phase).
    var cardRootPosition by remember { mutableStateOf(Offset.Zero) }
    SideEffect {
        if (livePlaybackState.currentTrack != null) lastPlayingState = livePlaybackState
    }

    // The mini player fades itself in this case (see MiniPlayer): a fade applied
    // here would double up with the container surface's own fade.
    val miniPlayerFadesItself = isTransitionAnimated &&
            trackListTransitionTrackId == null &&
            centerTrackRequest == null
    // The mini player must enter and exit under the nav bar, whether it fades itself
    // (expanding container) or is faded and slid by the host — and stay under it at
    // rest too, so the card's drop shadow never falls onto the bar. In ATTACHED mode
    // the card sinks into the bar's surface extension, so it stays on top.
    val navAboveMiniPlayer = navigationBarMode != NavigationBarMode.ATTACHED

    // Nav bar + mini player overlay, hidden on onboarding.
    if (currentRoute != Screen.Onboarding.route) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .zIndex(if (navAboveMiniPlayer) 1f else 0f)
                .onSizeChanged { onNavZoneHeightChange(it.height) }
                .collectionHeroOverlayLayer(
                    sharedTransitionScope = sharedTransitionScope,
                    zIndexInOverlay = if (navAboveMiniPlayer) {
                        BottomChromeMiniPlayerOverlayZIndex + 1f
                    } else {
                        BottomChromeNavBarOverlayZIndex
                    },
                    renderInOverlay = isBottomChromeLifted
                )
        ) {
            // Invisible shield over the whole zone, under the bar's interactive
            // content: taps that miss an icon (and the gap + system inset below
            // the bar) stop here instead of reaching the rows scrolling behind.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .consumeTaps()
            )
            when (navigationBarMode) {
                NavigationBarMode.DOCKED -> Box(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                ) {
                    FoamNavigationBar(
                        currentRoute = currentRoute,
                        playerClosedFraction = playerClosedFraction,
                        onNavigate = onNavigate,
                        primaryItems = settings.navBarPrimaryOrder,
                        primaryEnabled = settings.navBarPrimaryEnabled,
                        secondaryItems = settings.navBarSecondaryOrder,
                        secondaryEnabled = settings.navBarSecondaryEnabled,
                        dynamicIcons = settings.dynamicNavIcons,
                        activeVariant = settings.navIconActiveVariant,
                        inactiveVariant = settings.navIconInactiveVariant,
                        connectToMiniPlayer = hasCurrentTrack,
                        expandFraction = navBarExpandFraction,
                        onToggleExpand = onToggleNavBarExpand,
                        bubbleMode = settings.navBarBubbleMode
                    )
                }
                NavigationBarMode.FLOATING -> Box(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                ) {
                    FloatingNavigationBar(
                        currentRoute = currentRoute,
                        onNavigate = onNavigate,
                        primaryItems = settings.navBarPrimaryOrder,
                        primaryEnabled = settings.navBarPrimaryEnabled,
                        secondaryItems = settings.navBarSecondaryOrder,
                        secondaryEnabled = settings.navBarSecondaryEnabled,
                        dynamicIcons = settings.dynamicNavIcons,
                        activeVariant = settings.navIconActiveVariant,
                        inactiveVariant = settings.navIconInactiveVariant,
                        attachedToMiniPlayer = false,
                        connectToMiniPlayer = hasCurrentTrack,
                        playerClosedFraction = playerClosedFraction,
                        transitionAnimated = isTransitionAnimated,
                        navBarTransparentWhenPlayerOpen = navBarTransparentWhenPlayerOpen,
                        expandFraction = navBarExpandFraction,
                        onToggleExpand = onToggleNavBarExpand,
                        bubbleMode = settings.navBarBubbleMode,
                        shrinkState = navBarShrink
                    )
                }
                NavigationBarMode.ATTACHED -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    FloatingNavigationBar(
                        currentRoute = currentRoute,
                        onNavigate = onNavigate,
                        primaryItems = settings.navBarPrimaryOrder,
                        primaryEnabled = settings.navBarPrimaryEnabled,
                        secondaryItems = settings.navBarSecondaryOrder,
                        secondaryEnabled = settings.navBarSecondaryEnabled,
                        dynamicIcons = settings.dynamicNavIcons,
                        activeVariant = settings.navIconActiveVariant,
                        inactiveVariant = settings.navIconInactiveVariant,
                        attachedToMiniPlayer = true,
                        connectToMiniPlayer = hasCurrentTrack,
                        miniPlayerTopPx = miniPlayerTopPx,
                        playerClosedFraction = playerClosedFraction,
                        cardPresenceFraction = cardPresenceFraction,
                        navBarTransparentWhenPlayerOpen = navBarTransparentWhenPlayerOpen,
                        expandFraction = navBarExpandFraction,
                        onToggleExpand = onToggleNavBarExpand,
                        bubbleMode = settings.navBarBubbleMode,
                        shrinkState = navBarShrink
                    )
                }
            }
        }
    }

    val miniPlayerBottomPadding = NavBarDimens.miniPlayerBottomPadding(
        mode = navigationBarMode,
        expandFraction = navBarExpandFraction
    )
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = miniPlayerBottomPadding)
            .collectionHeroOverlayLayer(
                sharedTransitionScope = sharedTransitionScope,
                zIndexInOverlay = BottomChromeMiniPlayerOverlayZIndex,
                renderInOverlay = isBottomChromeLifted
            )
    ) {
        transition.AnimatedVisibility(
            visible = { isFull -> !isFull },
            enter = when {
                !isTransitionAnimated || miniPlayerFadesItself -> EnterTransition.None
                // The artwork is morphing into a collection row instead of
                // the mini player: fade + slide up from the bottom.
                trackListTransitionTrackId != null ->
                    fadeIn(FoamMotion.Spec.sharedElementFlight) +
                            slideInVertically(
                                tween(
                                    FoamMotion.Duration.FLIGHT,
                                    easing = FoamMotion.Easings.STANDARD
                                )
                            ) { it / 2 }
                else -> fadeIn()
            },
            exit = if (isTransitionAnimated && !miniPlayerFadesItself) fadeOut() else ExitTransition.None
        ) {
            val miniPlayerVisibilityScope = this
            if (currentRoute != Screen.Onboarding.route &&
                (hasCurrentTrack || cardPresenceFraction() > 0f)
            ) {
                MiniPlayer(
                    playbackStateFlow = playerViewModel.playbackState,
                    positionMsFlow = playerViewModel.positionMs,
                    onPlayPauseClick = {
                        val state = playerViewModel.playbackState.value
                        if (state.isPlaying) playerViewModel.pause() else playerViewModel.play()
                    },
                    onSeek = { progress ->
                        playerViewModel.seekTo(
                            (progress * playerViewModel.playbackState.value.durationMs).toLong()
                        )
                    },
                    onSkipToTrack = { index, forward ->
                        playerViewModel.skipToIndex(index, forward)
                    },
                    onColorChange = { color ->
                        playerViewModel.setDynamicAccentColor(color)
                    },
                    onBackgroundTransition = onBackgroundTransition,
                    onClick = onOpenPlayer,
                    sharedTransitionScope = sharedTransitionScope,
                    animatedVisibilityScope = miniPlayerVisibilityScope,
                    // Untagged while a row is the flight endpoint or a press
                    // preload is pending (a rest-state pairing would pin the
                    // shared elements and break pager swipes).
                    useSharedElements = trackListTransitionTrackId == null &&
                            centerTrackRequest == null,
                    sharedArtFlightAlpha = {
                        if (settings.playerMode != PlayerMode.NORMAL) {
                            1f - playerTransitionState.progress()
                        } else {
                            1f
                        }
                    },
                    isImmersiveEnabled = settings.playerMode == PlayerMode.IMMERSIVE,
                    isAnimateSeekBarEnabled = isAnimateSeekBarEnabled,
                    isAutomaticColorEnabled = settings.automaticColorEnabled,
                    marqueeMode = settings.marqueeMode,
                    skipTrackChangeAnimation = skipMiniPlayerTrackAnimation,
                    showContainer = navigationBarMode != NavigationBarMode.ATTACHED,
                    isAttachedToNavBar = navigationBarMode == NavigationBarMode.ATTACHED,
                    fallbackPlaybackState = lastPlayingState,
                    modifier = Modifier
                        .onGloballyPositioned { cardRootPosition = it.positionInRoot() }
                        .graphicsLayer {
                            val presence = cardPresenceFraction()
                            alpha = presence
                            translationY = (1f - presence) * (miniPlayerBoxHeight / 2).toPx()
                            // In attached mode the chrome shrinks as one surface: the card
                            // mirrors the bar's shrink (scale + pivot) so its edges follow
                            // the bar's (see NavBarShrinkState). Read inside the block, so
                            // press frames are draw-only (see pressShrink).
                            if (navigationBarMode == NavigationBarMode.ATTACHED) {
                                val scale = navBarShrink.scale.value
                                if (scale != 1f) {
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(
                                        pivotFractionX = (navBarShrink.pivotX - cardRootPosition.x) /
                                                size.width.coerceAtLeast(1f),
                                        pivotFractionY = (navBarShrink.pivotY - cardRootPosition.y) /
                                                size.height.coerceAtLeast(1f)
                                    )
                                }
                            }
                        }
                        .onGloballyPositioned { onMiniPlayerTopChange(it.positionInRoot().y) }
                        .onSizeChanged { onMiniPlayerHeightChange(it.height) }
                        .draggable(
                            state = rememberDraggableState { delta -> miniPlayerSwipeController.onDrag(delta) },
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity -> miniPlayerSwipeController.onDragStopped(velocity) }
                        )
                )
            }
        }
    }

    // In-app toast notifications, above the mini player.
    ToastStack(
        toasts = toastViewModel.toastCenter.toasts,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = miniPlayerBottomPadding + miniPlayerBoxHeight + ToastsAboveMiniPlayerGap)
    )
}

/**
 * Bottom fade behind the nav bar and mini player. Drawn inside the shared
 * transition's scale layer, so it fades with the screen content when a modal
 * shrink or the full player's open/close transform is applied.
 */
@Composable
internal fun BoxScope.FoamBottomScrim(
    currentRoute: String?,
    bottomBarClearance: Dp
) {
    if (currentRoute == Screen.Onboarding.route) return
    // Scrim base color read in composition; the live accent tint is resolved
    // inside the draw lambda so accent frames stay draw-only (see
    // [AccentTintState]).
    val scrimBaseColor = FoamTheme.colors.background
    val accentTint = LocalAccentTintState.current
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(bottomBarClearance)
            .drawBehind {
                val scrim = accentTint.resolve(scrimBaseColor, BackgroundAccentTint)
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to scrim.copy(alpha = 0f),
                        1f to scrim.copy(alpha = BottomChromeScrimMaxAlpha)
                    )
                )
            }
    )
}

/**
 * Unscaled copy of the bottom fade, visible only where the shrunk screen
 * content (see [foamBackdropOutsideContent]) no longer covers the screen, so
 * the fade stays full-bleed at the bottom edge while a modal is open. Apply to
 * the SharedTransitionLayout's modifier before `foamBackdropScale()`.
 */
@Composable
internal fun Modifier.foamBottomScrimOutsideShrunk(
    currentRoute: String?,
    bottomBarClearance: Dp,
    enabled: Boolean
): Modifier {
    if (!enabled || currentRoute == Screen.Onboarding.route) return this
    val scrimBaseColor = FoamTheme.colors.background
    val accentTint = LocalAccentTintState.current
    return foamBackdropOutsideContent {
        val scrim = accentTint.resolve(scrimBaseColor, BackgroundAccentTint)
        val clearancePx = bottomBarClearance.toPx()
        val top = size.height - clearancePx
        drawRect(
            brush = Brush.verticalGradient(
                0f to scrim.copy(alpha = 0f),
                1f to scrim.copy(alpha = BottomChromeScrimMaxAlpha),
                startY = top,
                endY = size.height
            ),
            topLeft = androidx.compose.ui.geometry.Offset(0f, top),
            size = androidx.compose.ui.geometry.Size(size.width, clearancePx)
        )
    }
}