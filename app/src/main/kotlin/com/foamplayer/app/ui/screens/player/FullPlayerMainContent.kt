package com.foamplayer.app.ui.screens.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.imageLoader
import com.foamplayer.app.R
import com.foamplayer.app.data.db.entities.TrackEntity
import com.foamplayer.app.data.settings.MarqueeMode
import com.foamplayer.app.data.settings.PlayerPagerEffect
import com.foamplayer.app.data.settings.SeekBarStyle
import androidx.compose.ui.util.lerp
import com.foamplayer.app.ui.components.CrossfadingPlayPauseIcon
import com.foamplayer.app.ui.components.NoAlbumArtPlaceholder
import com.foamplayer.app.ui.components.PlayerFlightHighlightPadding
import com.foamplayer.app.ui.components.PreviousAction
import com.foamplayer.app.ui.components.fullResAlbumArtRequest
import com.foamplayer.app.ui.components.playerFlightHighlightSource
import com.foamplayer.app.ui.components.SeekBarProgressState
import com.foamplayer.app.ui.components.TrackScoreBurstOverlay
import com.foamplayer.app.ui.components.TrackScoreBurstSpec
import com.foamplayer.app.ui.components.TrackScoreHeart
import com.foamplayer.app.ui.components.FoamSlider
import com.foamplayer.app.ui.components.WaveformSeekBar
import com.foamplayer.app.ui.components.onSeekBarReleased
import com.foamplayer.app.ui.modals.LocalTrackFoamModalState
import com.foamplayer.app.ui.components.MarqueeText
import com.foamplayer.app.ui.components.MarqueeTextState
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamMotion
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.utils.TimeUtils
import com.foamplayer.app.ui.utils.WaveformState
import com.foamplayer.app.ui.utils.pressShrink
import com.foamplayer.app.ui.utils.rememberPausedArtScale
import com.foamplayer.app.ui.utils.rememberWaveform
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectTapGestures

/**
 * Double-tap score burst state for the full player: one live [TrackScoreBurstSpec]
 * (null = idle) plus the resting score icon's center, reported by TrackScoreHeart.
 * Owned by FullPlayerScreen so the overlay can render above the hero pager.
 */
internal class TrackScoreBurstState {
    var spec by mutableStateOf<TrackScoreBurstSpec?>(null)

    /** Root-space center of the resting score icon; reported by TrackScoreHeart. */
    var scoreIconCenter by mutableStateOf(Offset.Zero)
}

/** Layer 1 content: handle, hi-res badge, the track hero pager, playback controls, subview shortcuts. */
@Composable
internal fun SharedTransitionScope.MainPlayerContent(
    track: TrackEntity,
    // Narrow projections of PlaybackState (see FullPlayerScreen): passing only what this
    // subtree renders instead of the whole state object lets play/pause flips, duration
    // ticks and audio-output changes skip the entire pager/controls tree.
    queue: List<TrackEntity>,
    queueIndex: Int,
    queueEntryIds: List<Long>,
    isPlaying: () -> Boolean,
    isLoading: () -> Boolean,
    isPlaybackActive: () -> Boolean,
    durationMs: Long,
    pagerState: PagerState,
    density: Density,
    screenWidthDp: Dp,
    // Draw-phase read (lambda): the placeholder color follows the live accent, which
    // changes every frame of a hero pager swipe -- consuming it inside the pages'
    // drawBehind keeps accent frames redraw-only (see FullPlayerScreen).
    placeholderColor: () -> Color,
    immersive: Boolean,
    vinyl: Boolean,
    // Whether the app's navbar mode is ATTACHED: gates the artwork's rounding
    // shrink, forwarded to TrackHeroPager (see MiniPlayer's art layer).
    isAttachedToNavBar: Boolean = false,
    pagerEffect: PlayerPagerEffect,
    pagerFlingTarget: MutableState<Int?>,
    outerVisibilityScope: AnimatedVisibilityScope,
    headerVisibilityScope: AnimatedVisibilityScope,
    viewModel: PlayerViewModel,
    playerTransitionState: SeekableTransitionState<Boolean>,
    upTransitionState: SeekableTransitionState<Boolean>,
    seekBarProgress: SeekBarProgressState,
    isAnimateSeekBarEnabled: Boolean,
    seekBarStyle: SeekBarStyle,
    audioInfoText: String?,
    onAudioInfoClick: () -> Unit,
    // The waveform envelope morph (waveform seek bar only, both null otherwise): the
    // track the bars are anchored on when it is NOT the playing one (pinned at trigger
    // time, carried across re-aims), and the track being changed to -- both resolved by
    // FullPlayerScreen through the process-wide WaveformCache, with the 0f..1f blend
    // driver (the pager's swipe fraction while the finger is down, the swap tween's
    // blend otherwise) as a draw-phase read.
    morphFromWaveform: WaveformState?,
    morphTargetWaveform: WaveformState?,
    envelopeMorphProgress: () -> Float,
    marqueeMode: MarqueeMode,
    scoreOverrides: Map<Long, Int>,
    onSetScore: (Long, Int) -> Unit,
    onDoubleTapped: (TrackEntity) -> Unit,
    onOpenAlbum: (TrackEntity) -> Unit,
    onOpenArtist: (TrackEntity) -> Unit,
    flightGeometry: PlayerFlightGeometryState? = null,
    /** Reports a transport-button skip (true = previous) so a repeat-all wrap animates in the right direction. */
    onSkipIntent: (backward: Boolean) -> Unit = {},
    /** Double-tap score burst state (null = idle) + its dispatcher, passed down from FullPlayerScreen. */
    burstState: TrackScoreBurstState? = null,
    /** Root-space Y of the lyrics / play on / queue row's top, reported by PlayerBottomControls. */
    selectorTopRoot: MutableFloatState? = null
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(top = PlayerDimens.screenPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(FoamDimens.spacingStandard))

        // Shared drag preview of the seek bar: mirrored by [PlaybackProgressSlider] while
        // the finger is down, read by [TonearmOverlay] so the arm follows a seek drag in
        // realtime instead of only on release.
        val seekDragPreview = remember { mutableStateOf<Float?>(null) }

        TrackHeroPager(
            track = track,
            queue = queue,
            queueIndex = queueIndex,
            queueEntryIds = queueEntryIds,
            isPlaying = isPlaying,
            isPlaybackActive = isPlaybackActive,
            pagerState = pagerState,
            density = density,
            screenWidthDp = screenWidthDp,
            placeholderColor = placeholderColor,
            immersive = immersive,
            vinyl = vinyl,
            isAttachedToNavBar = isAttachedToNavBar,
            pagerEffect = pagerEffect,
            pagerFlingTarget = pagerFlingTarget,
            outerVisibilityScope = outerVisibilityScope,
            headerVisibilityScope = headerVisibilityScope,
            playerTransitionState = playerTransitionState,
            upTransitionState = upTransitionState,
            seekBarProgress = seekBarProgress,
            seekDragPreview = seekDragPreview,
            scoreOverrides = scoreOverrides,
            onSetScore = onSetScore,
            viewModel = viewModel,
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
            marqueeMode = marqueeMode,
            flightGeometry = flightGeometry,
            burstState = burstState,
            onDoubleTapped = onDoubleTapped
        )

        Spacer(modifier = Modifier.weight(1f))

        // The neighbors a Next/Previous press swaps the waveform's envelope toward;
        // null when the style isn't waveform or the queue edge is reached.
        val isWaveformSeek = seekBarStyle == SeekBarStyle.WAVEFORM

        PlaybackControls(
            track = track,
            isPlaying = isPlaying,
            isLoading = isLoading,
            durationMs = durationMs,
            outerVisibilityScope = outerVisibilityScope,
            seekBarProgress = seekBarProgress,
            dragValueState = seekDragPreview,
            isAnimateSeekBarEnabled = isAnimateSeekBarEnabled,
            seekBarStyle = seekBarStyle,
            audioInfoText = audioInfoText,
            onAudioInfoClick = onAudioInfoClick,
            morphFromWaveform = morphFromWaveform,
            morphTargetWaveform = morphTargetWaveform,
            envelopeMorphProgress = envelopeMorphProgress,
            selectorTopRoot = selectorTopRoot,
            onSeek = { positionMs -> viewModel.seekTo(positionMs) },
            onPrevious = {
                when (
                    seekBarProgress.onPreviousPressed(
                        animated = isAnimateSeekBarEnabled,
                        positionMs = viewModel.positionMs.value,
                        morphTargetPage = if (isWaveformSeek) (queueIndex - 1).takeIf { it >= 0 } else null,
                        fromBlend = envelopeMorphProgress(),
                        fromPageIndex = queueIndex
                    )
                ) {
                    PreviousAction.RESTART_CURRENT -> viewModel.seekTo(0L)
                    PreviousAction.SKIP_TO_PREVIOUS -> {
                        onSkipIntent(true)
                        viewModel.previous()
                    }
                }
            },
            onPlayPause = { if (isPlaying()) viewModel.pause() else viewModel.play() },
            onNext = {
                seekBarProgress.onNextPressed(
                    animated = isAnimateSeekBarEnabled,
                    morphTargetPage = if (isWaveformSeek) (queueIndex + 1).takeIf { it < queue.size } else null,
                    fromBlend = envelopeMorphProgress(),
                    fromPageIndex = queueIndex
                )
                onSkipIntent(false)
                viewModel.next()
            }
        )

        Spacer(modifier = Modifier.height(PlayerDimens.controlsBottomSpacer))
    }
}

