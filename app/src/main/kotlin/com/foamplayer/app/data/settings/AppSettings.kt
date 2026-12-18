package com.foamplayer.app.data.settings

import androidx.compose.runtime.Immutable
import com.foamplayer.app.audio.device.DeviceAudioConfig
import com.foamplayer.app.audio.dsp.DspPersistence
import com.foamplayer.app.constants.CollectionHeroLayout
import com.foamplayer.app.constants.CollectionHeroTarget
import com.foamplayer.app.constants.CollectionSortMode
import com.foamplayer.app.constants.DefaultLyricsProviderOrder
import com.foamplayer.app.constants.DefaultLyricsSourceOrder
import com.foamplayer.app.constants.AllNavBarScreenItems
import com.foamplayer.app.constants.DefaultNavBarPrimaryEnabled
import com.foamplayer.app.constants.DefaultNavBarPrimaryOrder
import com.foamplayer.app.constants.DefaultNavBarSecondaryEnabled
import com.foamplayer.app.constants.DefaultNavBarSecondaryOrder
import com.foamplayer.app.constants.DefaultHomeSectionOrder
import com.foamplayer.app.constants.DefaultEnabledHomeSections
import com.foamplayer.app.constants.HomeSection
import com.foamplayer.app.constants.deserializeHomeSectionOrder
import com.foamplayer.app.constants.MediaDensity
import com.foamplayer.app.constants.MediaListView
import com.foamplayer.app.constants.NavBarItem
import com.foamplayer.app.constants.NavigationBarMode
import com.foamplayer.app.constants.LyricsSource
import com.foamplayer.app.constants.PreferredLyricsProvider
import com.foamplayer.app.constants.completeNavBarItemOrder
import com.foamplayer.app.constants.defaultSortMode
import com.foamplayer.app.data.mix.Mix
import com.foamplayer.app.data.mix.MixPresets
import com.foamplayer.app.data.mix.MixSanitizer
import com.foamplayer.distant.DistantServer
import kotlin.math.pow

/**
 * Id of the built-in icon pack (no role overrides). The shared source of truth
 * for the settings default and the pack registry, so the data layer does not
 * depend on the ui icon pack module.
 */
const val DEFAULT_ICON_PACK_ID = "default"

/** Id of the default (solid) navbar look, shown as "Default" in the navbar shader picker. */
const val DEFAULT_NAVBAR_PLUGIN_ID = "default"

/** Pack id of the hardcoded Coolicons pack, before it became a built-in plugin. */
private const val LEGACY_COOLICONS_PACK_ID = "coolicons"

/**
 * Pack id of the built-in Coolicons icon plugin: icon plugins resolve their
 * pack id to their plugin namespace (`builtin.<manifest id>`).
 */
const val BUILTIN_COOLICONS_PACK_ID = "builtin.coolicons"

/** Maps icon pack ids persisted by older app versions to their current ids. */
fun normalizeIconPackId(id: String): String = when (id) {
    LEGACY_COOLICONS_PACK_ID -> BUILTIN_COOLICONS_PACK_ID
    else -> id
}

/** Separator between a font bundle's plugin namespace and its font name. */
const val BUNDLE_FONT_SEPARATOR = "#"

/**
 * Splits the `appFont` setting value selecting one font of a font bundle
 * ("namespace#name") into its two parts, or null when it does not select a
 * bundle font.
 */
fun parseBundleFontValue(appFont: String?): Pair<String, String>? =
    appFont?.trim()?.split(BUNDLE_FONT_SEPARATOR, limit = 2)
        ?.takeIf { it.size == 2 && it[0].isNotBlank() && it[1].isNotBlank() }
        ?.let { (namespace, fontName) -> namespace to fontName }

/** Builds the `appFont` value selecting [fontName] from the bundle at [namespace]. */
fun buildBundleFontValue(namespace: String, fontName: String): String =
    "$namespace$BUNDLE_FONT_SEPARATOR$fontName"

/** The complete, validated set of user-configurable application preferences. */
enum class FoamIconStyle(val label: String) {
    SOLID("Solid"),
    OUTLINE("Outline"),
    FLAT("Flat"),
}

