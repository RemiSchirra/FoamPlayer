package com.foamplayer.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.foamplayer.app.data.settings.FoamIconStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foamplayer.app.data.settings.AppFontWeight
import com.foamplayer.app.ui.iconpacks.FoamIconPack
import com.foamplayer.app.ui.iconpacks.FoamIconPackRegistry

/** The app's color palette. */
@Immutable
data class FoamColors(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val bitPerfectActive: Color,
    val bitPerfectInactive: Color,
    /** Lyrics-status dot colors: red = no lyrics, blue = embedded lyrics. */
    val noLyrics: Color,
    val embedded: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val borderOverlay: Color
)

val DarkFoamColors = FoamColors(
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFF2A2A2A),
    bitPerfectActive = Color(0xFF00E676),
    bitPerfectInactive = Color(0xFFFFB300),
    noLyrics = Color(0xFFFF5252),
    embedded = Color(0xFF448AFF),
    textPrimary = Color(0xFFE0E0E0),
    textSecondary = Color(0x99FFFFFF),
    borderOverlay = Color(0xFF333333)
)

val LightFoamColors = FoamColors(
    background = Color(0xFFFAFAFA),
    surface = Color(0xFFECECEC),
    surfaceVariant = Color(0xFFDFDFDF),
    bitPerfectActive = Color(0xFF00A344),
    bitPerfectInactive = Color(0xFFB26A00),
    noLyrics = Color(0xFFD32F2F),
    embedded = Color(0xFF1976D2),
    textPrimary = Color(0xFF1C1C1C),
    textSecondary = Color(0x99000000),
    borderOverlay = Color(0xFFC9C9C9)
)

/** Default accent, used until [FoamTheme] provides a live one (e.g. in previews). */
val DefaultPrimaryAccent = Color(0xFFFF5252)

/** The app's text styles. */
@Immutable
data class FoamTypography(
    val titleLarge: TextStyle,
    val titleMedium: TextStyle,
    /** Title of a row inside a settings card: [titleMedium]'s size at regular weight. */
    val itemTitle: TextStyle,
    /** Section title right above a settings card: [titleMedium]'s style in the body text color. */
    val sectionTitle: TextStyle,
    val body: TextStyle,
    val caption: TextStyle,
    val monospace: TextStyle
)

private fun foamTypography(
    titleColor: Color,
    bodyColor: Color,
    monoColor: Color,
    fontFamily: FontFamily = FontFamily.SansSerif,
    scale: Float = 1f,
    bodyWeight: FontWeight = FontWeight.Normal
) = FoamTypography(
    titleLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = (24 * scale).sp,
        color = titleColor
    ),
    titleMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (18 * scale).sp,
        color = titleColor
    ),
    itemTitle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = (18 * scale).sp,
        color = titleColor
    ),
    sectionTitle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = (18 * scale).sp,
        color = bodyColor
    ),
    body = TextStyle(
        fontFamily = fontFamily,
        fontWeight = bodyWeight,
        fontSize = (15 * scale).sp,
        color = bodyColor
    ),
    caption = TextStyle(
        fontFamily = fontFamily,
        fontWeight = bodyWeight,
        fontSize = (12 * scale).sp,
        color = bodyColor
    ),
    monospace = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = (13 * scale).sp,
        color = monoColor
    )
)