/**
 * Double-tap on a pager page's cover. Lives on the PAGE (a descendant of the pager), never on
 * the hero overlay above it, so the pager keeps receiving horizontal drags. Only the
 * interactive page reacts: hidden neighbours must not take taps aimed at the settled page.
 */
private fun Modifier.coverDoubleTap(
    enabled: Boolean,
    key: Any?,
    onDoubleTap: () -> Unit
): Modifier = if (!enabled) {
    this
} else {
    pointerInput(key) { detectTapGestures(onDoubleTap = { onDoubleTap() }) }
}

/** Title + artist/album marquee state of one queue entry. */
private class EntryMarqueeStates {
    val title = MarqueeTextState()
    val subtitle = MarqueeTextState()
}

/**
 * Renders the album art + title/artist for the current queue, and drives the transition
 * between them and the mini player / subview header when swiping.
 */
@Composable
internal fun SharedTransitionScope.TrackHeroPager(
    track: TrackEntity,
    queue: List<TrackEntity>,
    queueIndex: Int,
    queueEntryIds: List<Long>,
    isPlaying: () -> Boolean,
    isPlaybackActive: () -> Boolean,
    pagerState: PagerState,
    density: Density,
    screenWidthDp: Dp,
    // Draw-phase read (lambda): the placeholder color follows the live accent, which
    // changes every frame of a hero pager swipe -- consuming it inside the pages'
    // drawBehind keeps accent frames redraw-only (see FullPlayerScreen).
    placeholderColor: () -> Color,
    immersive: Boolean,
    vinyl: Boolean,
    // Whether the app's navbar mode is ATTACHED: gates the artwork's rounding
    // shrink (the mini art's rest look), which the hero departs from on open
    // and settles back into on close (see MiniPlayer's art layer).
    isAttachedToNavBar: Boolean = false,
    pagerEffect: PlayerPagerEffect,
    pagerFlingTarget: MutableState<Int?>,
    outerVisibilityScope: AnimatedVisibilityScope,
    headerVisibilityScope: AnimatedVisibilityScope,
    playerTransitionState: SeekableTransitionState<Boolean>,
    upTransitionState: SeekableTransitionState<Boolean>,
    seekBarProgress: SeekBarProgressState,
    // Shared drag preview of the seek bar: set by [PlaybackProgressSlider] while the
    // finger is down (null at rest), read by [TonearmOverlay] so the arm follows a
    // seek drag in realtime.
    seekDragPreview: MutableState<Float?>,
    scoreOverrides: Map<Long, Int>,
    onSetScore: (Long, Int) -> Unit,
    viewModel: PlayerViewModel,
    onOpenAlbum: (TrackEntity) -> Unit,
    onOpenArtist: (TrackEntity) -> Unit,
    marqueeMode: MarqueeMode,
    flightGeometry: PlayerFlightGeometryState? = null,
    burstState: TrackScoreBurstState? = null,
    onDoubleTapped: (TrackEntity) -> Unit = {}
) {
    val anchorPage = queueIndex.coerceAtLeast(0)
    // Live-read: pointerInput holds its handler across recompositions, so the
    // dispatcher must be read through a state or a post-score-change double-tap
    // would fire a stale closure and fly the wrong icon.
    val latestOnDoubleTapped by rememberUpdatedState(onDoubleTapped)


    // Marquee scroll state per queue ENTRY, shared by the pager page and the hero overlay
    // showing that entry: the page drives it (it is composed for as long as the entry is
    // on screen, swiping or not), the hero only renders it. When a swipe commits and the
    // hero re-anchors on the incoming entry, it therefore continues from the exact scroll
    // offset the page had -- and the outgoing hero hands over to its page the same way.
    val marqueeStates = remember { mutableMapOf<Long, EntryMarqueeStates>() }
    val entryKey = { page: Int -> queueEntryIds.getOrNull(page) ?: -(page + 1).toLong() }
    val statesFor = { key: Long -> marqueeStates.getOrPut(key) { EntryMarqueeStates() } }
    LaunchedEffect(queueEntryIds) { marqueeStates.keys.retainAll(queueEntryIds.toSet()) }

    // A swipe starting rewinds every marquee except the page being left: the neighbors
    // are composed (prefetched) before the finger moves, so their pause timer may already
    // be running or they may be mid-scroll. After this, an incoming title only starts
    // scrolling if the swipe is held long enough for its own pause to elapse.
    val currentEntryKey by rememberUpdatedState(entryKey)

    // Live burst spec, read in composition: a new burst only recomposes the hero
    // Column and the score-heart leaf below.
    val liveBurstSpec = burstState?.spec
    // Root-space center of the hero art box, reported by its onGloballyPositioned
    // below and read in composition by the burst overlay.
    val burstArtCenter = remember { mutableStateOf(Offset.Zero) }

    // Entry-aware: a pure renumbering (repeat mode toggled, a row removed before the playing one)
    // changes anchorPage in composition one frame before the pager's own position follows at measure.
    // Comparing raw page numbers there reads "pager far from anchor", drops the hero for that frame
    // and flashes the art + title. The pager's last-measured page is resolved to its entry key, so
    // both sides always describe the same entry.
    val showHero by remember(anchorPage, immersive, pagerState) {
        derivedStateOf {
            if (immersive) {
                true
            } else {
                val pageKey = pagerState.layoutInfo.visiblePagesInfo
                    .firstOrNull { it.index == pagerState.currentPage }?.key
                val offset = if (pageKey == currentEntryKey(anchorPage)) {
                    pagerState.currentPageOffsetFraction
                } else {
                    pagerState.currentPage - anchorPage + pagerState.currentPageOffsetFraction
                }
                abs(offset) < 1f
            }
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                val leavingKey = currentEntryKey(pagerState.currentPage)
                marqueeStates.forEach { (key, states) ->
                    if (key != leavingKey) {
                        states.title.restart()
                        states.subtitle.restart()
                    }
                }
            }
    }

    val fullImageSize = screenWidthDp - (PlayerDimens.horizontalPagePadding * 2)

    // Pages (and the hero overlay) span the same width as the seek bar / controls
    // (screenPadding), so the title + score + more row lines up with the seek bar. The
    // album art alone is inset by this extra amount to keep its original size
    // (horizontalPagePadding on each side).
    val artInset = (PlayerDimens.horizontalPagePadding - PlayerDimens.screenPadding).coerceAtLeast(0.dp)

    val pausedArtScale by rememberPausedArtScale(isPlaybackActive)

    val miniPlayerRounding = FoamTheme.shapes.miniPlayerRounding
    val fullPlayerRounding = FoamTheme.shapes.fullPlayerRounding

    // Attached navbar's artwork shrink (see MiniPlayer's AttachedNavArtMinScale):
    // the mini art's rest look while the bar's rounding is over 50%. The hero
    // departs from this exact look when the player opens (the open flight's
    // overlay renders THIS hero's layer) and settles back into it on close.
    val fullRadius = (fullImageSize / 2) * fullPlayerRounding
    // The graphicsLayer scope's own `density` Float is shadowed by the Density
    // parameter above, so resolve the scalar once for camera distance.
    val densityScale = density.density

    // Pages keep their full width; only the slot stride shrinks to the effect's travel.
    val fullPageWidth = screenWidthDp - PlayerDimens.screenPadding * 2
    val slidePageSpacing = (PlayerDimens.pageSpacing - artInset * 2).coerceAtLeast(0.dp)
    val effectivePageSpacing = PlayerPagerEffectMath.pageSpacing(
        pageWidth = fullPageWidth,
        slideSpacing = slidePageSpacing,
        effect = pagerEffect
    )

    // The stock snap divides the finger delta by the full page width, so only SLIDE
    // can use it; the shortened effects snap in page units instead.
    val defaultFlingBehavior = PagerDefaults.flingBehavior(state = pagerState)
    val effectFlingBehavior = rememberPagerEffectFlingBehavior(pagerState, pagerFlingTarget)

    // Paused-shrink departure/arrival: the endpoints of the art's shared-element pairs
    // (mini player, subview header) rest UNSCALED -- only this hero shrinks on
    // play/pause. During a flight the overlay renders the entering endpoint's layer,
    // so that layer must depart at THIS hero's current paused scale and relax to the
    // endpoint's own rest 1f along the blend fraction. The hero side mirrors it:
    // easing from the endpoint's 1f rest at flight start to its paused rest at settle,
    // along the same fraction its drop shadow rides -- otherwise a paused hero pops
    // 3% against the unscaled endpoint (mini/header) on the open's first frame, or
    // snaps from 0.97 to 1f the instant a close flight hands the overlay over.
    val heroRestFraction = remember(playerTransitionState, upTransitionState) {
        {
            val rawOuter = playerTransitionState.progress().coerceIn(0f, 1f)
            val outerFraction = if (playerTransitionState.targetState) {
                EaseOutCubic.transform(rawOuter)
            } else {
                EaseInCubic.transform(rawOuter)
            }
            val rawHeader = upTransitionState.progress().coerceIn(0f, 1f)
            val headerFraction = if (upTransitionState.targetState) {
                EaseOutCubic.transform(rawHeader)
            } else {
                EaseInCubic.transform(rawHeader)
            }
            (outerFraction * (1f - headerFraction)).coerceIn(0f, 1f)
        }
    }

    val vinylFlightFade = remember(playerTransitionState, upTransitionState) {
        {
            val openFade = 1f - EaseOutCubic.transform(
                (playerTransitionState.progress() / immersiveArtFadeSpan).coerceIn(0f, 1f)
            )
            val subViewFade = 1f - EaseOutCubic.transform(
                ((1f - upTransitionState.progress()) / immersiveArtFadeSpan).coerceIn(0f, 1f)
            )
            1f - (openFade + subViewFade).coerceIn(0f, 1f)
        }
    }

    val prefetchContext = LocalContext.current
    LaunchedEffect(pagerState, queue) {
        // At rest only: currentPage flips mid-fling, and enqueueing up to five full-res
        // album-art decodes at that instant competes with the settle animation.
        snapshotFlow { if (pagerState.isScrollInProgress) -1 else pagerState.currentPage }
            .filter { it >= 0 }
            .collect { page ->
                for (p in (page - 2)..(page + 2)) {
                    val path = queue.getOrNull(p)?.albumArtPath ?: continue
                    prefetchContext.imageLoader.enqueue(
                        fullResAlbumArtRequest(prefetchContext, path)
                    )
                }
            }
    }

    val anchorPageNow by rememberUpdatedState(anchorPage)
    var restAnchorKey by remember { mutableStateOf(entryKey(anchorPage)) }
    LaunchedEffect(pagerState) {
        snapshotFlow {
            val key = currentEntryKey(anchorPageNow)
            val pageKey = pagerState.layoutInfo.visiblePagesInfo
                .firstOrNull { it.index == pagerState.currentPage }?.key
            if (pagerState.currentPageOffsetFraction == 0f && pageKey == key) key else null
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { restAnchorKey = it }
    }
    val heroBelowPager by remember(pagerEffect, pagerState, anchorPage) {
        derivedStateOf {
            if (pagerEffect == PlayerPagerEffect.SLIDE) return@derivedStateOf false
            val anchorKey = currentEntryKey(anchorPage)
            val pageKey = pagerState.layoutInfo.visiblePagesInfo
                .firstOrNull { it.index == pagerState.currentPage }?.key
            val atRest = pagerState.currentPageOffsetFraction == 0f && pageKey == anchorKey
            anchorKey == restAnchorKey && !atRest
        }
    }

    // Root-space origin of this Box, reported on every position pass and consumed
    // by the burst overlay below: it converts the spec's root-space centers into
    // this Box's local coordinates, so per-frame flight updates draw only.
    val pagerBoxOrigin = remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { pagerBoxOrigin.value = it.positionInRoot() }
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(if (heroBelowPager) 1f else 0f),
            contentPadding = PaddingValues(horizontal = PlayerDimens.screenPadding),
            // Pages are wider by 2 * artInset; remove that from the spacing to keep the
            // album-art gap, then let the effect shorten the stride (overlap).
            pageSpacing = effectivePageSpacing,
            flingBehavior = if (pagerEffect == PlayerPagerEffect.SLIDE) {
                defaultFlingBehavior
            } else {
                effectFlingBehavior
            },
            // Neighbours must be composed to fade in from the first drag pixel.
            beyondViewportPageCount = if (pagerEffect == PlayerPagerEffect.SLIDE) 0 else 1,
            // Keyed by queue ENTRY id, not track id: the same track can legitimately
            // appear twice in the queue ("play next" on the playing track), and
            // duplicate keys crash the pager.
            key = { page -> entryKey(page) }
        ) { page ->
            val pageTrack = queue.getOrNull(page) ?: return@HorizontalPager
            val isAnchorPage = page == anchorPage
            val pageMarquee = statesFor(entryKey(page))

            fun anchorPageAlpha(): Float =
                if (!isAnchorPage) {
                    1f
                } else {
                    val offset = pagerState.currentPage - anchorPage + pagerState.currentPageOffsetFraction
                    abs(offset).coerceIn(0f, 1f)
                }

            // The hero overlay renders the anchor page during a swipe; hide the
            // duplicate art under it so non-SLIDE effects do not double-expose.
            val suppressAnchorArt =
                isAnchorPage && showHero && pagerEffect != PlayerPagerEffect.SLIDE

            // Neighbor pages are composed for non-SLIDE effects (see
            // beyondViewportPageCount) and their pulled-in layer still hit-tests at
            // alpha 0, so only the settled page keeps its controls interactive.
            val pageInteractive =
                pagerEffect == PlayerPagerEffect.SLIDE || page == pagerState.currentPage
            // Hidden neighbours stay composed for the fade, but must not be announced
            // or focusable while they are inert.
            val pageSemanticsModifier =
                if (pageInteractive) Modifier else Modifier.clearAndSetSemantics {}

            // SLIDE keeps the stock pager untouched (no extra graphics layer).
            val pageEffectModifier = if (pagerEffect == PlayerPagerEffect.SLIDE) {
                Modifier
            } else {
                Modifier.graphicsLayer {
                    val offset = PlayerPagerEffectMath.pageOffset(
                        page = page,
                        currentPage = pagerState.currentPage,
                        offsetFraction = pagerState.currentPageOffsetFraction
                    )
                    // The pager owns the translation; the effect only layers transforms.
                    val layer = PlayerPagerEffectMath.layer(pagerEffect, offset)
                    alpha = layer.alpha
                    scaleX = layer.scale
                    scaleY = layer.scale
                    rotationY = layer.rotationY
                    rotationX = layer.rotationX
                    if (pagerEffect.spec.is3d) {
                        cameraDistance =
                            PlayerPagerEffectMath.cameraDistance(pagerEffect, densityScale)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                }
            }

            // Every non-anchor page draws above the anchor page, whichever side it comes
            // from, so reversing direction never lets the anchor cover an incoming page.
            // Keyed on the anchor (not pagerState.settledPage): the anchor flips in the
            // same composition as the hero overlay and isAnchorPage, whereas settledPage
            // flips when the scroll ends and, in between, briefly put the outgoing page
            // above the new one for a frame after the swipe commit.
            val pageZIndex = if (pagerEffect != PlayerPagerEffect.SLIDE && page != anchorPage) 1f else 0f

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(pageZIndex)
                    .then(pageSemanticsModifier)
                    .then(pageEffectModifier)
            ) {
                if (immersive) {
                    Spacer(
                        modifier = Modifier
                            .padding(horizontal = artInset)
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .coverDoubleTap(pageInteractive, pageTrack.id) {
                                latestOnDoubleTapped(pageTrack)
                            }
                    )
                } else if (vinyl) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = artInset)
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .graphicsLayer { alpha = vinylFlightFade() }
                            .coverDoubleTap(pageInteractive, pageTrack.id) {
                                latestOnDoubleTapped(pageTrack)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        VinylDisc(
                            albumArtPath = pageTrack.albumArtPath,
                            isPlaying = isPlaying,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = artInset)
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .graphicsLayer {
                                alpha = if (suppressAnchorArt) 0f else anchorPageAlpha()
                                scaleX = pausedArtScale
                                scaleY = pausedArtScale
                                shape = RoundedCornerShape(with(density) { fullRadius.toPx() })
                                clip = true
                                shadowElevation = if (!immersive && !isAnchorPage) {
                                    with(density) { PlayerDimens.fullPlayerArtElevation.toPx() }
                                } else {
                                    0f
                                }
                                if (pagerEffect.spec.is3d) {
                                    val offset = PlayerPagerEffectMath.pageOffset(
                                        page = page,
                                        currentPage = pagerState.currentPage,
                                        offsetFraction = pagerState.currentPageOffsetFraction
                                    )
                                    fadeShadow(PlayerPagerEffectMath.layer(pagerEffect, offset).alpha)
                                }
                            }
                            .drawBehind { drawRect(placeholderColor()) }
                            // Double-tap the cover to like / star: reported to the
                            // caller-provided dispatcher, which owns the burst spec
                            // and the score write. Gated to the interactive page --
                            // hidden pager neighbours must not react to taps aimed
                            // at the settled page underneath.
                            .pointerInput(pageInteractive) {
                                detectTapGestures(
                                    onDoubleTap = { latestOnDoubleTapped(pageTrack) }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (pageTrack.albumArtPath != null) {
                            val context = LocalContext.current
                            val pageArtRequest = remember(pageTrack.albumArtPath) {
                                fullResAlbumArtRequest(context, pageTrack.albumArtPath)
                            }
                            AsyncImage(
                                model = pageArtRequest,
                                contentDescription = stringResource(R.string.album_art),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            NoAlbumArtPlaceholder()
                        }
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingStandard))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = anchorPageAlpha() }
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer { alpha = if (isAnchorPage && showHero) 0f else 1f }
                            .clip(RoundedCornerShape(FoamDimens.buttonRounding))
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = FoamTheme.colors.textPrimary),
                                enabled = pageInteractive,
                                onClick = { onOpenAlbum(pageTrack) },
                                onLongClick = { onOpenArtist(pageTrack) }
                            )
                            .padding(horizontal = FoamDimens.paddingSmall, vertical = FoamDimens.paddingSmall)
                    ) {
                        MarqueeText(
                            text = pageTrack.title,
                            style = FoamTheme.typography.titleLarge,
                            mode = marqueeMode,
                            state = pageMarquee.title
                        )
                        MarqueeText(
                            text = stringResource(R.string.artist_album_separator, pageTrack.artist, pageTrack.album),
                            style = FoamTheme.typography.body.copy(color = FoamTheme.colors.textPrimary),
                            mode = marqueeMode,
                            state = pageMarquee.subtitle
                        )
                    }
                    TrackScoreHeart(
                        score = scoreOverrides[pageTrack.id] ?: pageTrack.score,
                        onSetScore = { value -> onSetScore(pageTrack.id, value) },
                        enabled = pageInteractive
                    )
                    TrackMoreButton(
                        track = pageTrack,
                        refresh = viewModel::freshTrack,
                        enabled = pageInteractive
                    )
                }
            }
        }

        if (showHero) {
            val heroMarquee = statesFor(entryKey(anchorPage))
            val heroArtState = rememberSharedContentState(key = "album_art_${track.id}")
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (heroBelowPager) 0f else 1f)
                    .padding(horizontal = PlayerDimens.screenPadding)
                    .graphicsLayer {
                        val offset = pagerState.currentPage - anchorPage + pagerState.currentPageOffsetFraction
                        val stridePx = (
                                pagerState.layoutInfo.pageSize + pagerState.layoutInfo.pageSpacing
                                ).toFloat()
                        translationX = -stridePx * offset
                        if (pagerEffect != PlayerPagerEffect.SLIDE) {
                            val layer = PlayerPagerEffectMath.layer(pagerEffect, -offset)
                            alpha = layer.alpha
                            scaleX = layer.scale
                            scaleY = layer.scale
                            rotationY = layer.rotationY
                            rotationX = layer.rotationX
                            if (pagerEffect.spec.is3d) {
                                cameraDistance =
                                    PlayerPagerEffectMath.cameraDistance(pagerEffect, densityScale)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = artInset)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .onGloballyPositioned { coordinates ->
                            // Root-space center of the shared-element hero art: one
                            // endpoint of the dismiss swipe's 1:1 distance mapping.
                            flightGeometry?.heroArtCenterY =
                                coordinates.positionInRoot().y + coordinates.size.height / 2f
                            // Burst anchor: this box's root-space center.
                            burstArtCenter.value = coordinates.positionInRoot() +
                                    Offset(coordinates.size.width / 2f, coordinates.size.height / 2f)
                        }
                        .sharedElement(
                            heroArtState,
                            animatedVisibilityScope = outerVisibilityScope
                        )
                        .sharedElement(
                            rememberSharedContentState(key = "album_art_header_${track.id}"),
                            animatedVisibilityScope = headerVisibilityScope
                        )
                        .graphicsLayer {
                            val rawOuter = playerTransitionState.progress().coerceIn(0f, 1f)
                            val outerFraction = if (playerTransitionState.targetState) {
                                EaseOutCubic.transform(rawOuter)
                            } else {
                                EaseInCubic.transform(rawOuter)
                            }
                            val rawHeader = upTransitionState.progress().coerceIn(0f, 1f)
                            val headerFraction = if (upTransitionState.targetState) {
                                EaseOutCubic.transform(rawHeader)
                            } else {
                                EaseInCubic.transform(rawHeader)
                            }

                            val flightFraction = outerFraction * (1f - headerFraction)
                            shape = RoundedCornerShape(
                                (size.minDimension / 2f) *
                                        lerp(miniPlayerRounding, fullPlayerRounding, flightFraction)
                            )
                            clip = true
                            // The mini art's rest look (the attached navbar's rounding
                            // shrink, right-anchored) departs on open and settles back
                            // in on close, along the SAME direction-aware eased fraction
                            // the shared bounds ride (outerFraction) — mirrored with the
                            // paused-scale blend above, so both are continuous at every
                            // frame (open: endpoint's mini look → hero's paused rest;
                            // close: hero rest → mini look; subview up: untouched).
                            // The open flight's overlay renders THIS hero's layer, so
                            // this is where the mini's look must depart from.
                            // The attached-navbar shrink lives in the mini's LAYOUT now
                            // (its shared bounds ARE the shrunk rect), so the hero only
                            // blends the paused scale: no extra scale/translation to fight
                            // the bounds animation, and the path is a straight line.
                            val artScale =
                                pausedArtScale + (1f - pausedArtScale) * (1f - heroRestFraction())
                            scaleX = artScale
                            scaleY = artScale
                            // The right-edge anchor against the center pivot, in this
                            // layer's own space: the shared bounds scale the whole layer
                            // uniformly, so the pin rides the bounds proportionally and
                            // the flight's first frame matches the mini's anchored rest
                            // look exactly.
                            shadowElevation = if (!immersive && !vinyl) {
                                with(density) {
                                    PlayerDimens.fullPlayerArtElevation.toPx()
                                } * outerFraction * (1f - headerFraction)
                            } else {
                                0f
                            }
                            if (pagerEffect.spec.is3d) {
                                val offset = pagerState.currentPage - anchorPage +
                                        pagerState.currentPageOffsetFraction
                                fadeShadow(PlayerPagerEffectMath.layer(pagerEffect, -offset).alpha)
                            }
                            alpha = if (immersive || vinyl) {
                                val openFade = 1f - EaseOutCubic.transform(
                                    (playerTransitionState.progress() / immersiveArtFadeSpan)
                                        .coerceIn(0f, 1f)
                                )
                                val subViewFade = 1f - EaseOutCubic.transform(
                                    ((1f - upTransitionState.progress()) / immersiveArtFadeSpan)
                                        .coerceIn(0f, 1f)
                                )
                                (openFade + subViewFade).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                        }
                        // No pointer handler on the hero art: it is a SIBLING drawn above the
                        // pager, so any pointerInput here wins hit-testing and the pager
                        // underneath never receives the horizontal drag. Double-tap is handled
                        // by the pager pages instead (see coverDoubleTap), in every mode.
                        .drawBehind { drawRect(placeholderColor()) },
                    contentAlignment = Alignment.Center
                ) {
                    if (track.albumArtPath != null) {
                        val context = LocalContext.current
                        val albumArtRequest = remember(track.albumArtPath) {
                            fullResAlbumArtRequest(context, track.albumArtPath)
                        }
                        AsyncImage(
                            model = albumArtRequest,
                            contentDescription = stringResource(R.string.album_art),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        NoAlbumArtPlaceholder()
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingStandard))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(FoamDimens.buttonRounding))
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = FoamTheme.colors.textPrimary),
                                onClick = { onOpenAlbum(track) },
                                onLongClick = { onOpenArtist(track) }
                            )
                            .padding(horizontal = FoamDimens.paddingSmall, vertical = FoamDimens.paddingSmall)
                    ) {
                        MarqueeText(
                            text = track.title,
                            style = FoamTheme.typography.titleLarge,
                            mode = marqueeMode,
                            state = heroMarquee.title,
                            drivesState = false,
                            modifier = Modifier
                                .sharedBounds(
                                    rememberSharedContentState(key = "track_title"),
                                    animatedVisibilityScope = outerVisibilityScope,
                                    enter = fadeIn(FoamMotion.Spec.sharedElementFlight),
                                    exit = fadeOut(FoamMotion.Spec.sharedElementFlight)
                                )
                                .sharedBounds(
                                    rememberSharedContentState(key = "track_title_header"),
                                    animatedVisibilityScope = headerVisibilityScope,
                                    enter = fadeIn(FoamMotion.Spec.sharedElementFlight),
                                    exit = fadeOut(FoamMotion.Spec.sharedElementFlight),
                                    zIndexInOverlay = 1f
                                )
                        )
                        MarqueeText(
                            text = stringResource(R.string.artist_album_separator, track.artist, track.album),
                            style = FoamTheme.typography.body.copy(color = FoamTheme.colors.textPrimary),
                            mode = marqueeMode,
                            state = heroMarquee.subtitle,
                            drivesState = false,
                            modifier = Modifier
                                .sharedBounds(
                                    rememberSharedContentState(key = "track_artist"),
                                    animatedVisibilityScope = outerVisibilityScope,
                                    enter = fadeIn(FoamMotion.Spec.sharedElementFlight),
                                    exit = fadeOut(FoamMotion.Spec.sharedElementFlight)
                                )
                                .sharedBounds(
                                    rememberSharedContentState(key = "track_artist_header"),
                                    animatedVisibilityScope = headerVisibilityScope,
                                    enter = fadeIn(FoamMotion.Spec.sharedElementFlight),
                                    exit = fadeOut(FoamMotion.Spec.sharedElementFlight),
                                    zIndexInOverlay = 1f
                                )
                        )
                    }
                    key(track.id) {
                        TrackScoreHeart(
                            score = scoreOverrides[track.id] ?: track.score,
                            onSetScore = { value -> onSetScore(track.id, value) },
                            modifier = Modifier.onGloballyPositioned { coordinates ->
                                burstState?.scoreIconCenter = Offset(
                                    coordinates.positionInRoot().x + coordinates.size.width / 2f,
                                    coordinates.positionInRoot().y + coordinates.size.height / 2f
                                )
                            }
                        )
                    }
                    TrackMoreButton(track = track, refresh = viewModel::freshTrack)
                }
            }
        }

        // SOURCE bounds of the player-dismiss highlight flight: an invisible container
        // whose bounds wrap the hero's image + text (the layout the pager pages and the
        // hero overlay share) with breathing room — the origin row's highlight morphs
        // from it down into its own rect. See playerFlightHighlightSource.
        Box(
            modifier = Modifier
                .matchParentSize()
                .playerFlightHighlightSource(
                    sharedTransitionScope = this@TrackHeroPager,
                    animatedVisibilityScope = outerVisibilityScope,
                    key = "player_highlight_${track.id}",
                    paddingPx = with(density) { PlayerFlightHighlightPadding.toPx() }
                )
        )
        if (vinyl) {
            var isPagerSwiping by remember { mutableStateOf(false) }
            LaunchedEffect(pagerState) {
                pagerState.interactionSource.interactions.collect { interaction ->
                    if (interaction is DragInteraction.Start) isPagerSwiping = true
                }
            }
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.isScrollInProgress }
                    .collect { scrolling -> if (!scrolling) isPagerSwiping = false }
            }
            TonearmOverlay(
                progress = { seekDragPreview.value ?: seekBarProgress.progress },
                isDragging = { seekDragPreview.value != null },
                isSwiping = { isPagerSwiping },
                modifier = Modifier
                    .zIndex(2f)
                    .align(Alignment.TopStart)
                    .padding(horizontal = PlayerDimens.screenPadding + artInset)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .graphicsLayer { alpha = vinylFlightFade() }
            )
        }

        // The double-tap score burst, a top-level sibling of the pager so it is
        // never clipped by the art's rounded corners nor faded by the pages'
        // effect layers. The spec's root-space centers are converted into this
        // Box's local space once in composition; per-frame updates draw only.
        if (liveBurstSpec != null && burstState != null) {
            val burst = burstState
            TrackScoreBurstOverlay(
                spec = liveBurstSpec,
                artCenter = burstArtCenter.value - pagerBoxOrigin.value,
                buttonCenter = burst.scoreIconCenter - pagerBoxOrigin.value,
                onFinished = {
                    if (burst.spec == liveBurstSpec) {
                        burst.spec = null
                    }
                },
                modifier = Modifier
                    .zIndex(2f)
                    .matchParentSize()
            )
        }
    }
}

