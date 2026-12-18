package com.foamplayer.app.ui.navigation

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import android.util.Log
import com.foamplayer.plugins.InstalledPlugin
import com.foamplayer.plugins.PluginAssets
import com.foamplayer.plugins.PluginSettingType
import com.foamplayer.plugins.PluginValues
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Names of the standard uniforms every navbar shader can rely on (see plugins/README.md). */
private const val ChromeUniform = "chrome"

/** Diagnostic: draws the captured layers directly on the bar in three bands; magenta means empty. */
private const val DebugCapture = false
private const val BlurPaddingFactor = 3f
private const val SizeUniform = "size"
private const val RadiusUniform = "radius"
private const val AccentUniform = "accentColor"
private const val SurfaceUniform = "surfaceColor"

/** AGSL uniform declarations: `uniform float4 accentColor;`, `uniform float blur;`, `uniform shader chrome;`. */
private val UniformDeclarationRegex = Regex(
    "\\buniform\\s+[A-Za-z_][A-Za-z0-9_]*\\s+([A-Za-z_][A-Za-z0-9_]*)"
)
private val BlockCommentRegex = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
private val LineCommentRegex = Regex("//[^\\n]*")

/**
 * The uniform names [source] declares. A uniform a shader does not declare
 * must never be set: the platform throws, and on some versions its error
 * path aborts outright (NewStringUTF on garbage in the "unable to find
 * uniform" message), which no runCatching can catch.
 */
internal fun parseDeclaredUniforms(source: String): Set<String> {
    val code = source
        .replace(BlockCommentRegex, " ")
        .replace(LineCommentRegex, " ")
    return UniformDeclarationRegex.findAll(code).mapTo(HashSet()) { it.groupValues[1] }
}

/**
 * The resolved navbar look plugin: its AGSL shaders compiled into two
 * [RuntimeShader] instances — one for the bar surface, one for the selection
 * bubble, so their per-frame geometry uniforms never collide — plus the
 * manifest's parameter values applied as custom uniforms. The bubble shader
 * is the plugin's optional `bubbleShader` asset, or the main shader when the
 * manifest does not declare one.
 *
 * A RenderEffect snapshots its shader's uniforms when it is created, so the
 * effects are rebuilt on every draw, after the uniforms are set.
 *
 * Constructed only on Android 13+ (the [RuntimeShader] requirement); below
 * that the navbar renders the default solid look.
 */
