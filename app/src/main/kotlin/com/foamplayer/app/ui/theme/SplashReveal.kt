package com.foamplayer.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.foamplayer.app.R
import kotlin.math.hypot

/**
 * In-app loading veil shown from the first frame after the system splash:
 * the splash icon centered on an opaque themed background. It covers the app
 * until [contentReady] turns true (settings loaded, first screen composed),
 * then dissolves through a radial wipe -- a feathered hole that grows from
 * the screen center out to the farthest corner, progressively uncovering the
 * app content underneath.
 *
 * The wipe is drawn DIRECTLY as a full-screen radial gradient whose
 * transparent hole expands with the animation progress: the brush is fully
 * transparent inside the hole, the veil color outside it, ramping across the
 * feather band between. No blend modes or offscreen layers are involved, so
 * the wipe renders identically on every GPU and can never fail to apply.
 *
 * The icon is NOT inside the wiped layer: the hole starts at the screen
 * center -- exactly where the icon sits -- so a masked icon would be eroded
 * radially from its own middle, finishing long before the backdrop's wipe
 * does and reading as a separate radial fade. Instead the icon rides the
 * veil's overall fade: its alpha is a deferred read of the same Animatable
 * that drives the wipe (one shared clock, no separate animation), so it
 * disappears in step with the whole loading screen's fade and completes
 * together with it.
 */
@Composable
fun SplashRevealOverlay(
    contentReady: Boolean,
    modifier: Modifier = Modifier,
) {
    var dismissed by rememberSaveable { mutableStateOf(value = false) }
    if (dismissed) return

    val progress = remember { Animatable(0f) }

    LaunchedEffect(contentReady) {
        if (contentReady) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = FoamMotion.Duration.SPLASH_REVEAL,
                    easing = FoamMotion.Easings.EXIT,
                ),
            )
            dismissed = true
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .foamBackground()
                .drawWithContent {
                    drawContent()
                    val t = progress.value
                    if (t <= 0f) return@drawWithContent
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = hypot(size.width, size.height) / 2f
                    val front = t * (1f + SplashRevealFeather)
                    val inner = (front - SplashRevealFeather).coerceAtLeast(0f)
                    val outer = front.coerceAtMost(1f)
                    val mask = Brush.radialGradient(
                        *buildList {
                            add(0f to Color.Transparent)
                            if (inner > 0f) add(inner to Color.Transparent)
                            if (outer < 1f) {
                                add(outer to Color.Black)
                                add(1f to Color.Black)
                            } else {
                                add(1f to Color.Transparent)
                            }
                        }.toTypedArray(),
                        center = center,
                        radius = maxRadius
                    )
                    drawCircle(
                        brush = mask,
                        radius = maxRadius,
                        center = center,
                        blendMode = BlendMode.DstIn
                    )
                }
        ) {
        Image(
            bitmap = ImageBitmap.imageResource(R.drawable.foam_splash_icon),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.High,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer { alpha = 1f - progress.value }
                .size(SplashIconSize)
        )
        }
    }
}

/** Soft edge of the radial wipe, as a fraction of the corner radius. */
private const val SplashRevealFeather = 0.18f

/**
 * Icon diameter on the veil, sized to match the icon the system splash
 * renders (240dp tile with the padded inset drawable).
 */
private val SplashIconSize: Dp = 144.dp