/**
 * The three-dots affordance to the right of the track score heart: opens the
 * track actions modal (TrackFoamModal) for [track] via the root-provided
 * modal state. Same 40dp touch target / 26dp icon sizing as the score heart.
 */
@Composable
internal fun TrackMoreButton(
    track: TrackEntity,
    // Re-reads the track from the DB right before the modal opens: the queue entity is a
    // snapshot, so its play count / last-listen date are stale once the track has played.
    refresh: suspend (TrackEntity) -> TrackEntity = { it },
    // See TrackScoreHeart: neighbour pager pages stay inert until they settle.
    enabled: Boolean = true
) {
    val trackModalState = LocalTrackFoamModalState.current
    val scope = rememberCoroutineScope()
    val moreInteractions = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(40.dp)
            .pressShrink(moreInteractions)
            .clickable(
                interactionSource = moreInteractions,
                indication = null,
                enabled = enabled
            ) { scope.launch { trackModalState?.show(refresh(track)) } },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.more_options),
            tint = FoamTheme.colors.textPrimary,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
internal fun SharedTransitionScope.PlaybackControls(
    track: TrackEntity,
    // Deferred: forwarded to PlayPauseButton, which reads it in its own scope.
    isPlaying: () -> Boolean,
    isLoading: () -> Boolean,
    durationMs: Long,
    outerVisibilityScope: AnimatedVisibilityScope,
    seekBarProgress: SeekBarProgressState,
    dragValueState: MutableState<Float?>,
    isAnimateSeekBarEnabled: Boolean,
    seekBarStyle: SeekBarStyle,
    audioInfoText: String?,
    onAudioInfoClick: () -> Unit,
    morphFromWaveform: WaveformState?,
    morphTargetWaveform: WaveformState?,
    envelopeMorphProgress: () -> Float,
    selectorTopRoot: MutableFloatState?,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val sliderBottomRoot = remember { mutableFloatStateOf(Float.NaN) }
    val rowNaturalCenterRoot = remember { mutableFloatStateOf(Float.NaN) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PlayerDimens.screenPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PlaybackProgressSlider(
            modifier = Modifier.onGloballyPositioned {
                sliderBottomRoot.floatValue = it.positionInRoot().y + it.size.height
            },
            durationMs = durationMs,
            seekBarProgress = seekBarProgress,
            isAnimateSeekBarEnabled = isAnimateSeekBarEnabled,
            seekBarStyle = seekBarStyle,
            track = track,
            morphFromWaveform = morphFromWaveform,
            morphTargetWaveform = morphTargetWaveform,
            trackChangeProgress = envelopeMorphProgress,
            onSeek = onSeek,
            audioInfoText = audioInfoText,
            onAudioInfoClick = onAudioInfoClick,
            dragValueState = dragValueState
        )
        Spacer(modifier = Modifier.height(PlayerDimens.controlsSpacing))

        Box(
            modifier = Modifier.fillMaxWidth().onGloballyPositioned {
                rowNaturalCenterRoot.floatValue = it.positionInRoot().y + it.size.height / 2f
            }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset {
                        val sliderBottom = sliderBottomRoot.floatValue
                        val selectorTop = selectorTopRoot?.floatValue ?: Float.NaN
                        val naturalCenter = rowNaturalCenterRoot.floatValue
                        if (sliderBottom.isNaN() || selectorTop.isNaN() || naturalCenter.isNaN()) {
                            IntOffset.Zero
                        } else {
                            IntOffset(0, ((sliderBottom + selectorTop) / 2f - naturalCenter).roundToInt())
                        }
                    },
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val previousInteractions = remember { MutableInteractionSource() }
                Icon(
                    imageVector = FoamTheme.icons.current.previous,
                    contentDescription = stringResource(R.string.previous),
                    tint = FoamTheme.colors.textPrimary,
                    modifier = Modifier
                        .requiredSize(PlayerDimens.transportIconSize)
                        .pressShrink(previousInteractions)
                        .clickable(
                            interactionSource = previousInteractions,
                            indication = null,
                            onClick = onPrevious
                        )
                )
                PlayPauseButton(
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    outerVisibilityScope = outerVisibilityScope,
                    onClick = onPlayPause
                )
                val nextInteractions = remember { MutableInteractionSource() }
                Icon(
                    imageVector = FoamTheme.icons.current.next,
                    contentDescription = stringResource(R.string.next),
                    tint = FoamTheme.colors.textPrimary,
                    modifier = Modifier
                        .requiredSize(PlayerDimens.transportIconSize)
                        .pressShrink(nextInteractions)
                        .clickable(
                            interactionSource = nextInteractions,
                            indication = null,
                            onClick = onNext
                        )
                )
            }
        }
    }
}