@Stable
class NavBarShaderState private constructor(
    internal val surfaceShader: RuntimeShader,
    internal val bubbleShader: RuntimeShader,
    private val surfaceUniforms: Set<String>,
    private val bubbleUniforms: Set<String>,
) {
    /** Bumped whenever custom uniforms change, so draws that read it re-run. */
    var revision by mutableIntStateOf(0)
        private set

    /** Resolved `range` parameter values, consumed by the app (for example `blur`). */
    private var rangeValues: Map<String, Float> = emptyMap()

    /**
     * The blur radius (px) the pipeline applies ahead of [shader]: the
     * plugin's `blur` parameter when the shader does not consume a `blur`
     * uniform itself (sampling-blur shaders keep handling it), 0 otherwise.
     *
     * The bubble applies it to its backdrop only, never to the icons
     * (see [drawShaderBubble]).
     */
    fun pipelineBlurPx(shader: RuntimeShader): Float =
        if ("blur" in uniformsFor(shader)) 0f else rangeValues["blur"] ?: 0f

    /** Applies [plugin]'s current parameter values to both shaders. */
    fun applyParameters(plugin: InstalledPlugin) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val values = plugin.effectiveParameters
        val ranges = HashMap<String, Float>()
        plugin.manifest.settings.forEach { setting ->
            val raw = values[setting.key]
            when (setting.type) {
                PluginSettingType.RANGE -> {
                    val min = setting.min ?: 0f
                    val max = setting.max ?: 1f
                    val default = (setting.defaultValue?.trim()?.toFloatOrNull() ?: min)
                        .coerceIn(min, max)
                    val value = PluginValues.float(raw, min, max, default)
                    ranges[setting.key] = value
                    setCustomUniform(setting.key) { setFloatUniform(it, value) }
                }
                PluginSettingType.COLOR -> {
                    val argb = PluginValues.color(raw, PluginValues.color(setting.defaultValue, 0))
                    setCustomUniform(setting.key) { name ->
                        setFloatUniform(
                            name,
                            (argb shr 16 and 0xFF) / 255f,
                            (argb shr 8 and 0xFF) / 255f,
                            (argb and 0xFF) / 255f,
                            (argb ushr 24) / 255f,
                        )
                    }
                }
                PluginSettingType.TOGGLE -> {
                    val default = setting.defaultValue?.toBooleanStrictOrNull() ?: false
                    val value = if (PluginValues.bool(raw, default)) 1f else 0f
                    setCustomUniform(setting.key) { setFloatUniform(it, value) }
                }
                PluginSettingType.SELECT -> {
                    val index = setting.options.indexOfFirst { it.value == raw?.trim() }
                    val fallback = setting.options.indexOfFirst {
                        it.value == setting.defaultValue?.trim()
                    }
                    val value = (if (index >= 0) index else fallback).coerceAtLeast(0).toFloat()
                    setCustomUniform(setting.key) { setFloatUniform(it, value) }
                }
                PluginSettingType.TEXT, PluginSettingType.UNKNOWN -> Unit
            }
        }
        rangeValues = ranges
        revision++
    }

    /** The uniform names [shader] was compiled with. */
    internal fun uniformsFor(shader: RuntimeShader): Set<String> =
        if (shader === surfaceShader) surfaceUniforms else bubbleUniforms

    /**
     * True when the surface shader can render (it declares the `chrome`
     * sampler). Chrome-less shaders are skipped rather than drawn: the
     * element would come out empty, so callers keep the default solid look.
     */
    internal val canRenderSurfaceShader: Boolean
        get() = ChromeUniform in surfaceUniforms

    /**
     * Sets a manifest uniform on each shader that declares it. A uniform a
     * shader does not declare must never be set: the platform throws, and on
     * some versions its error path aborts outright, so every set is gated on
     * the uniforms parsed from each shader's source.
     */
    private inline fun setCustomUniform(name: String, block: RuntimeShader.(String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (name in surfaceUniforms) runCatching { surfaceShader.block(name) }
        if (name in bubbleUniforms) runCatching { bubbleShader.block(name) }
    }

    companion object {
        /** [surfaceSource] draws the bar; [bubbleSource] draws the selection pill. */
        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        fun create(
            plugin: InstalledPlugin,
            surfaceSource: String,
            bubbleSource: String
        ): NavBarShaderState {
            return NavBarShaderState(
                RuntimeShader(surfaceSource),
                RuntimeShader(bubbleSource),
                parseDeclaredUniforms(surfaceSource),
                parseDeclaredUniforms(bubbleSource)
            ).also { it.applyParameters(plugin) }
        }
    }
}

/**
 * Builds the shader state for [plugin], loading its AGSL source once per
 * install. Null when no plugin is selected, on Android versions without
 * [RuntimeShader], or when the shader fails to load.
 */
@Composable
fun rememberNavBarShaderState(plugin: InstalledPlugin?): NavBarShaderState? {
    if (plugin == null) return null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    val shaderPath = plugin.manifest.shader ?: return null
    // The bubble shader is optional: without one the main shader is reused
    // for the selection bubble.
    val bubblePath = plugin.manifest.bubbleShader ?: shaderPath
    val context = LocalContext.current
    val source = remember(plugin.namespace, plugin.fingerprint) {
        runCatching {
            PluginAssets.readBytes(context, plugin, shaderPath)?.toString(Charsets.UTF_8)
        }.getOrNull()
    } ?: return null
    val bubbleSource = remember(plugin.namespace, plugin.fingerprint, bubblePath, source) {
        if (bubblePath == shaderPath) {
            source
        } else {
            // A bubble shader that fails to load falls back to the main one.
            runCatching {
                PluginAssets.readBytes(context, plugin, bubblePath)?.toString(Charsets.UTF_8)
            }.getOrNull() ?: source
        }
    }
    val state = remember(plugin.namespace, plugin.fingerprint, source, bubbleSource) {
        runCatching { NavBarShaderState.create(plugin, source, bubbleSource) }.getOrNull()
    } ?: return null
    // Custom uniforms follow the plugin's parameter values: defaults are
    // applied once at creation, user tuning on every change.
    LaunchedEffect(state, plugin.effectiveParameters) { state.applyParameters(plugin) }
    return state
}