/** Re-renders a typography set with a plugin font, its scale and body weight. */
fun FoamTypography.withFontFamily(
    family: FontFamily?,
    scale: Float = 1f,
    weight: FontWeight = FontWeight.Normal
): FoamTypography {
    if (family == null && scale == 1f && weight == FontWeight.Normal) return this
    fun TextStyle.adjusted(): TextStyle = copy(
        fontFamily = family ?: fontFamily,
        fontWeight = weight,
        fontSize = (fontSize.value * scale).sp
    )
    return copy(
        titleLarge = titleLarge.adjusted().copy(fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.adjusted().copy(fontWeight = FontWeight.SemiBold),
        itemTitle = itemTitle.adjusted().copy(fontWeight = FontWeight.Normal),
        sectionTitle = sectionTitle.adjusted().copy(fontWeight = FontWeight.SemiBold),
        body = body.adjusted(),
        caption = caption.adjusted(),
        monospace = monospace.copy(fontSize = (monospace.fontSize.value * scale).sp)
    )
}

/**
 * Rescales a typography set's font sizes by [scale], keeping each style's
 * family, weights and colors (unlike [withFontFamily], which also sets the
 * body weight). Used by the settings screen's live font-scale preview.
 */
fun FoamTypography.rescaled(scale: Float): FoamTypography {
    if (scale == 1f) return this
    fun TextStyle.scaled(): TextStyle = copy(fontSize = (fontSize.value * scale).sp)
    return copy(
        titleLarge = titleLarge.scaled(),
        titleMedium = titleMedium.scaled(),
        itemTitle = itemTitle.scaled(),
        sectionTitle = sectionTitle.scaled(),
        body = body.scaled(),
        caption = caption.scaled(),
        monospace = monospace.scaled()
    )
}

val DefaultFoamTypography = foamTypography(
    titleColor = DarkFoamColors.textPrimary,
    bodyColor = DarkFoamColors.textSecondary,
    monoColor = DarkFoamColors.bitPerfectActive
)

val LightFoamTypography = foamTypography(
    titleColor = LightFoamColors.textPrimary,
    bodyColor = LightFoamColors.textSecondary,
    monoColor = LightFoamColors.bitPerfectActive
)

/** Corner rounding: 0f..1f percentages — the player roundings of the art's
 *  half-size, the navbar rounding of the bar's fully-round radius. */
@Immutable
data class FoamShapes(
    val miniPlayerRounding: Float,
    val fullPlayerRounding: Float,
    /** Corner radius of the attached navbar as a fraction of its fully-round radius. */
    val navBarRounding: Float = 1f,
    val cardRounding: Dp = 8.dp
)

val DefaultFoamShapes = FoamShapes(
    miniPlayerRounding = 0.25f,
    fullPlayerRounding = 0.15f,
    navBarRounding = 1f
)

// Static locals: values rarely change after launch, so readers skip tracking
// and simply recompose wholesale on the rare value replacement.
val LocalFoamTypography = staticCompositionLocalOf { DefaultFoamTypography }
val LocalFoamShapes = staticCompositionLocalOf { DefaultFoamShapes }
val LocalIsDarkTheme = staticCompositionLocalOf { true }

/**
 * The selected plugin font when it is scoped to the player or lyrics instead
 * of the whole app. Those screens wrap their content with the matching
 * provider to pick it up.
 */
val LocalPlayerFontFamily = staticCompositionLocalOf<FontFamily?> { null }
val LocalLyricsFontFamily = staticCompositionLocalOf<FontFamily?> { null }

/** Applies the player-scoped plugin font to [FoamTheme.typography]. */
@Composable
fun PlayerFontProvider(content: @Composable () -> Unit) {
    ScopedTypographyProvider(LocalPlayerFontFamily.current, content)
}

/** Applies the lyrics-scoped plugin font to [FoamTheme.typography]. */
@Composable
fun LyricsFontProvider(content: @Composable () -> Unit) {
    ScopedTypographyProvider(LocalLyricsFontFamily.current, content)
}

@Composable
private fun ScopedTypographyProvider(family: FontFamily?, content: @Composable () -> Unit) {
    val typography = LocalFoamTypography.current
    val scoped = remember(typography, family) {
        if (family == null) typography else typography.withFontFamily(family)
    }
    CompositionLocalProvider(LocalFoamTypography provides scoped, content = content)
}

// The palette is the untouched static base: the accent tint on container
// backgrounds is applied at draw time (see the foam* container modifiers in
// FoamContainerModifiers.kt), so this local only ever changes on a theme
// switch -- never while the accent animates.
val LocalFoamColors = staticCompositionLocalOf { DarkFoamColors }

// The live accent + tint toggle live in a stable holder provided through
// [LocalAccentTintState] (see FoamContainerModifiers.kt): [FoamTheme] writes
// into the holder on every recomposition and draw-phase readers observe it
// there, so accent frames never recompose the palette consumers. Leaf readers
// still get per-frame invalidation through [FoamTheme.accentColor], which
// reads the same holder.

/**
 * Live-preview override for the mini player rounding — the stored 0..100
 * percent pushed by the player settings screen while its slider is dragged.
 * Every [FoamTheme.shapes] reader applies it on top of the persisted shapes, so
 * the bottom chrome (mini player and the nav bar attached to it) follows the
 * slider in real time while the setting itself keeps its commit-on-release
 * cadence. `null` = no override.
 *
 * Owned and provided by [FoamTheme]; the settings screen clears it when it
 * leaves composition so the rest of the app only ever sees the committed value.
 */
@Stable
class MiniPlayerRoundingPreviewState {
    var miniPlayerRounding by mutableStateOf<Int?>(null)

    /** Drops the override; the persisted rounding drives the shapes again. */
    fun clear() {
        miniPlayerRounding = null
    }
}

val LocalMiniPlayerRoundingPreview =
    staticCompositionLocalOf { MiniPlayerRoundingPreviewState() }

/**
 * Live-preview override for the attached navbar's corner radius — the stored
 * 0..100 percent pushed by the navbar settings screen while its slider is
 * dragged. Every [FoamTheme.shapes] reader applies it on top of the persisted
 * shapes, so the attached bar follows the slider in real time while the
 * setting itself keeps its commit-on-release cadence. `null` = no override.
 *
 * Owned and provided by [FoamTheme]; the settings screen clears it when it
 * leaves composition so the rest of the app only ever sees the committed value.
 */
@Stable
class NavBarRoundingPreviewState {
    var navBarRounding by mutableStateOf<Int?>(null)

    /** Drops the override; the persisted rounding drives the shapes again. */
    fun clear() {
        navBarRounding = null
    }
}

val LocalNavBarRoundingPreview =
    staticCompositionLocalOf { NavBarRoundingPreviewState() }

/**
 * Live-preview override for the global font scale — the 0.85..1.15 nudge
 * pushed by the font settings screen while its slider is dragged. Every
 * [FoamTheme.typography] reader applies it on top of the persisted typography
 * relative to [committedScale], so text across the app follows the slider in
 * real time while the setting itself keeps its commit-on-release cadence.
 * `null` = no override.
 *
 * Owned and provided by [FoamTheme]; the settings screen clears it when it
 * leaves composition so the rest of the app only ever sees the committed value.
 */
@Stable
class FontScalePreviewState {
    var fontScale by mutableStateOf<Float?>(null)

    /** The committed scale, written by [FoamTheme] so the preview applies relatively. */
    var committedScale by mutableStateOf(1f)

    /** Drops the override; the persisted scale drives the typography again. */
    fun clear() {
        fontScale = null
    }
}

val LocalFontScalePreview =
    staticCompositionLocalOf { FontScalePreviewState() }

// Whether the accent derives from album art; row highlights read it to pick
// between their own extracted art color and the single app accent.
val LocalAutomaticColorEnabled = compositionLocalOf { true }

/** Access point for the theme values provided by [FoamTheme]. */
object FoamTheme {
    /**
     * The static base palette: container tinting happens at draw time, so this
     * never changes while the accent animates -- only on a theme switch. Use
     * the foam* container modifiers (see FoamContainerModifiers.kt) for
     * tint-aware container backgrounds; one-shot color reads (icon tints,
     * canvas colors) get the base colors.
     */
    val colors: FoamColors
        @Composable @ReadOnlyComposable get() = LocalFoamColors.current

    val typography: FoamTypography
        @Composable get() {
            val committed = LocalFoamTypography.current
            val previewState = LocalFontScalePreview.current
            return remember(committed, previewState.fontScale, previewState.committedScale) {
                val relative =
                    previewState.fontScale?.let { it / previewState.committedScale } ?: 1f
                if (relative == 1f) committed else committed.rescaled(relative)
            }
        }

    val icons: FoamIcons
        @Composable get() = LocalFoamIcons.current

    /**
     * The theme's shapes, with the settings screens' live rounding previews (see
     * [MiniPlayerRoundingPreviewState] and [NavBarRoundingPreviewState]) applied
     * when one is pushed. The persisted shapes still come from a static local;
     * only the preview fields are tracked, so a slider drag recomposes the shape
     * readers (bottom chrome) alone instead of the navigation tree.
     */
    val shapes: FoamShapes
        @Composable get() {
            val themeShapes = LocalFoamShapes.current
            val previewPercent = LocalMiniPlayerRoundingPreview.current.miniPlayerRounding
            val navbarPreviewPercent = LocalNavBarRoundingPreview.current.navBarRounding
            return remember(themeShapes, previewPercent, navbarPreviewPercent) {
                val rounding =
                    previewPercent?.let { it / 100f } ?: themeShapes.miniPlayerRounding
                val navbarRounding =
                    navbarPreviewPercent?.let { it / 100f } ?: themeShapes.navBarRounding
                val shapes = themeShapes.copy(
                    miniPlayerRounding = rounding,
                    navBarRounding = navbarRounding
                )
                if (shapes == themeShapes) themeShapes else shapes
            }
        }

    /** Whether the current palette is the dark one (Light theme = false). */
    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalIsDarkTheme.current

    /** The live, possibly per-frame-animated accent color (already theme-adapted). */
    val accentColor: Color
        @Composable get() = LocalAccentTintState.current.color

    /**
     * One-shot tint-aware surface read for leaf components (slider tracks, seek
     * bars) that sit on tinted containers. Reads the live accent, so the
     * reader's scope recomposes on accent frames -- use only alongside
     * [accentColor] where that already happens; custom draw-phase blocks should
     * resolve the tint inside their draw lambda instead (see
     * [AccentTintState.resolve]).
     */
    val tintedSurface: Color
        @Composable get() = LocalAccentTintState.current.resolve(
            LocalFoamColors.current.surface, SurfaceAccentTint
        )

    val tintedSurfaceVariant: Color
        @Composable get() = LocalAccentTintState.current.resolve(
            LocalFoamColors.current.surfaceVariant, SurfaceAccentTint
        )

    val tintedBackground: Color
        @Composable get() = LocalAccentTintState.current.resolve(
            LocalFoamColors.current.background, SurfaceAccentTint
        )
}

/**
 * Adapts a raw accent color (palette pick or album-art extraction) to the
 * active theme: dark palettes are tuned around lightened colors, bright
 * accents are darkened on light backgrounds to stay legible.
 */
fun Color.adaptAccentForTheme(darkTheme: Boolean): Color {
    val lum = luminance()
    return if (darkTheme) {
        val t = 0.45f * (1f - smoothstep(0.05f, 0.3f, lum))
        if (t <= 0f) this else lerp(this, Color.White, t)
    } else {
        val t = 0.25f + 0.35f * smoothstep(0.3f, 0.95f, lum)
        lerp(this, Color.Black, t)
    }
}

private fun smoothstep(edge0: Float, edge1: Float, value: Float): Float {
    val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Resolves [pack]'s drawable resources over the default icon set, for all
 * three styles (the icon settings screen's style preview reads them too).
 * Packs are partial: a role without a drawable keeps the default icon.
 *
 * Resolved once per pack + style + context and remembered. FoamTheme re-runs
 * on every accent frame (the dynamic accent changes per drag frame while a
 * track swipe is in flight), and a plain re-resolution here would both re-parse
 * every icon vector at display frequency and hand CompositionLocalProvider a
 * fresh, unequal FoamIcons -- invalidating every FoamTheme.icons reader in the
 * app (nav bar, player chrome, every icon) per frame during an active swipe.
 * The non-composable vectorResource overload lets the parse live inside the
 * remember block; the stable instance keeps LocalFoamIcons readers
 * un-invalidated across accent frames.
 */
@Composable
internal fun rememberFoamIcons(pack: FoamIconPack, style: FoamIconStyle): FoamIcons {
    val context = LocalContext.current
    return remember(pack, style, context) {
        val resolved = FoamIconStyle.entries.associateWith { s ->
            FoamIconRole.entries.fold(DefaultFoamIcons.setFor(s)) { set, role ->
                val vector = pack.vectorFor(s, role)
                    ?: pack.resFor(s, role)?.let { res ->
                        ImageVector.vectorResource(context.theme, context.resources, res)
                    }
                if (vector != null) set.with(role, vector) else set
            }
        }
        FoamIcons(
            solid = resolved.getValue(FoamIconStyle.SOLID),
            outline = resolved.getValue(FoamIconStyle.OUTLINE),
            flat = resolved.getValue(FoamIconStyle.FLAT),
            currentStyle = style
        )
    }
}

/**
 * The single [role] icon of [pack] in [style]: the pack's drawable when it
 * draws the role, else the default set's icon. Lightweight single-role
 * resolution for previews (pack cards, variant pills) that need one icon
 * instead of the full set.
 */
@Composable
internal fun rememberPackRoleIcon(
    pack: FoamIconPack,
    style: FoamIconStyle,
    role: FoamIconRole
): ImageVector = pack.vectorFor(style, role)
    ?: pack.resFor(style, role)?.let { ImageVector.vectorResource(it) }
    ?: DefaultFoamIcons.setFor(style)[role]

/** Provides the app's theme: colors, typography, icon pack + style, shapes and accent. */
@Composable
fun FoamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    /** Preferred icon style (variant) for the pack; packs not drawing it render their first (Settings > User interface > Icons). */
    iconStyle: FoamIconStyle? = null,
    /** Id of the bundled icon pack overlaying the default icons (Settings > User interface > Icons). */
    iconPackId: String = FoamIconPackRegistry.DEFAULT_ID,
    /** Installed icon plugins; they take precedence over the bundled registry by id. */
    extraIconPacks: List<FoamIconPack> = emptyList(),
    /** The selected plugin font, or null for the system font. The whole app follows it. */
    appFontFamily: FontFamily? = null,
    /** Global text-size nudge from the selected font plugin (0.85..1.15). */
    fontScale: Float = 1f,
    /** Body text weight from the selected font plugin. */
    appFontWeight: AppFontWeight = AppFontWeight.REGULAR,
    miniPlayerRounding: Float = 0.4f,
    fullPlayerRounding: Float = 0.4f,
    navBarRounding: Float = 1f,
    accentColor: Color? = null,
    /**
     * True while the accent is the text-primary fallback (the current track has
     * no album art, or its extraction failed): tinted backgrounds fade to the
     * plain palette color instead of greying toward the text color.
     */
    accentIsFallback: Boolean = false,
    /** Blends the accent into backgrounds and containers (Settings > Colors). */
    accentTintEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    // Remembered per input so the static locals' consumers skip when only the
    // accent (per-frame) changes.
    val pack = extraIconPacks.firstOrNull { it.id == iconPackId }
        ?: FoamIconPackRegistry.byId(iconPackId)
    // The style is a per-pack preference: packs not drawing it render their
    // first variant instead (see FoamIconPack.effectiveVariant).
    val icons = rememberFoamIcons(pack, pack.effectiveVariant(iconStyle ?: FoamIconStyle.FLAT))
    val shapes = remember(miniPlayerRounding, fullPlayerRounding, navBarRounding) {
        FoamShapes(
            miniPlayerRounding = miniPlayerRounding,
            fullPlayerRounding = fullPlayerRounding,
            navBarRounding = navBarRounding
        )
    }
    val baseColors = remember(darkTheme) { if (darkTheme) DarkFoamColors else LightFoamColors }
    val typography = remember(darkTheme, appFontFamily, fontScale, appFontWeight) {
        val base = if (darkTheme) DefaultFoamTypography else LightFoamTypography
        base.withFontFamily(
            family = appFontFamily,
            scale = fontScale,
            weight = FontWeight(appFontWeight.weight)
        )
    }

    val targetAccentColor = remember(accentColor, darkTheme) {
        (accentColor ?: DefaultPrimaryAccent).adaptAccentForTheme(darkTheme)
    }

    // The tint is applied at draw time (see the foam* container modifiers):
    // the palette stays the static base, so an accent frame only invalidates
    // container draws -- no recomposition, no layout. The holder instance is
    // remembered once and written into on every recomposition (same pattern
    // as [MiniPlayerRoundingPreviewState]); equal-value writes are no-ops.
    val accentTint = remember { AccentTintState() }
    accentTint.color = targetAccentColor
    accentTint.enabled = accentTintEnabled
    val backgroundTintScale by animateFloatAsState(
        targetValue = if (accentIsFallback) 0f else 1f,
        animationSpec = tween(FoamMotion.Duration.EXPRESSIVE),
        label = "FoamBackgroundTintScale"
    )
    accentTint.backgroundTintScale = backgroundTintScale

    // Live overrides pushed by the settings screens (see
    // [MiniPlayerRoundingPreviewState]); the holder itself never changes.
    val roundingPreview = remember { MiniPlayerRoundingPreviewState() }
    val navBarRoundingPreview = remember { NavBarRoundingPreviewState() }
    val fontScalePreview = remember { FontScalePreviewState() }
    fontScalePreview.committedScale = fontScale

    CompositionLocalProvider(
        LocalFoamColors provides baseColors,
        LocalFoamTypography provides typography,
        LocalIsDarkTheme provides darkTheme,
        LocalFoamIcons provides icons,
        LocalFoamShapes provides shapes,
        LocalPlayerFontFamily provides appFontFamily,
        LocalLyricsFontFamily provides appFontFamily,
        LocalMiniPlayerRoundingPreview provides roundingPreview,
        LocalNavBarRoundingPreview provides navBarRoundingPreview,
        LocalFontScalePreview provides fontScalePreview,
        LocalAccentTintState provides accentTint,
        content = content
    )
}