/**
 * Isolated on purpose (same rationale as before the circle was dropped): keeping
 * this button its own composable confines any per-frame recomposition it causes
 * to itself instead of also dragging the Prev/Next icons and shared-element
 * bounds along with it.
 */
@Composable
internal fun SharedTransitionScope.PlayPauseButton(
    isPlaying: () -> Boolean,
    isLoading: () -> Boolean,
    outerVisibilityScope: AnimatedVisibilityScope,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Read in this leaf's scope: a play/pause flip recomposes only this button -- the
    // deferred provider keeps the controls row and the pager above it uninvalidated.
    val isPlaying = isPlaying()
    val isLoading = isLoading()
    val playInteractions = remember { MutableInteractionSource() }

    // The loading circle replaces the play/pause glyph with the same scale+fade
    // convention the two icons use: 0f = transport showing, 1f = circle showing.
    val loadingFraction by animateFloatAsState(
        targetValue = if (isLoading) 1f else 0f,
        animationSpec = tween(durationMillis = FoamMotion.Duration.STANDARD),
        label = "playLoadingCrossfade"
    )

    val description = stringResource(
        when {
            isLoading -> R.string.loading
            isPlaying -> R.string.pause
            else -> R.string.play
        }
    )
    Box(
        modifier = modifier
            .requiredSize(PlayerDimens.playButtonSize)
            .pressShrink(playInteractions, pressedScale = PLAY_BUTTON_PRESSED_SCALE)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = playInteractions,
                indication = null,
                enabled = !isLoading,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        CrossfadingPlayPauseIcon(
            isPlaying = isPlaying,
            loadingFraction = { loadingFraction },
            tint = FoamTheme.colors.textPrimary,
            iconSize = PlayerDimens.playButtonIconSize,
            modifier = Modifier.sharedBounds(
                rememberSharedContentState(key = "play_button"),
                animatedVisibilityScope = outerVisibilityScope,
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Fit, Alignment.Center),
                enter = fadeIn(),
                exit = fadeOut()
            )
        )
        if (isLoading || loadingFraction > 0f) {
            CircularProgressIndicator(
                color = FoamTheme.colors.textPrimary,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .size(PlayerDimens.playLoadingSize)
                    .graphicsLayer {
                        alpha = loadingFraction
                        val circleScale = 0.2f + 0.8f * loadingFraction
                        scaleX = circleScale
                        scaleY = circleScale
                    }
            )
        }
    }
}