/**
 * The backdrop recordings the navbar shaders sample, all recorded in root
 * layout coordinates (every world sits at the root origin):
 * - [baseLayer]: the app's background, exactly as the theme draws it;
 * - [backdropLayer]: the app's backdrop layers (dynamic art, gradients);
 * - [screensLayer]: the screen content (navigation screens, full player).
 *
 * The bottom chrome (navbar, mini player, toasts) is deliberately not part of
 * either world, so a shader never samples itself.
 */
@Stable
class NavBarBackdropWorlds(
    val baseLayer: GraphicsLayer,
    val backdropLayer: GraphicsLayer,
    val screensLayer: GraphicsLayer,
) {
    /** True while the worlds record their content (a shader plugin is active). */
    var isEnabled by mutableStateOf(false)

    /**
     * Where the recorded worlds' origin sits in root coordinates. The worlds
     * are recorded in the local space of the Box that hosts them, so a crop
     * taken with a root-space position must subtract that Box's own origin
     * (it is only (0,0) when nothing above the Box adds padding or insets).
     * Plain fields, set from onGloballyPositioned (layout, before draw).
     */
    var backdropOrigin: Offset = Offset.Zero
    var screensOrigin: Offset = Offset.Zero

    /**
     * The bottom fade (scrim) drawn above the screens and below the chrome.
     * Recorded in the same space as [screensLayer]; set by the nav host.
     */
    var scrimLayer: GraphicsLayer? = null
}

/** The resolved navbar shader plugin, or null for the default solid look. */
val LocalNavBarShader = compositionLocalOf<NavBarShaderState?> { null }

/** The backdrop recordings, or null when no navbar shader plugin is active. */
val LocalNavBarBackdrop = compositionLocalOf<NavBarBackdropWorlds?> { null }

/**
 * Records the backdrop worlds cropped to an element rect into [layer], then
 * draws the result through [shader]. The composite of the two worlds is the
 * shader's `chrome` sampler; [shader] receives the element's geometry and the
 * app's colors as its standard uniforms.
 *
 * [localLeft]/[localTop] place the element rect in the current draw scope (it
 * may extend outside the bar's bounds: the docked bar runs below them through
 * the system inset, the attached pill's extension reaches above them).
 * [rootCropOffset] is the rect's top-left in root coordinates, where the
 * worlds are recorded.
 *
 * When an ancestor graphics layer scales the chrome ([shrinkScale] about
 * [shrinkPivot], both in this draw scope's space), the element is scaled with
 * it, but the backdrop behind it must not move. [rootCropOffset] is then the
 * element's UNSCALED root position, and the backdrop composite is drawn with the
 * inverse transform so that, once the layer scale is applied, every backdrop
 * pixel lands back on its true screen position.
 */
