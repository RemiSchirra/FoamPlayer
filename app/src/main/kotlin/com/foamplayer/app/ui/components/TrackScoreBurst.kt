package com.foamplayer.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import com.foamplayer.app.ui.theme.FoamMotion
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * One double-tap score burst. [score] picks the flying icon: 1 = like (heart),
 * 2 = super like (star). [generation] monotonically increases per tap, so a
 * replayed burst of the same icon is a fresh animation instead of being
 * absorbed by structural equality.
 */
data class TrackScoreBurstSpec(
    val id: Long,
    val score: Int,
    val generation: Int = 0
)

private data class BurstParticle(
    val angleRad: Float,
    val distanceFraction: Float,
    val radiusDp: Float,
    val color: Color
)

private val BurstIconSize = 112.dp
private val FlightArcHeight = 150.dp

private const val BOUNCE_STIFFNESS = 950f
/** Peak mix of the burst tint into white: a glow, never purely the color. */
private const val POP_GLOW_MIX = 0.55f
/** The glow swells in while the icon pops, then eases back out to white. */
private const val POP_GLOW_IN_MS = 70
private const val POP_GLOW_OUT_MS = 320
private const val PARTICLE_TRAVEL_MS = 820
private const val FLIGHT_MS = 460
private const val LANDING_HOLD_MS = 90L
private const val PARTICLE_COUNT = 22
private const val PARTICLE_SPREAD = 0.28f
private const val FLIGHT_GROWTH_SPAN = 0.25f
private const val FLIGHT_GROWTH_BUMP = 0.18f
private const val FLIGHT_LANDING_SCALE = 0.3f
private const val FLIGHT_FADE_START = 0.8f
/** Particles hold at full alpha before fading, in 0..1 of their clock. */
private const val PARTICLE_FADE_START = 0.45f
/** Fraction of the particle radius kept at the end of its life (less shrink = more visible). */
private const val PARTICLE_END_SHRINK = 0.65f

/** Pink/red burst palette for the heart: reads as love against any album art, white sparkles for contrast. */
private val BurstHeartParticleColors = listOf(
    Color(0xFFFF3B5C),
    Color(0xFFFF7A9C),
    Color(0xFFFFC2D1),
    Color.White
)

/** Orange/yellow burst palette for the star burst; white sparkles for contrast. */
private val BurstStarParticleColors = listOf(
    Color(0xFFFFB020),
    Color(0xFFFFD54F),
    Color(0xFFFFE9A8),
    Color.White
)

/**
 * The double-tap score burst: a pure white icon springs in at [artCenter] from zero with a
 * medium-bouncy overshoot while a ring of pink/red particles bursts radially
 * outward and fades, then the icon flies to [buttonCenter] along a quadratic
 * Bezier whose control point sits well above the straight start->end line — an
 * energetic parabolic toss up and over the artwork — scaling down to the resting
 * score icon's size and fading out on arrival.
 *
 * The score itself is applied by the caller at tap time, so this overlay is
 * pure presentation: cancelling it at any point (track change, navigation)
 * never loses the like.
 *
 * Draw-phase reads: the flight transform is applied inside a graphicsLayer
 * block and the particles are drawn on a Canvas, so the whole run invalidates
 * drawing only — never the composition. The live accent read below is safe for
 * the same reason: this subtree only exists for the ~1.2s the burst runs.
 */