private const val PLAY_BUTTON_PRESSED_SCALE = 0.88f

/** Native shadows ignore an ancestor's ModulateAlpha, so the page fade is applied to the shadow color. */
private fun GraphicsLayerScope.fadeShadow(alpha: Float) {
    val color = Color.Black.copy(alpha = alpha)
    ambientShadowColor = color
    spotShadowColor = color
}

/**
 * Progress bar + optional elapsed/remaining labels. [seekBarStyle] picks the rendering:
 * the classic [FoamSlider] track, or the full player's [WaveformSeekBar] whose
 * bars trace the audio's amplitude envelope (see [rememberWaveform] for the
 * data source). Both share the same drag-to-seek contract and release callback.
 *
 * In waveform mode the track change MORPHS the envelope instead of hard-swapping
 * it: [morphTargetWaveform] carries the track being changed to (resolved +
 * prefetched by FullPlayerScreen through the process-wide WaveformCache) and
 * [trackChangeProgress] drives the blend -- the hero pager's own swipe fraction
 * while the finger is down (the bars follow the swipe continuously), the swap
 * tween's blend otherwise (release, transport buttons, flip catch-ups). Both
 * drivers are draw-phase reads. [morphFromWaveform] anchors the bars on a track
 * other than the playing one when one is pinned at trigger time.
 */