private fun DrawScope.drawShaderElement(
    worlds: NavBarBackdropWorlds,
    shader: RuntimeShader,
    declaredUniforms: Set<String>,
    layer: GraphicsLayer,
    localLeft: Float,
    localTop: Float,
    width: Float,
    height: Float,
    radiusPx: Float,
    blurPx: Float,
    alpha: Float,
    rootCropOffset: Offset,
    accentColor: Color,
    surfaceColor: Color,
    compositeBaseColor: Color,
    foregroundLayer: GraphicsLayer? = null,
    foregroundOffset: Offset = Offset.Zero,
    backdropBlurLayer: GraphicsLayer? = null,
    shrinkScale: Float = 1f,
    shrinkPivot: Offset = Offset.Zero
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    // The shader is applied as a backdrop effect bound to the captured
    // layers; without its `chrome` child it cannot be, so the element is
    // skipped rather than risk a draw-time crash.
    if (ChromeUniform !in declaredUniforms) return
    if (width < 1f || height < 1f || alpha <= 0.001f) return
    val w = width.roundToInt().coerceAtLeast(1)
    val h = height.roundToInt().coerceAtLeast(1)
    // Crop offsets inside each world's own recording space.
    // Where the element's origin really sits on screen once the ancestor
    // shrink (scale s about pivot P) is applied: C + (1 - s) * (P - elementOrigin).
    val s = shrinkScale.coerceIn(0.01f, 1f)
    val pivotInElement = shrinkPivot - Offset(localLeft, localTop)
    val screenCrop = rootCropOffset + pivotInElement * (1f - s)
    val inverseScale = 1f / s
    val backdropCrop = screenCrop - worlds.backdropOrigin
    val screensCrop = screenCrop - worlds.screensOrigin
    logCaptureState(worlds, w, h, rootCropOffset, backdropCrop, screensCrop)
    if (DebugCapture) {
        translate(localLeft, localTop) {
            drawRect(Color.Magenta, size = Size(width, height))
            val third = width / 3f
            clipRect(0f, 0f, third, height) {
                translate(-backdropCrop.x, -backdropCrop.y) { drawLayer(worlds.baseLayer) }
            }
            clipRect(third, 0f, third * 2f, height) {
                drawRect(compositeBaseColor)
                translate(-backdropCrop.x, -backdropCrop.y) { drawLayer(worlds.backdropLayer) }
            }
            clipRect(third * 2f, 0f, width, height) {
                drawRect(compositeBaseColor)
                translate(-screensCrop.x, -screensCrop.y) { drawLayer(worlds.screensLayer) }
            }
        }
        return
    }
    val separateBlur = backdropBlurLayer != null && blurPx > 0.01f
    val pad = if (separateBlur) ceil(blurPx * BlurPaddingFactor).toInt() else 0
    if (separateBlur && backdropBlurLayer != null) {
        val padF = pad.toFloat()
        backdropBlurLayer.record(
            density = this,
            layoutDirection = layoutDirection,
            size = IntSize(w + 2 * pad, h + 2 * pad)
        ) {
            drawRect(compositeBaseColor)
            clipRect(0f, 0f, size.width, size.height) {
                translate(padF, padF) {
                    drawBackdropComposite(worlds, backdropCrop, screensCrop, inverseScale)
                }
            }
        }
        backdropBlurLayer.renderEffect = blurEffect(blurPx).asComposeRenderEffect()
    }
    layer.record(
        density = this,
        layoutDirection = layoutDirection,
        size = IntSize(w, h)
    ) {
        drawRect(compositeBaseColor)
        clipRect(0f, 0f, width, height) {
            if (separateBlur && backdropBlurLayer != null) {
                translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(backdropBlurLayer) }
            } else {
                drawBackdropComposite(worlds, backdropCrop, screensCrop, inverseScale)
            }
            foregroundLayer?.let { translate(-foregroundOffset.x, -foregroundOffset.y) { drawLayer(it) } }
        }
    }
    shader.setStandardUniforms(
        declaredUniforms,
        Size(w.toFloat(), h.toFloat()),
        radiusPx,
        accentColor,
        surfaceColor
    )
    layer.topLeft = IntOffset(localLeft.roundToInt(), localTop.roundToInt())
    layer.alpha = alpha.coerceIn(0f, 1f)
    layer.clip = true
    layer.renderEffect = shaderEffect(shader, if (separateBlur) 0f else blurPx).asComposeRenderEffect()
    drawLayer(layer)
}