/** The weight a font plugin asks the app to render at. */
enum class AppFontWeight(val label: String, val weight: Int) {
    REGULAR("Regular", 400),
    MEDIUM("Medium", 500),
    BOLD("Bold", 700)
}

enum class MarqueeMode(val label: String) {
    PING_PONG("Ping Pong"),
    INFINITE("Infinite")
}

/** Visual style of the full player's seek bar. */
enum class SeekBarStyle(val label: String) {
    NORMAL("Normal"),
    WAVEFORM("Waveform")
}

/**
 * Targets an effect reaches at one full page of separation. The centered page
 * always renders at the identity; these values are interpolated in as a page
 * moves away.
 *
 * [travelFraction] is the page stride relative to SLIDE: 1 is a full slide,
 * 0.5 advances a page in half the finger travel.
 */
@Immutable
data class PlayerPagerEffectSpec(
    val travelFraction: Float,
    val targetScale: Float = 1f,
    val targetOpacity: Float = 1f,
    val targetRotationY: Float = 0f,
    val targetRotationX: Float = 0f
) {
    /** Whether the effect needs a perspective camera. */
    val is3d: Boolean get() = targetRotationY != 0f || targetRotationX != 0f
}

/** Visual effect of the full player's track pager, with its [spec]. */
enum class PlayerPagerEffect(val label: String, val spec: PlayerPagerEffectSpec) {
    SLIDE("Slide", PlayerPagerEffectSpec(travelFraction = 1f)),
    CROSSFADE("Crossfade", PlayerPagerEffectSpec(0.5f, targetOpacity = 0f)),
    DEPTH("Depth", PlayerPagerEffectSpec(0.6f, targetScale = 0.7f, targetOpacity = 0f)),
    FLIP("Flip", PlayerPagerEffectSpec(0.6f, targetOpacity = 0f, targetRotationY = -90f)),
    CUBE("Cube", PlayerPagerEffectSpec(0.6f, targetOpacity = 0f, targetScale = .7f, targetRotationY = 90f)),
    TILT("Tilt", PlayerPagerEffectSpec(.87f, targetOpacity = 0f, targetScale = .88f, targetRotationY = -30f, targetRotationX = 15f)),
}

/** Overall look of the full player: classic art, immersive backdrop, or vinyl. */
enum class PlayerMode(val label: String) {
    NORMAL("Normal"),
    IMMERSIVE("Immersive"),
    VINYL("Vinyl")
}

/** Which color palette the UI renders with; FOLLOW_SYSTEM resolves per system dark mode. */
enum class ThemeMode(val label: String) {
    FOLLOW_SYSTEM("Follow system"),
    DARK("Dark"),
    LIGHT("Light")
}

/** Which visual treatment drives the app-wide and player backgrounds. */
enum class BackgroundMode(val label: String) {
    DYNAMIC("Dynamic"),
    CUSTOM("Custom"),
    GRADIENT("Gradient")
}

/**
 * One draggable color anchor of the gradient background. [offset] is the
 * normalized vertical position on the gradient (0..1); [x] is the dot's
 * normalized horizontal placement in the editor preview (0..1) so dots can be
 * spread out visually — it does not affect the rendered gradient.
 */
@Immutable
data class GradientStop(
    val offset: Float,
    val argb: Int,
    val x: Float = 0.5f
)