@Composable
fun TrackScoreBurstOverlay(
    spec: TrackScoreBurstSpec,
    artCenter: Offset,
    buttonCenter: Offset,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val arcHeightPx = with(LocalDensity.current) { FlightArcHeight.toPx() }

    val icon: ImageVector = if (spec.score == 2) Icons.Filled.AutoAwesome else Icons.Filled.Favorite
    // Drawn in the draw phase so the tint can follow the pop spring per frame.
    val iconPainter = rememberVectorPainter(icon)
    // The tint the icon takes at the pop's overshoot: pink for the heart burst,
    // yellow for the star burst.
    val burstTint = if (spec.score == 2) BurstStarParticleColors[0] else BurstHeartParticleColors[0]

    // Parabola control point: above the straight line, so the icon lifts before
    // dropping into the button.
    val control = Offset(
        (artCenter.x + buttonCenter.x) / 2f,
        (artCenter.y + buttonCenter.y) / 2f - arcHeightPx
    )

    // Keyed on the whole spec: structurally-equal specs (a replayed burst of the
    // same icon) reuse the running animation; a different icon (heart -> star)
    // restarts it fresh.
    val bounce = remember(spec) { Animatable(0f) }
    val flight = remember(spec) { Animatable(0f) }
    val particleClock = remember(spec) { Animatable(0f) }
    // Time-based glow driver: swells to its peak as the icon pops, then eases
    // back to white. Time-based (not spring-based) so it can never flash.
    val tintPulse = remember(spec) { Animatable(0f) }

    // Keyed on the whole spec: the palette swaps with it, so a heart burst is
    // red/pink and a star burst is orange/yellow.
    val particles = remember(spec) {
        val palette = if (spec.score == 2) BurstStarParticleColors else BurstHeartParticleColors
        List(PARTICLE_COUNT) { i ->
            BurstParticle(
                angleRad = (i.toFloat() / PARTICLE_COUNT) * 2f * PI.toFloat() +
                        (if (i % 2 == 0) 0.16f else -0.12f) * (i % 3 + 1),
                distanceFraction = 0.55f + 0.45f * ((i * 7 % 13) / 13f),
                radiusDp = 3.4f + (i % 5) * 1.6f,
                color = palette[i % palette.size]
            )
        }
    }

    val currentOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(spec) {
        // Particles ride their own clock for travel and fade-out; their fade-IN is
        // coupled to the icon's pop spring in the draw block, so they can never be
        // visible before the icon is.
        launch { particleClock.animateTo(1f, tween(PARTICLE_TRAVEL_MS, easing = EaseOutCubic)) }
        // The tint glow rides its own smooth in/out curve, started with the pop.
        launch {
            tintPulse.animateTo(1f, tween(POP_GLOW_IN_MS, easing = FoamMotion.Easings.DECELERATE))
            tintPulse.animateTo(0f, tween(POP_GLOW_OUT_MS, easing = FoamMotion.Easings.STANDARD))
        }
        // Phase 1 -- pop in: the spring overshoot reads as the bounce.
        bounce.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = BOUNCE_STIFFNESS)
        )
        // Phase 2 -- toss to the like button, shrinking and fading on arrival. A
        // fast-out/linear-in curve keeps the momentum through the whole descent:
        // the icon hits the button at full speed instead of a decelerating tail.
        flight.animateTo(1f, tween(FLIGHT_MS, easing = FastOutLinearInEasing))
        delay(LANDING_HOLD_MS)
        currentOnFinished()
    }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val progress = particleClock.value
            if (progress >= 1f) return@Canvas
            val maxDistance = size.minDimension * PARTICLE_SPREAD
            // Fade-IN rides the icon's pop spring: at zero scale the particles are
            // invisible, so they can never show before the icon. Fade-OUT holds at
            // full alpha through PARTICLE_FADE_START, then fades.
            val fadeIn = bounce.value.coerceIn(0f, 1f)
            val fadeOut = ((1f - progress) / (1f - PARTICLE_FADE_START)).coerceIn(0f, 1f)
            val alpha = fadeIn * fadeOut
            if (alpha <= 0f) return@Canvas
            particles.forEach { particle ->
                val distance = maxDistance * particle.distanceFraction * progress
                drawCircle(
                    color = particle.color,
                    radius = particle.radiusDp.dp.toPx() *
                            (1f - (1f - PARTICLE_END_SHRINK) * progress),
                    center = artCenter +
                            Offset(cos(particle.angleRad), sin(particle.angleRad)) * distance,
                    alpha = alpha
                )
            }
        }
        Box(
            modifier = Modifier
                .size(BurstIconSize)
                .graphicsLayer {
                    val fraction = flight.value
                    val position = parabolaAt(artCenter, control, buttonCenter, fraction)
                    translationX = position.x - size.width / 2f
                    translationY = position.y - size.height / 2f
                    val scale = bounce.value * flightScale(fraction)
                    scaleX = scale
                    scaleY = scale
                    alpha = flightAlpha(fraction)
                }
                .drawBehind {
                    // Soft dark halo: keeps the icon legible over any album art.
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.18f), Color.Transparent),
                            center = center,
                            radius = size.minDimension * 0.8f
                        ),
                        radius = size.minDimension * 0.8f
                    )
                    // White, swelling toward the burst tint as the glow peaks (a
                    // mix, never purely the color), and easing back to white.
                    val tint = lerp(Color.White, burstTint, tintPulse.value * POP_GLOW_MIX)
                    with(iconPainter) {
                        draw(size = Size(size.width, size.height), colorFilter = ColorFilter.tint(tint))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            // The icon is drawn in the draw phase above (tint follows the bounce);
            // this empty content lambda keeps the Box in composition for bounds.
        }
    }
}

/** Quadratic Bezier position at [t] along start -> control -> end (the parabola). */
private fun parabolaAt(start: Offset, control: Offset, end: Offset, t: Float): Offset {
    val inverse = 1f - t
    return Offset(
        inverse * inverse * start.x + 2f * inverse * t * control.x + t * t * end.x,
        inverse * inverse * start.y + 2f * inverse * t * control.y + t * t * end.y
    )
}

/**
 * Flight scale: a strong lift-off growth (the icon reads big at the start),
 * then an accelerating shrink to the landing size.
 */
private fun flightScale(fraction: Float): Float = when {
    fraction < FLIGHT_GROWTH_SPAN -> {
        lerp(1f, 1f + FLIGHT_GROWTH_BUMP, fraction / FLIGHT_GROWTH_SPAN)
    }
    else -> {
        val t = ((fraction - FLIGHT_GROWTH_SPAN) / (1f - FLIGHT_GROWTH_SPAN)).coerceIn(0f, 1f)
        lerp(1f + FLIGHT_GROWTH_BUMP, FLIGHT_LANDING_SCALE, t * t)
    }
}

/** Flight alpha: fully visible until the final approach, then fades out at the button. */
private fun flightAlpha(fraction: Float): Float =
    if (fraction < FLIGHT_FADE_START) {
        1f
    } else {
        (1f - (fraction - FLIGHT_FADE_START) / (1f - FLIGHT_FADE_START)).coerceIn(0f, 1f)
    }