@Composable
internal fun PlaybackProgressSlider(
    durationMs: Long,
    seekBarProgress: SeekBarProgressState,
    isAnimateSeekBarEnabled: Boolean,
    onSeek: (Long) -> Unit,
    seekBarStyle: SeekBarStyle = SeekBarStyle.NORMAL,
    track: TrackEntity? = null,
    morphFromWaveform: WaveformState? = null,
    morphTargetWaveform: WaveformState? = null,
    trackChangeProgress: () -> Float = { 0f },
    modifier: Modifier = Modifier,
    labelSpacing: Dp = PlayerDimens.seekBarLabelSpacing,
    showTimeLabels: Boolean = true,
    audioInfoText: String? = null,
    onAudioInfoClick: () -> Unit = {},
    // Shared drag preview of the seek bar (optional): mirrored on every drag tick so
    // the player-level tonearm can follow a manual seek in realtime (null at rest).
    dragValueState: MutableState<Float?>? = null
) {
    Column(modifier = modifier) {
        var dragValue by remember { mutableStateOf<Float?>(null) }
        val currentOnSeek by rememberUpdatedState(onSeek)

        val onSliderValueChange: (Float) -> Unit = { new ->
            // A fresh manual drag always wins over any settle tween in flight.
            seekBarProgress.onDragging()
            dragValue = new
            dragValueState?.value = new
        }
        val sliderModifier = Modifier.onSeekBarReleased {
            val released = dragValue
            dragValue = null
            dragValueState?.value = null
            if (released != null) {
                currentOnSeek((released * durationMs).toLong())
                seekBarProgress.onSeekDragFinished(
                    animated = isAnimateSeekBarEnabled,
                    releasedAt = released
                )
            }
        }

        if (seekBarStyle == SeekBarStyle.WAVEFORM) {
            // The waveform is fetched (and cached process-wide) only in waveform mode.
            // morphFromWaveform anchors the bars elsewhere while a swap is in flight;
            // at rest the bars trace the playing track's own envelope.
            val waveform = morphFromWaveform ?: track?.let { rememberWaveform(it.path, it.duration) }
            AccentSeekTrack(
                seekBarStyle = seekBarStyle,
                value = { dragValue ?: seekBarProgress.progress },
                onValueChange = onSliderValueChange,
                modifier = sliderModifier,
                waveform = waveform,
                targetWaveform = morphTargetWaveform,
                trackChangeProgress = trackChangeProgress
            )
        } else {
            AccentSeekTrack(
                seekBarStyle = seekBarStyle,
                value = { dragValue ?: seekBarProgress.progress },
                onValueChange = onSliderValueChange,
                modifier = sliderModifier
            )
        }
        if (showTimeLabels) {
            Spacer(modifier = Modifier.height(labelSpacing))
            val labelStyle = FoamTheme.typography.caption.copy(color = FoamTheme.colors.textSecondary)
            val infoInteractions = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ElapsedTimeLabel(
                    durationMs = durationMs,
                    dragValue = { dragValue },
                    positionMs = { seekBarProgress.positionMs },
                    style = labelStyle
                )
                if (audioInfoText != null) {
                    BasicText(
                        text = audioInfoText,
                        style = labelStyle.copy(color = FoamTheme.colors.textSecondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = FoamDimens.paddingSmall)
                            .pressShrink(infoInteractions)
                            .clickable(
                                interactionSource = infoInteractions,
                                indication = null,
                                onClick = onAudioInfoClick
                            )
                    )
                }
                BasicText(text = TimeUtils.formatDurationCompact(durationMs), style = labelStyle)
            }
        }
    }
}