// Immutable by construction, but its Set/List/Map fields make it unstable to the
// compiler's inference. This annotation lets every composable receiving AppSettings
// (or screens fed from it) skip when an unrelated preference changes.
@Immutable
data class AppSettings(
    val bitPerfectEnabled: Boolean = true,
    /** Fraction of a track's duration (in %) it must play to count as listened. */
    val listenedThresholdPercent: Int = DEFAULT_LISTENED_THRESHOLD_PERCENT,
    /** Crossfade duration at natural track transitions, in seconds. 0 disables. */
    val normalFadeSeconds: Float = DEFAULT_NORMAL_FADE_SECONDS,
    /** Duration of quick fades on play/pause/seek/skip, in seconds. 0 disables. */
    val quickFadeSeconds: Float = DEFAULT_QUICK_FADE_SECONDS,
    /** Dead air between the end of a track and the start of the next one, in seconds. 0 disables. */
    val silenceBetweenTracksSeconds: Float = DEFAULT_SILENCE_BETWEEN_TRACKS_SECONDS,
    /** Automatically resumes the restored session when the app starts. */
    val resumeOnStartup: Boolean = false,
    /** Automatically resumes playback when an audio output device is connected. */
    val resumeOnDeviceConnected: Boolean = true,
    /** Automatically pauses playback when the audio output device in use is disconnected. */
    val pauseOnDeviceDisconnected: Boolean = true,
    /** Automatically pauses playback when another app takes the audio focus. */
    val pauseOnFocusLoss: Boolean = true,
    /** Automatically resumes playback when the interrupted audio stops and the focus is back. */
    val resumeOnFocusRegain: Boolean = true,
    val libraryFolders: Set<String> = emptySet(),
    /** Connected distant servers (Plex/Jellyfin) and the folders scanned from them. */
    val distantServers: List<DistantServer> = emptyList(),
    /** Preferred variant (style) of the selected icon pack; packs not drawing it fall back to their first. */
    /** Preferred variant (style) per icon pack id; packs not drawing it fall back to their first. */
    val iconStyles: Map<String, FoamIconStyle> = emptyMap(),
    /** Id of the bundled icon pack whose drawables overlay the default icons (see FoamIconPackRegistry). */
    val iconPackId: String = DEFAULT_ICON_PACK_ID,
    /** Namespace of the selected font plugin, or null for the system font. The whole app follows it. */
    val appFont: String? = null,
    val fontScale: Float = DEFAULT_FONT_SCALE,
    val fontWeight: AppFontWeight = AppFontWeight.REGULAR,
    /** Swaps navbar icon variants with selection (see navIconActiveVariant/navIconInactiveVariant). */
    val dynamicNavIcons: Boolean = true,
    /** Navbar icon variant of the selected buttons (Settings > User interface > Icons). */
    val navIconActiveVariant: FoamIconStyle = FoamIconStyle.FLAT,
    /** Navbar icon variant of the unselected buttons. */
    val navIconInactiveVariant: FoamIconStyle = FoamIconStyle.OUTLINE,
    val miniPlayerRounding: Int = 40,
    val fullPlayerRounding: Int = 40,
    val marqueeMode: MarqueeMode = MarqueeMode.PING_PONG,
    val artistSeparators: Set<String> = DEFAULT_SEPARATORS,
    val genreSeparators: Set<String> = DEFAULT_SEPARATORS,
    val automaticColorEnabled: Boolean = true,
    val accentColor: Int = DEFAULT_ACCENT_COLOR,
    /**
     * Blends the current accent color into the app's backgrounds and containers.
     * The base palette is kept; the accent only adds a subtle tint on top, which
     * follows the live (per-track when Automatic Color is on) accent.
     */
    val accentTintEnabled: Boolean = true,
    val playerMode: PlayerMode = PlayerMode.NORMAL,
    /** Effect used when swiping between tracks in the full player. */
    val playerPagerEffect: PlayerPagerEffect = PlayerPagerEffect.TILT,
    val animateSeekBarEnabled: Boolean = false,
    /** Visual style of the full player's seek bar (the mini player keeps the classic bar). */
    val seekBarStyle: SeekBarStyle = SeekBarStyle.NORMAL,
    val autoOpenPlayerEnabled: Boolean = false,
    /** Animated (canvas) album cover in the immersive full player; the sub-toggle allows mobile data. */
    val animatedCoverEnabled: Boolean = false,
    val animatedCoverAllowMobileData: Boolean = false,
    /** Which of the dynamic art / custom image / gradient treatments the backdrops use. */
    val backgroundMode: BackgroundMode = BackgroundMode.GRADIENT,
    /** Content URI of the custom background image ([BackgroundMode.CUSTOM]); null until picked. */
    val customBackgroundUri: String? = null,
    /** Color anchors of the gradient background ([BackgroundMode.GRADIENT]); 1..4 stops. */
    val gradientStops: List<GradientStop> = DefaultGradientStops,
    /**
     * Background blur slider value, 0..100. A perceptual scale rather than a dp
     * radius: the backdrop layers render it through [backgroundBlurRadiusDp].
     */
    val backgroundBlur: Int = DEFAULT_BACKGROUND_BLUR,
    val appBackgroundIntensity: Int = DEFAULT_APP_BACKGROUND_INTENSITY,
    val playerBackgroundIntensity: Int = DEFAULT_PLAYER_BACKGROUND_INTENSITY,
    val forceDynamicBackgroundInCollections: Boolean = true,
    val forceDynamicBackgroundInPlayer: Boolean = true,
    val lyricsProviderOrder: List<PreferredLyricsProvider> = DefaultLyricsProviderOrder,
    val enabledLyricsProviders: Set<PreferredLyricsProvider> = PreferredLyricsProvider.entries.toSet(),
    val lyricsSourceOrder: List<LyricsSource> = DefaultLyricsSourceOrder,
    val enabledLyricsSources: Set<LyricsSource> = LyricsSource.entries.toSet(),
    val lyricsLineBlur: Boolean = false,
    val lyricsWordSyncDisabled: Boolean = false,
    val searchHistory: List<SearchHistoryEntry> = emptyList(),
    val searchInLyrics: Boolean = true,
    val searchInAlbums: Boolean = true,
    val searchInArtists: Boolean = true,
    val searchInTracks: Boolean = true,
    val language: String = "auto",
    val themeMode: ThemeMode = ThemeMode.FOLLOW_SYSTEM,
    val navigationBarMode: NavigationBarMode = NavigationBarMode.ATTACHED,
    val navBarTransparentWhenPlayerOpen: Boolean = false,
    /**
     * Bubble mode of the nav bar: replaces each item's ripple with a
     * semi-transparent pill that slides to the selected item and can be
     * dragged to navigate (Settings > User interface > Navigation bar).
     */
    val navBarBubbleMode: Boolean = true,
    /**
     * Corner radius of the attached navbar's surface, 0..100: 0% is square,
     * 100% is fully round — the selection bubble's radius plus the padding
     * between the bubble and the bar's edges. Only the attached bar follows
     * it; the floating bar's standalone ends stay fully round
     * (Settings > User interface > Navigation bar).
     */
    val navBarRounding: Int = 50,
    /**
     * Namespace of the selected navbar shader plugin ([DEFAULT_NAVBAR_PLUGIN_ID]
     * falls back to the built-in solid look; Settings > User interface > Navigation bar).
     */
    val navbarPlugin: String = DEFAULT_NAVBAR_PLUGIN_ID,
    val navBarPrimaryOrder: List<NavBarItem> = DefaultNavBarPrimaryOrder,
    val navBarPrimaryEnabled: Set<NavBarItem> = DefaultNavBarPrimaryEnabled,
    val navBarSecondaryOrder: List<NavBarItem> = DefaultNavBarSecondaryOrder,
    val navBarSecondaryEnabled: Set<NavBarItem> = DefaultNavBarSecondaryEnabled,
    /**
     * Home page sections in the user's configured order, and which of them are
     * shown (Settings > User interface > Home). The Home screen renders
     * [homeSections] in order, skipping disabled ones.
     */
    val homeSectionOrder: List<HomeSection> = DefaultHomeSectionOrder,
    val enabledHomeSections: Set<HomeSection> = DefaultEnabledHomeSections,
    /** Per-view media list density; views missing from the map fall back to [MediaDensity.ROW_NORMAL]. */
    val mediaDensities: Map<MediaListView, MediaDensity> = emptyMap(),
    /** Per-view media list sort (organisation modal); views missing from the map use [defaultSortMode]. */
    val mediaSortModes: Map<MediaListView, CollectionSortMode> = emptyMap(),
    /** Views whose sort the user has inverted (the organisation modal's "Inverse" checkbox). */
    val mediaSortInverted: Set<MediaListView> = emptySet(),
    /** Hero layout of collection screens; every kind starts as the classic compact header. */
    val collectionLayoutDefault: CollectionHeroLayout = CollectionHeroLayout.Compact,
    val collectionLayoutArtist: CollectionHeroLayout = CollectionHeroLayout.Normal,
    val collectionLayoutAlbum: CollectionHeroLayout = CollectionHeroLayout.Immersive,
    val collectionLayoutPlaylist: CollectionHeroLayout = CollectionHeroLayout.CompactImmersive,
    val onboardingCompleted: Boolean = false,
    /** Checks GitHub for a newer release when the app starts (Settings > About). */
    val autoUpdateCheckEnabled: Boolean = true,
    val discordPresenceEnabled: Boolean = false,
    val discordOnlineArt: Boolean = true,
    val lastFmScrobblingEnabled: Boolean = false,
    val libreFmScrobblingEnabled: Boolean = false,
    val listenBrainzScrobblingEnabled: Boolean = false,
    /** Sends a now-playing update when the track changes, alongside scrobbles. */
    val scrobbleNowPlayingEnabled: Boolean = true,
    val scrobbleOnlyFirstArtist: Boolean = true,
    /** Resolves a picture for the library's artists from Spotify (Settings > Library scan). */
    val artistImageResolveEnabled: Boolean = true,
    /**
     * How many artist pictures the on-demand cache keeps (0-50). A picture is
     * resolved when its artist page is opened, and the least-recently visited
     * image is evicted once the cache is full. Pictures resolved by the
     * "resolve all artists" scan are exempt from this limit.
     */
    val artistImageCacheLimit: Int = DEFAULT_ARTIST_IMAGE_CACHE_LIMIT,
    /** Gates the scan button that bulk-resolves every library artist (Settings > Library). */
    val artistImageResolveAllEnabled: Boolean = false,
    /**
     * Shows the app's own player over the lock screen while a song is playing:
     * waking the phone presents the lock-screen player instead of the system
     * lock screen (requires the system "Full-screen intent" permission).
     */
    val displayOnLockScreen: Boolean = false,
    /** Fast lock screen after 5sec. Only meaningful with [displayOnLockScreen]. */
    val fastLockScreenEnabled: Boolean = true,
    val notificationButtonLeft: NotificationExtraButton = NotificationExtraButton.SCORE,
    val notificationButtonRight: NotificationExtraButton = NotificationExtraButton.CLOSE,
    /** Complete DSP chain state (EQ, tone, balance, volume), serialized by [DspPersistence]. */
    val dspStateSerialized: String = "",
    /** User-saved EQ presets, serialized by [DspPersistence]. */
    val dspUserPresets: String = "",
    /** EQ preset assignments (track/album/playlist/device), serialized by [PresetAssignments]. */
    val dspAssignments: String = "",
    /** Per-output-device audio configuration, keyed by device id. */
    val deviceAudioConfigs: Map<String, DeviceAudioConfig> = emptyMap(),
    /**
     * The user's "Play on" routing pick: an AudioOutputDevice id, "this_device"
     * (pin the phone's local outputs), or null for the platform's default
     * routing. Persisted so the route survives process restarts.
     */
    val preferredOutputDeviceId: String? = null,
    /** User-created recommendation mixes; built-in presets live in [MixPresets]. */
    val customMixes: List<Mix> = emptyList(),
    /** Id of the selected preset or custom mix. */
    val selectedMixId: String = MixPresets.DEFAULT_PRESET_ID
) {
    /**
     * Items of the main bar, in the user's configured order. Includes the [NavBarItem.MORE]
     * positional marker (the toggle itself is only rendered while the second bar is non-empty).
     */
    val primaryNavBarItems: List<NavBarItem>
        get() = navBarPrimaryOrder.filter { it == NavBarItem.MORE || it in navBarPrimaryEnabled }

    /** Enabled items of the second bar (the row the "more" button reveals). */
    val secondaryNavBarItems: List<NavBarItem> get() = navBarSecondaryOrder.filter { it in navBarSecondaryEnabled }

    /** The [HomeSection]s shown on the Home page, in the user's configured order. */
    val homeSections: List<HomeSection>
        get() = homeSectionOrder.filter { it in enabledHomeSections }

    /** The [MediaDensity] remembered by [view]; every view starts as the classic row. */
    fun mediaDensity(view: MediaListView): MediaDensity = mediaDensities[view] ?: MediaDensity.ROW_NORMAL

    /** The preferred variant remembered for icon pack [id]; packs without one start at FLAT. */
    fun iconStyleFor(id: String): FoamIconStyle = iconStyles[id] ?: FoamIconStyle.FLAT

    /** The [DeviceAudioConfig] remembered by [deviceId]; unknown devices start at defaults. */
    fun deviceAudioConfig(deviceId: String?): DeviceAudioConfig =
        if (deviceId == null) DeviceAudioConfig() else deviceAudioConfigs[deviceId] ?: DeviceAudioConfig()

    /** The [CollectionSortMode] remembered by [view]; every view starts at its [defaultSortMode]. */
    fun mediaSortMode(view: MediaListView): CollectionSortMode =
        mediaSortModes[view] ?: view.defaultSortMode()

    /** Whether [view]'s sort order is inverted (the organisation modal's "Inverse" checkbox). */
    fun mediaSortIsInverted(view: MediaListView): Boolean = view in mediaSortInverted

    /**
     * The hero layout configured for [target]: album detail pages use the Album
     * value, playlist detail pages the Playlist value, the artist page the
     * Artist value, and every other collection (genres, years, folders, all
     * tracks, the "list of lists" screens) the Default value. Playlists are
     * identified by their detail route, so no CollectionKind member is needed.
     */
    fun collectionHeroLayout(target: CollectionHeroTarget): CollectionHeroLayout = when (target) {
        CollectionHeroTarget.Album -> collectionLayoutAlbum
        CollectionHeroTarget.Artist -> collectionLayoutArtist
        CollectionHeroTarget.Playlist -> collectionLayoutPlaylist
        CollectionHeroTarget.Default -> collectionLayoutDefault
    }

    fun sanitized(): AppSettings {
        // The "more" toggle is never a switchable item; its visibility is derived
        // from the second bar's content.
        val primaryEnabled = navBarPrimaryEnabled.filter { it in AllNavBarScreenItems }.toSet()
        val secondaryEnabled = navBarSecondaryEnabled.filter { it in AllNavBarScreenItems }.toSet()

        // The settings entry must exist in at least one of the two bars.
        val finalPrimaryEnabled =
            if (NavBarItem.SETTINGS in primaryEnabled || NavBarItem.SETTINGS in secondaryEnabled) {
                primaryEnabled
            } else {
                primaryEnabled + NavBarItem.SETTINGS
            }

        // At least one Home section must remain, so the page never goes blank.
        val finalEnabledSections =
            if (enabledHomeSections.isEmpty()) setOf(HomeSection.RANDOM_TRACKS) else enabledHomeSections

        val sanitizedMixes = MixSanitizer.sanitizeMixes(customMixes)

        return copy(
            libraryFolders = libraryFolders.map(String::trim).filter(String::isNotEmpty).toSet(),
            distantServers = distantServers
                .filter { it.id.isNotBlank() && (!it.type.requiresBaseUrl || it.baseUrl.isNotBlank()) }
                .distinctBy { it.id },
            listenedThresholdPercent = listenedThresholdPercent.coerceIn(
                MIN_LISTENED_THRESHOLD_PERCENT,
                MAX_LISTENED_THRESHOLD_PERCENT
            ),
            normalFadeSeconds = normalFadeSeconds.coerceIn(MIN_NORMAL_FADE_SECONDS, MAX_NORMAL_FADE_SECONDS),
            quickFadeSeconds = quickFadeSeconds.coerceIn(MIN_QUICK_FADE_SECONDS, MAX_QUICK_FADE_SECONDS),
            silenceBetweenTracksSeconds = silenceBetweenTracksSeconds.coerceIn(
                MIN_SILENCE_BETWEEN_TRACKS_SECONDS,
                MAX_SILENCE_BETWEEN_TRACKS_SECONDS
            ),
            miniPlayerRounding = miniPlayerRounding.coerceIn(MIN_ROUNDING, MAX_ROUNDING),
            fullPlayerRounding = fullPlayerRounding.coerceIn(MIN_ROUNDING, MAX_ROUNDING),
            navBarRounding = navBarRounding.coerceIn(MIN_ROUNDING, MAX_ROUNDING),
            artistImageCacheLimit = artistImageCacheLimit.coerceIn(
                MIN_ARTIST_IMAGE_CACHE_LIMIT,
                MAX_ARTIST_IMAGE_CACHE_LIMIT
            ),
            backgroundBlur = backgroundBlur.coerceIn(MIN_BACKGROUND_BLUR, MAX_BACKGROUND_BLUR),
            appBackgroundIntensity = appBackgroundIntensity.coerceIn(
                MIN_DYNAMIC_BACKGROUND_INTENSITY,
                MAX_DYNAMIC_BACKGROUND_INTENSITY
            ),
            playerBackgroundIntensity = playerBackgroundIntensity.coerceIn(
                MIN_DYNAMIC_BACKGROUND_INTENSITY,
                MAX_DYNAMIC_BACKGROUND_INTENSITY
            ),
            gradientStops = gradientStops.sanitizedGradientStops(),
            artistSeparators = artistSeparators.normalizedSeparators(),
            genreSeparators = genreSeparators.normalizedSeparators(),
            navBarPrimaryOrder = completeNavBarItemOrder(navBarPrimaryOrder, DefaultNavBarPrimaryOrder),
            navBarPrimaryEnabled = finalPrimaryEnabled,
            navBarSecondaryOrder = completeNavBarItemOrder(navBarSecondaryOrder, DefaultNavBarSecondaryOrder),
            navBarSecondaryEnabled = secondaryEnabled,
            appFont = appFont?.trim()?.takeIf { it.isNotEmpty() },
            fontScale = fontScale.takeIf { it.isFinite() }
                ?.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
                ?: DEFAULT_FONT_SCALE,
            customMixes = sanitizedMixes,
            selectedMixId = MixSanitizer.sanitizeSelected(selectedMixId, sanitizedMixes)
        )
    }

    companion object {
        // 0xFFFF5252 (the app's existing default red) as a signed ARGB Int.
        const val DEFAULT_ACCENT_COLOR = -44_462
        const val MIN_LISTENED_THRESHOLD_PERCENT = 0
        const val MAX_LISTENED_THRESHOLD_PERCENT = 100
        const val DEFAULT_LISTENED_THRESHOLD_PERCENT = 50
        const val MIN_ARTIST_IMAGE_CACHE_LIMIT = 0
        const val MAX_ARTIST_IMAGE_CACHE_LIMIT = 50
        const val DEFAULT_ARTIST_IMAGE_CACHE_LIMIT = 20
        const val MIN_ROUNDING = 0
        const val MAX_ROUNDING = 100
        const val MIN_BACKGROUND_BLUR = 0
        const val MAX_BACKGROUND_BLUR = 100
        const val DEFAULT_BACKGROUND_BLUR = 50

        const val MIN_FONT_SCALE = 0.85f
        const val MAX_FONT_SCALE = 1.15f
        const val DEFAULT_FONT_SCALE = 1f

        const val BACKGROUND_BLUR_MAX_DP = 100f

        /**
         * Exponent of the blur slider's percent->radius curve: the rendered
         * radius is [BACKGROUND_BLUR_MAX_DP] * (percent/100) ^ this. Above 1 it
         * bends the curve toward the bottom of the scale, giving the subtle
         * radii finer slider steps than the linear 1% = 1dp map. Tuned so the
         * curve stays VISIBLE at the low end: 10% ≈ 5dp (a squared curve's 1dp
         * there read as "no blur at all"), 20% ≈ 12dp, 50% ≈ 41dp, 90% ≈ 87dp.
         */
        private const val BACKGROUND_BLUR_CURVE_EXPONENT = 1.3f

        /**
         * Maps the stored background-blur percentage (0..100, the slider's
         * value) to the Gaussian radius, in dp, the backdrop layers render with.
         *
         * A power curve through the origin rather than linear: the visual
         * distance between two radii is not proportional to their difference —
         * the first few dp carry the whole sharp-to-blurred transition, while
         * anything past ~60dp only marginally deepens an already-destroyed
         * image. The [BACKGROUND_BLUR_CURVE_EXPONENT] exponent spends more of
         * the slider on the subtle end (10% ≈ 5dp, 20% ≈ 12dp, 50% ≈ 41dp)
         * without a floor radius: 0 is a hard zero (no blur modifier at all)
         * and the first few percent are a genuine near-sharp whisper rather
         * than a dead zone.
         */
        fun backgroundBlurRadiusDp(blurPercent: Int): Float {
            if (blurPercent <= MIN_BACKGROUND_BLUR) return 0f
            val t = blurPercent.coerceAtMost(MAX_BACKGROUND_BLUR) / 100f
            return BACKGROUND_BLUR_MAX_DP * t.pow(BACKGROUND_BLUR_CURVE_EXPONENT)
        }

        const val MIN_DYNAMIC_BACKGROUND_INTENSITY = 0
        const val MAX_DYNAMIC_BACKGROUND_INTENSITY = 100
        const val DEFAULT_APP_BACKGROUND_INTENSITY = 50
        const val DEFAULT_PLAYER_BACKGROUND_INTENSITY = 80
        const val MIN_GRADIENT_STOPS = 1
        const val MAX_GRADIENT_STOPS = 4

        /**
         * The out-of-box gradient: three vibrant anchors (magenta -> purple ->
         * teal, colors from the picker's [com.foamplayer.app.ui.modals.DefaultStopPalette])
         * spread down the field and staggered in X so the editor's dots don't
         * overlap out of the box.
         */
        val DefaultGradientStops = listOf(
            GradientStop(0.1f, 0xFFFF2D55.toInt(), 0.3f), // vivid magenta
            GradientStop(0.5f, 0xFFAF52DE.toInt(), 0.7f), // vibrant purple
            GradientStop(0.9f, 0xFF00C7BE.toInt(), 0.5f) // vivid teal
        )

        const val MIN_NORMAL_FADE_SECONDS = 0f
        const val MAX_NORMAL_FADE_SECONDS = 15f
        const val DEFAULT_NORMAL_FADE_SECONDS = 5f
        const val MIN_QUICK_FADE_SECONDS = 0f
        const val MAX_QUICK_FADE_SECONDS = 1f
        const val DEFAULT_QUICK_FADE_SECONDS = 0.2f

        /** Silence-gap range: 0 disables the gap entirely, 5 s is the longest. */
        const val MIN_SILENCE_BETWEEN_TRACKS_SECONDS = 0f
        const val MAX_SILENCE_BETWEEN_TRACKS_SECONDS = 5f
        const val DEFAULT_SILENCE_BETWEEN_TRACKS_SECONDS = 0f

        val DEFAULT_SEPARATORS = setOf(";", ",")
    }
}

private fun Set<String>.normalizedSeparators(): Set<String> =
    map(String::trim).filter(String::isNotEmpty).toSet().ifEmpty { AppSettings.DEFAULT_SEPARATORS }

/** Clamps every position, drops malformed stops and caps the list at [AppSettings.MAX_GRADIENT_STOPS]. */
private fun List<GradientStop>.sanitizedGradientStops(): List<GradientStop> {
    val cleaned = filter { it.offset.isFinite() && it.x.isFinite() }
        .map { GradientStop(it.offset.coerceIn(0f, 1f), it.argb, it.x.coerceIn(0f, 1f)) }
        .distinct()
        .take(AppSettings.MAX_GRADIENT_STOPS)
    return cleaned.ifEmpty { AppSettings.DefaultGradientStops }
}