private fun DrawScope.drawBackdropComposite(
    worlds: NavBarBackdropWorlds,
    backdropCrop: Offset,
    screensCrop: Offset,
    inverseScale: Float = 1f
) {
    // Counter-scale about the element's origin (the crop translation sits
    // inside the scale), cancelling the ancestor layer's shrink.
    scale(inverseScale, inverseScale, pivot = Offset.Zero) {
        translate(-backdropCrop.x, -backdropCrop.y) {
            drawLayer(worlds.baseLayer)
            drawLayer(worlds.backdropLayer)
        }
        translate(-screensCrop.x, -screensCrop.y) {
            drawLayer(worlds.screensLayer)
            worlds.scrimLayer?.let { drawLayer(it) }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun blurEffect(blurPx: Float): android.graphics.RenderEffect =
    android.graphics.RenderEffect.createBlurEffect(
        blurPx,
        blurPx,
        android.graphics.Shader.TileMode.MIRROR
    )

/**
 * The shader effect, optionally chained after a hardware blur of [blurPx].
 * A chain applies its inner effect first: the platform blur runs ahead of
 * the shader, so `chrome` arrives already blurred — a true blur, far cheaper
 * than sampling taps inside the shader.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun shaderEffect(shader: RuntimeShader, blurPx: Float): android.graphics.RenderEffect {
    val shaderOnly = android.graphics.RenderEffect
        .createRuntimeShaderEffect(shader, ChromeUniform)
    val blur = blurPx.coerceAtLeast(0f)
    if (blur <= 0.01f) return shaderOnly
    return android.graphics.RenderEffect.createChainEffect(shaderOnly, blurEffect(blur))
}

/**
 * Draws this node's content once, recorded into [layer] and shown by drawing
 * that layer (the canonical record-then-drawLayer capture). The content is NOT
 * drawn a second time directly. With no layer (shader look off) it just
 * draws the content.
 */
fun ContentDrawScope.drawContentCaptured(layer: GraphicsLayer?, enabled: Boolean) {
    if (!enabled || layer == null) {
        drawContent()
        return
    }
    val scope = this
    layer.record(
        density = scope,
        layoutDirection = layoutDirection,
        size = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
    ) {
        // drawContent() paints into the canvas of the scope it is called on,
        // not into the layer's recording canvas, which left every recording
        // empty while the app still looked fine. Point this scope at the
        // recording canvas for the duration of the call.
        val recording = this
        scope.draw(
            density = recording,
            layoutDirection = recording.layoutDirection,
            canvas = recording.drawContext.canvas,
            size = recording.size
        ) {
            scope.drawContent()
        }
    }
    drawLayer(layer)
}

/** Logs the capture state (throttled) so an empty backdrop is visible in logcat. */
private const val LogDiagnostics = true
private var lastCaptureLogNanos = 0L

private fun logCaptureState(
    worlds: NavBarBackdropWorlds,
    w: Int,
    h: Int,
    rootCrop: Offset,
    backdropCrop: Offset,
    screensCrop: Offset
) {
    if (!LogDiagnostics) return
    val now = System.nanoTime()
    if (now - lastCaptureLogNanos < 2_000_000_000L) return
    lastCaptureLogNanos = now
    Log.w(
        "FoamNavShader",
        "capture: base=${worlds.baseLayer.size} backdrop=${worlds.backdropLayer.size} " +
                "screens=${worlds.screensLayer.size} element=${w}x$h rootCrop=$rootCrop " +
                "backdropCrop=$backdropCrop screensCrop=$screensCrop " +
                "origins=${worlds.backdropOrigin}/${worlds.screensOrigin}"
    )
}

/**
 * Draws a chrome surface through [shaderState] with the shared element
 * pipeline ([drawShaderElement]) — the navbar bar (docked and floating, with
 * its extensions) or the mini player card container. The surface rect is the
 * element's footprint; [radiusPx] is 0 for the rectangular docked bar, the
 * surface's rounding otherwise.
 */
internal fun DrawScope.drawShaderSurface(
    worlds: NavBarBackdropWorlds,
    shaderState: NavBarShaderState,
    surfaceLayer: GraphicsLayer,
    localLeft: Float,
    localTop: Float,
    width: Float,
    height: Float,
    radiusPx: Float,
    blurPx: Float,
    alpha: Float,
    rootCropOffset: Offset,
    accentColor: Color,
    surfaceColor: Color,
    compositeBaseColor: Color,
    shrinkScale: Float = 1f,
    shrinkPivot: Offset = Offset.Zero
) {
    shaderState.revision
    drawShaderElement(
        worlds = worlds,
        shader = shaderState.surfaceShader,
        declaredUniforms = shaderState.uniformsFor(shaderState.surfaceShader),
        layer = surfaceLayer,
        localLeft = localLeft,
        localTop = localTop,
        width = width,
        height = height,
        radiusPx = radiusPx,
        blurPx = blurPx,
        alpha = alpha,
        rootCropOffset = rootCropOffset,
        accentColor = accentColor,
        surfaceColor = surfaceColor,
        compositeBaseColor = compositeBaseColor,
        shrinkScale = shrinkScale,
        shrinkPivot = shrinkPivot
    )
}

/**
 * Draws the selection bubble through [shaderState]'s bubble shader: the same
 * backdrop composite as the surface, cropped to the bubble's footprint, plus
 * the optional [foregroundLayer] (the bar's icons, recorded in the bar's local
 * space; [foregroundOffset] is the bubble's top-left in that space). The
 * shader masks the pill itself using its `radius` uniform.
 *
 * The backdrop is blurred by [blurPx] through [backdropBlurLayer], padded so
 * the blur matches the bar's; the icons are drawn over it unblurred.
 */
internal fun DrawScope.drawShaderBubble(
    worlds: NavBarBackdropWorlds,
    shaderState: NavBarShaderState,
    bubbleLayer: GraphicsLayer,
    localLeft: Float,
    localTop: Float,
    width: Float,
    height: Float,
    radiusPx: Float,
    blurPx: Float,
    alpha: Float,
    rootCropOffset: Offset,
    accentColor: Color,
    surfaceColor: Color,
    compositeBaseColor: Color,
    backdropBlurLayer: GraphicsLayer,
    foregroundLayer: GraphicsLayer? = null,
    foregroundOffset: Offset = Offset.Zero,
    shrinkScale: Float = 1f,
    shrinkPivot: Offset = Offset.Zero
) {
    shaderState.revision
    drawShaderElement(
        worlds = worlds,
        shader = shaderState.bubbleShader,
        declaredUniforms = shaderState.uniformsFor(shaderState.bubbleShader),
        layer = bubbleLayer,
        localLeft = localLeft,
        localTop = localTop,
        width = width,
        height = height,
        radiusPx = radiusPx,
        blurPx = blurPx,
        alpha = alpha,
        rootCropOffset = rootCropOffset,
        accentColor = accentColor,
        surfaceColor = surfaceColor,
        compositeBaseColor = compositeBaseColor,
        foregroundLayer = foregroundLayer,
        foregroundOffset = foregroundOffset,
        backdropBlurLayer = backdropBlurLayer,
        shrinkScale = shrinkScale,
        shrinkPivot = shrinkPivot
    )
}

/** Applies the per-frame standard uniforms [declared] contains. */
private fun RuntimeShader.setStandardUniforms(
    declared: Set<String>,
    sizePx: Size,
    radiusPx: Float,
    accentColor: Color,
    surfaceColor: Color
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    // A uniform the shader does not declare must never be set: the platform
    // throws, and on some versions its error path aborts outright.
    if (SizeUniform in declared) {
        runCatching { setFloatUniform(SizeUniform, sizePx.width, sizePx.height) }
    }
    if (RadiusUniform in declared) {
        runCatching { setFloatUniform(RadiusUniform, radiusPx) }
    }
    if (AccentUniform in declared) {
        runCatching {
            setFloatUniform(
                AccentUniform,
                accentColor.red,
                accentColor.green,
                accentColor.blue,
                accentColor.alpha
            )
        }
    }
    if (SurfaceUniform in declared) {
        runCatching {
            setFloatUniform(
                SurfaceUniform,
                surfaceColor.red,
                surfaceColor.green,
                surfaceColor.blue,
                surfaceColor.alpha
            )
        }
    }
}