/**
 * The player's seek track, isolated so the per-frame accent read recomposes
 * only the track itself, never the time labels: FoamTheme.accentColor changes
 * every frame of a hero pager swipe (viewModel.setDynamicAccentColor fires per
 * drag frame), and both track colors follow it here. Same pattern as
 * MiniPlayerProgressSlider and SubViewSelectorItem -- one small leaf scope per
 * accent frame. WaveformSeekBar and FoamSlider consume the passed colors in
 * their own draw phase, so an accent frame only redraws the bars.
 */
@Composable
private fun AccentSeekTrack(
    seekBarStyle: SeekBarStyle,
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    waveform: WaveformState? = null,
    targetWaveform: WaveformState? = null,
    trackChangeProgress: () -> Float = { 0f }
) {
    val inactiveColor = FoamTheme.accentColor.copy(alpha = 0.4f)
    if (seekBarStyle == SeekBarStyle.WAVEFORM) {
        WaveformSeekBar(
            value = value,
            onValueChange = onValueChange,
            waveform = waveform,
            targetWaveform = targetWaveform,
            trackChangeProgress = trackChangeProgress,
            modifier = modifier,
            inactiveColor = inactiveColor
        )
    } else {
        FoamSlider(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            inactiveColor = inactiveColor
        )
    }
}

/**
 * Isolated so the per-frame position state is only observed here: [derivedStateOf]
 * re-formats the label only when the displayed second actually changes, so position
 * ticks neither recompose this label nor its siblings. [dragValue] is the bar's own
 * drag position (null while not dragging), so a manual seek drag still previews the
 * target time in realtime.
 *
 * At rest the label reads the ENGINE position ([SeekBarProgressState.positionMs]),
 * NOT the value the bar renders: with the animated seek bar a track-change swipe
 * scales the bar's progress down with the pager offset and then tweens/holds it to
 * 0 -- a visual animation of the bar only. The timer keeps counting the real
 * playback position through that (and only jumps when the track actually flips),
 * so it is fed the raw engine position instead of the bar's progress.
 */
@Composable
private fun ElapsedTimeLabel(
    durationMs: Long,
    dragValue: () -> Float?,
    positionMs: () -> Long,
    style: androidx.compose.ui.text.TextStyle
) {
    val elapsedText by remember(durationMs) {
        derivedStateOf {
            val drag = dragValue()
            val ms = if (drag != null) (drag * durationMs).toLong() else positionMs()
            TimeUtils.formatDurationCompact(ms)
        }
    }
    BasicText(text = elapsedText, style = style)
}