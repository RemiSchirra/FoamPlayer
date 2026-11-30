package com.foamplayer.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.constants.CollectionHeroLayout
import com.foamplayer.app.data.settings.DEFAULT_ICON_PACK_ID
import com.foamplayer.app.data.settings.DEFAULT_NAVBAR_PLUGIN_ID
import com.foamplayer.app.data.settings.FoamIconStyle
import com.foamplayer.app.ui.components.CollectionHeroImmersiveFadeStartFraction
import com.foamplayer.app.ui.components.CollectionHeroImmersiveListTopPadding
import com.foamplayer.app.ui.components.CollectionHeroImmersiveParallaxFactor
import com.foamplayer.app.ui.components.CollectionHeroImmersiveScrollScale
import com.foamplayer.app.ui.components.CollectionHeroOverscrollMaxStretch
import com.foamplayer.app.ui.components.CollectionHeroStatusBarScrimAlpha
import com.foamplayer.app.ui.components.CollectionHeroStatusBarScrimExtraHeight
import com.foamplayer.app.ui.components.CollectionScrollTopBar
import com.foamplayer.app.ui.components.CollectionTopBarIcon
import com.foamplayer.app.ui.components.CollectionTopBarRowHorizontalPadding
import com.foamplayer.app.ui.components.CollectionTopBarRowVerticalPadding
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamSliderItem
import com.foamplayer.app.ui.components.FoamSwitch
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.components.LocalCollectionTopBarScrollFraction
import com.foamplayer.app.ui.components.PluginImageContent
import com.foamplayer.app.ui.components.collectionHeroImmersiveArtworkHeight
import com.foamplayer.app.ui.components.collectionHeroImmersiveHeight
import com.foamplayer.app.ui.components.collectionListTopFade
import com.foamplayer.app.ui.components.rememberCollectionHeroOverscroll
import com.foamplayer.app.ui.components.rememberCollectionScrollFraction
import com.foamplayer.app.ui.components.rememberCollectionScrollTopBarTitleStart
import com.foamplayer.app.ui.components.rememberPluginImage
import com.foamplayer.app.ui.iconpacks.FoamIconPack
import com.foamplayer.app.ui.iconpacks.InstalledIconPack
import com.foamplayer.app.ui.iconpacks.rememberInstalledIconPack
import com.foamplayer.app.ui.modals.FoamBottomModal
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamIconRole
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.foamSurfaceVariant
import com.foamplayer.app.ui.theme.rememberFoamIcons
import com.foamplayer.app.ui.theme.rememberPackRoleIcon
import com.foamplayer.app.ui.theme.rememberBundleFontFamily
import com.foamplayer.app.ui.theme.rememberPluginFontFamily
import com.foamplayer.app.data.settings.buildBundleFontValue
import com.foamplayer.app.data.settings.parseBundleFontValue
import com.foamplayer.plugins.InstalledPlugin
import com.foamplayer.plugins.PluginFonts
import com.foamplayer.plugins.PluginImage
import com.foamplayer.plugins.PluginKind
import com.foamplayer.plugins.PluginPreview
import com.foamplayer.plugins.PluginSetting
import com.foamplayer.plugins.PluginSettingType
import com.foamplayer.plugins.PluginValues
import kotlinx.coroutines.launch

/** Alpha of fallback icons (roles the pack does not draw) in the preview grid. */
private const val FallbackIconAlpha = 0.45f

/** Side of the identity icon in the hero's identity row (icon + title + toggle). */
private val PluginIdentityIconSize = 48.dp

/** Centered slot for vector plugin images in the hero artwork. */
private val PluginHeroVectorSlot = 96.dp

/**
 * Outcome of a manual update check. A null [version] means the plugin is up
 * to date; the strings resolve at display time via [stringResource].
 */
private data class UpdateCheckResult(val version: String?)

/**
 * One plugin's page, styled after the compact-immersive collection heroes:
 * the plugin's artwork bleeds under the status bar with a bottom fade, a
 * parallax + scale-up + fade-out while the page scrolls and a rubber-band
 * stretch on overscroll. Below the artwork sit the identity row (icon, title,
 * built-in badge and the enable toggle), the info chips, the description
 * card, the gallery and then the author parameters, live preview, license,
 * update check and removal. Selection always writes the normal setting
 * (`iconPack` / `appFont`) plus the plugin's secondary values.
 */
@Composable
fun PluginDetailScreen(
    namespace: String,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val plugins by viewModel.plugins.collectAsState()
    val plugin = plugins.firstOrNull { it.namespace == namespace }
    val scope = rememberCoroutineScope()
    var showRemove by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var updatePreview by remember { mutableStateOf<PluginPreview?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var checkResult by remember { mutableStateOf<UpdateCheckResult?>(null) }

    if (plugin == null) {
        SettingsPage(title = stringResource(R.string.plugins), onBack = onBack) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = SettingsHeaderZoneHeight + FoamDimens.paddingLarge,
                    bottom = LocalBottomBarClearance.current
                )
            ) {
                item {
                    BasicText(
                        text = stringResource(R.string.plugin_missing),
                        style = FoamTheme.typography.body,
                        modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)
                    )
                }
            }
        }
        return
    }

    val inUse = pluginInUse(
        plugin = plugin,
        kind = plugin.kind,
        iconPackId = settings.iconPackId,
        appFont = settings.appFont,
        navbarPlugin = settings.navbarPlugin
    )
    val toggleEnabled: (Boolean) -> Unit = { enabled ->
        scope.launch {
            // Disabling a selected plugin falls back to the default look first.
            if (!enabled && inUse) {
                when (plugin.kind) {
                    PluginKind.FONT -> viewModel.useSystemFont()
                    PluginKind.FONT_BUNDLE -> viewModel.useSystemFont()
                    PluginKind.ICONS -> viewModel.setIconPack(DEFAULT_ICON_PACK_ID)
                    PluginKind.NAVBAR -> viewModel.setNavBarPlugin(DEFAULT_NAVBAR_PLUGIN_ID)
                    else -> Unit
                }
            }
            viewModel.setPluginEnabled(plugin, enabled)
        }
    }
    // A bundle's hero previews the font the app font value selects, or the
    // bundle's first font when none is selected.
    val bundleFontName = if (plugin.kind == PluginKind.FONT_BUNDLE) {
        parseBundleFontValue(settings.appFont)
            ?.takeIf { it.first == plugin.namespace }
            ?.second
            ?: plugin.manifest.bundles.keys.firstOrNull()
    } else {
        null
    }
    val iconPack = if (plugin.kind == PluginKind.ICONS) rememberInstalledIconPack(plugin) else null
    val fontFamily = when (plugin.kind) {
        PluginKind.FONT -> rememberPluginFontFamily(plugin)
        PluginKind.FONT_BUNDLE -> rememberBundleFontFamily(plugin, bundleFontName)
        else -> null
    }
    // Resource lookups stay out of composition; the context here is only
    // handed to PluginFonts.resolve, not used to query resources.
    val fontContext = LocalContext.current
    val fontWarnings = remember(fontContext, plugin.namespace, plugin.fingerprint) {
        when (plugin.kind) {
            PluginKind.FONT -> PluginFonts.resolve(fontContext, plugin).warnings
            // A bundle font that did not load is simply not offered below;
            // surface it as a warning instead of failing the whole plugin.
            PluginKind.FONT_BUNDLE -> PluginFonts.bundleNames(plugin)
                .filterNot { it in bundleFontOffering(plugin, fontContext) }
                .map { "The font '$it' could not be loaded" }
            else -> emptyList()
        }
    }

    // The hero images are resolved here, at screen level, so their loading
    // does not depend on the artwork layer's own composition, and the layer
    // gets told when they arrive (see [PluginHeroArtwork]).
    val bannerImage = rememberPluginImage(plugin, plugin.manifest.banner)
    val heroIconImage = rememberPluginImage(plugin, plugin.manifest.icon)

    val listState = rememberLazyListState()
    val heroOverscroll = rememberCollectionHeroOverscroll()
    val density = LocalDensity.current
    val statusBarHeightPx = WindowInsets.statusBars.getTop(density)
    val statusBarHeight = with(density) { statusBarHeightPx.toDp() }
    val heroHeight = collectionHeroImmersiveHeight(CollectionHeroLayout.CompactImmersive)
    // The artwork self-offsets under the status bar; this is its visible
    // height inside the page's (status-bar-padded) space. The artwork fades
    // out fully once the list has scrolled this far.
    val heroVisiblePx = with(density) { (heroHeight - statusBarHeight).roundToPx() }.coerceAtLeast(1)
    // Height of the hero's own region inside the list's first item: the
    // artwork's visible height plus the gap before the identity row. It lives
    // in the item (not the content padding) so the artwork's parallax + fade
    // are driven by this region actually scrolling out of the list.
    val heroRegionHeight = heroHeight - statusBarHeight + CollectionHeroImmersiveListTopPadding
    var listTopYInRootPx by remember { mutableFloatStateOf(Float.NaN) }
    val heroScrollOffsetPx: () -> Int = {
        if (listState.firstVisibleItemIndex == 0) {
            listState.firstVisibleItemScrollOffset
        } else {
            // The hero has fully scrolled away.
            heroVisiblePx
        }
    }
    val titleStart = rememberCollectionScrollTopBarTitleStart(
        listTopInRootPx = { listTopYInRootPx },
        scrollOffsetPx = heroScrollOffsetPx,
        isFirstItemVisible = { listState.firstVisibleItemIndex == 0 }
    )
    val topBarFraction = rememberCollectionScrollFraction(
        listState = listState,
        gridState = null,
        useGrid = false,
        titleFadeStartPx = titleStart.startPx
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Hero artwork layer behind the list; the identity block below it is
        // the list's own leading item.
        // Keyed on the loaded images: when one arrives the whole artwork (and
        // its offscreen graphics layer) is rebuilt, so it can never keep
        // showing a stale recording with the letter fallback until a scroll
        // forces a redraw.
        key(bannerImage, heroIconImage) {
            PluginHeroArtwork(
                scrollOffsetPx = heroScrollOffsetPx,
                overscrollPx = heroOverscroll.pullPx
            ) {
                PluginHeroArtworkContent(
                    plugin = plugin,
                    banner = bannerImage,
                    iconImage = heroIconImage,
                    iconPack = iconPack,
                    fontFamily = fontFamily
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FoamDimens.paddingMedium)
                .nestedScroll(heroOverscroll.connection)
                .collectionListTopFade()
                .onGloballyPositioned { listTopYInRootPx = it.positionInRoot().y },
            contentPadding = PaddingValues(
                bottom = LocalBottomBarClearance.current
            )
        ) {
            item {
                // The hero's own region: scrolling it out drives the artwork's
                // parallax + fade (see [PluginHeroArtwork]).
                Spacer(modifier = Modifier.height(heroRegionHeight))
                PluginHeroHeader(
                    plugin = plugin,
                    iconPack = iconPack,
                    fontFamily = fontFamily,
                    fontWarnings = fontWarnings,
                    onEnabledChange = toggleEnabled,
                    onTitleTopPx = titleStart.onTitleTopPx
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            if (plugin.manifest.description.isNotEmpty()) {
                item {
                    FoamCard(modifier = Modifier.fillMaxWidth()) {
                        BasicText(
                            text = plugin.manifest.description,
                            style = FoamTheme.typography.body,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(FoamDimens.paddingMedium)
                        )
                    }
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            }

            if (plugin.manifest.gallery.isNotEmpty()) {
                item {
                    PluginGallery(plugin)
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            }

            item {
                SettingsActionButton(
                    label = when {
                        inUse -> stringResource(R.string.plugin_in_use)
                        plugin.kind == PluginKind.ICONS -> stringResource(R.string.plugin_use_icons)
                        plugin.kind == PluginKind.NAVBAR -> stringResource(R.string.plugin_use_navbar)
                        else -> stringResource(R.string.plugin_use_font)
                    },
                    enabled = !inUse,
                    onClick = {
                        scope.launch {
                            // A disabled plugin becomes available again when used.
                            viewModel.setPluginEnabled(plugin, true)
                            when (plugin.kind) {
                                PluginKind.ICONS -> viewModel.useIconPlugin(plugin)
                                PluginKind.FONT -> viewModel.useFontPlugin(plugin)
                                // Using a bundle selects its first font; the
                                // font picker switches between the fonts.
                                PluginKind.FONT_BUNDLE -> viewModel.useBundleFontPlugin(
                                    plugin,
                                    plugin.manifest.bundles.keys.firstOrNull() ?: return@launch
                                )
                                PluginKind.NAVBAR -> viewModel.setNavBarPlugin(plugin.namespace)
                                else -> Unit
                            }
                        }
                    }
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            if (plugin.kind == PluginKind.ICONS && iconPack is InstalledIconPack) {
                item {
                    val preferredStyle = settings.iconStyleFor(plugin.namespace)
                    val effective = iconPack.effectiveVariant(preferredStyle)
                    BasicText(
                        text = stringResource(R.string.plugin_live_preview),
                        style = FoamTheme.typography.titleMedium
                    )
                    if (iconPack.variants.size > 1) {
                        Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(FoamDimens.spacingTiny)
                        ) {
                            iconPack.variants.forEach { variant ->
                                PackVariantPill(
                                    variant = variant,
                                    icon = rememberPackRoleIcon(iconPack, variant, FoamIconRole.PLAY),
                                    isSelected = variant == effective,
                                    onSelected = {
                                        scope.launch {
                                            viewModel.setIconStyleFor(plugin.namespace, variant)
                                        }
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    IconPreviewCard(iconPack, effective)
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            }

            if (plugin.kind == PluginKind.FONT) {
                item {
                    BasicText(
                        text = stringResource(R.string.plugin_live_preview),
                        style = FoamTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    FontPreviewCard(fontFamily)
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            }

            // A font bundle previews the selected font and lists its fonts:
            // each font's name is rendered with that font's own file, and
            // tapping it selects it as the app font.
            if (plugin.kind == PluginKind.FONT_BUNDLE) {
                item {
                    BasicText(
                        text = stringResource(R.string.plugin_live_preview),
                        style = FoamTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    FontPreviewCard(fontFamily)
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
                item {
                    BasicText(
                        text = stringResource(R.string.plugin_fonts_in_bundle),
                        style = FoamTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    FoamCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            bundleFontOffering(plugin, fontContext).forEachIndexed { index, fontName ->
                                if (index > 0) SettingsSectionDivider()
                                BundleFontRow(
                                    bundle = plugin,
                                    fontName = fontName,
                                    fontFamily = rememberBundleFontFamily(plugin, fontName),
                                    selected = settings.appFont ==
                                        buildBundleFontValue(plugin.namespace, fontName),
                                    showBundleName = false,
                                    onClick = {
                                        scope.launch {
                                            viewModel.useBundleFontPlugin(plugin, fontName)
                                        }
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            }

            if (plugin.manifest.settings.isNotEmpty()) {
                item {
                    BasicText(
                        text = stringResource(R.string.plugin_parameters),
                        style = FoamTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    FoamCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            plugin.manifest.settings.forEachIndexed { index, setting ->
                                if (index > 0) SettingsSectionDivider()
                                PluginSettingRow(
                                    setting = setting,
                                    value = plugin.effectiveParameters[setting.key],
                                    onChange = { value ->
                                        scope.launch {
                                            viewModel.setPluginParameter(plugin, setting.key, value)
                                        }
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            }

            item {
                PluginInfoCard(
                    title = stringResource(R.string.plugin_info),
                    lines = buildList {
                        add(stringResource(R.string.plugin_kind, plugin.kind.label))
                        add(stringResource(R.string.plugin_version, plugin.manifest.version))
                        add(stringResource(R.string.plugin_source, plugin.source.label()))
                        add(stringResource(R.string.plugin_installed_files, plugin.manifest.referencedAssets().size))
                        plugin.manifest.license?.let {
                            add(stringResource(R.string.plugin_license, it))
                        }
                        plugin.manifest.licenseUrl?.let {
                            add(it)
                        }
                    }
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item {
                if (!plugin.isBuiltIn) {
                    val pendingUpdate = plugin.update
                    if (pendingUpdate != null) {
                        BasicText(
                            text = stringResource(
                                R.string.plugin_update_available,
                                pendingUpdate.version ?: plugin.manifest.version
                            ),
                            style = FoamTheme.typography.body.copy(color = FoamTheme.colors.bitPerfectActive)
                        )
                        Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                        SettingsActionButton(
                            label = stringResource(R.string.plugin_update_install),
                            onClick = {
                                scope.launch {
                                    val result = viewModel.preparePluginUpdate(plugin)
                                    result.onSuccess { updatePreview = it }
                                        .onFailure { message = it.message }
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                    }
                    SettingsActionButton(
                        label = if (checking) stringResource(R.string.plugin_checking)
                        else stringResource(R.string.plugin_check_updates),
                        enabled = !checking,
                        onClick = {
                            checking = true
                            message = null
                            checkResult = null
                            scope.launch {
                                val update = viewModel.checkPluginUpdate(plugin, force = true)
                                checking = false
                                checkResult = UpdateCheckResult(update?.version)
                            }
                        }
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                    SettingsActionButton(
                        label = stringResource(R.string.plugin_remove),
                        onClick = { showRemove = true }
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                }
                message?.let {
                    BasicText(
                        text = it,
                        style = FoamTheme.typography.caption,
                        modifier = Modifier.padding(vertical = FoamDimens.spacingSmall)
                    )
                }
                checkResult?.let { result ->
                    BasicText(
                        text = if (result.version == null) {
                            stringResource(R.string.plugin_up_to_date)
                        } else {
                            stringResource(R.string.plugin_update_available, result.version)
                        },
                        style = FoamTheme.typography.caption,
                        modifier = Modifier.padding(vertical = FoamDimens.spacingSmall)
                    )
                }
            }
        }

        // Scroll top bar: the plugin's name fades in as the hero scrolls away.
        CollectionScrollTopBar(
            title = plugin.manifest.name,
            fraction = topBarFraction,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Floating back button over the hero artwork.
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            CompositionLocalProvider(LocalCollectionTopBarScrollFraction provides topBarFraction) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = CollectionTopBarRowHorizontalPadding,
                            vertical = CollectionTopBarRowVerticalPadding
                        )
                ) {
                    CollectionTopBarIcon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        onClick = onBack
                    )
                }
            }
        }
    }

    if (showRemove) {
        FoamBottomModal(visible = true, onDismissRequest = { showRemove = false }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                BasicText(
                    text = stringResource(R.string.plugin_remove_title, plugin.manifest.name),
                    style = FoamTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                BasicText(
                    text = stringResource(R.string.plugin_remove_desc),
                    style = FoamTheme.typography.body
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                SettingsActionButton(
                    label = stringResource(R.string.plugin_remove),
                    onClick = {
                        showRemove = false
                        val wasIcon = settings.iconPackId == plugin.namespace
                        // A font bundle stays in use while the app font value
                        // selects it, regardless of the active font.
                        val wasFont = settings.appFont == plugin.namespace ||
                            parseBundleFontValue(settings.appFont)?.first == plugin.namespace
                        val wasNavbar = settings.navbarPlugin == plugin.namespace
                        scope.launch {
                            if (viewModel.removePlugin(plugin)) {
                                if (wasIcon) viewModel.setIconPack(DEFAULT_ICON_PACK_ID)
                                if (wasFont) viewModel.useSystemFont()
                                if (wasNavbar) viewModel.setNavBarPlugin(DEFAULT_NAVBAR_PLUGIN_ID)
                                onBack()
                            }
                        }
                    }
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                SettingsActionButton(
                    label = stringResource(R.string.cancel),
                    onClick = { showRemove = false },
                    accent = false
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
            }
        }
    }

    updatePreview?.let { staged ->
        PluginPreviewSheet(
            preview = staged,
            onDismiss = { updatePreview = null },
            onInstall = {
                scope.launch {
                    viewModel.installPlugin(staged)
                    updatePreview = null
                }
            }
        )
    }
}

/**
 * The plugin page's hero artwork: the compact-immersive collection treatment
 * without shared-element flights — a full-bleed image offset under the status
 * bar, a bottom fade, parallax + scale-up + fade-out while the page scrolls
 * and a rubber-band stretch (anchored at the top) on overscroll. A subtle
 * scrim keeps the status-bar icons readable over bright artwork.
 */
@Composable
private fun PluginHeroArtwork(
    scrollOffsetPx: () -> Int,
    overscrollPx: () -> Float,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val statusBarHeightPx = WindowInsets.statusBars.getTop(density)
    val statusBarHeight = with(density) { statusBarHeightPx.toDp() }
    val heroHeight = collectionHeroImmersiveHeight(CollectionHeroLayout.CompactImmersive)
    val artworkHeight = collectionHeroImmersiveArtworkHeight(CollectionHeroLayout.CompactImmersive)
    // The artwork bleeds below the hero's layout height; rescale the fade's
    // start so it still begins at the same absolute height.
    val fadeStartFraction = heroHeight.value * CollectionHeroImmersiveFadeStartFraction /
            artworkHeight.value
    val heroVisiblePx = with(density) { (heroHeight - statusBarHeight).roundToPx() }.coerceAtLeast(1)
    val artworkHeightPx = with(density) { artworkHeight.roundToPx() }
    // 0 at rest, 1 once the hero has scrolled its own visible height away.
    val scrollProgress: () -> Float = {
        (scrollOffsetPx().toFloat() / heroVisiblePx).coerceIn(0f, 1f)
    }
    val parallaxShiftPx: () -> Float = {
        scrollOffsetPx() * CollectionHeroImmersiveParallaxFactor
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(artworkHeight)
            .offset { IntOffset(0, -statusBarHeightPx) }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(artworkHeight)
                .graphicsLayer {
                    val progress = scrollProgress()
                    translationY = -parallaxShiftPx()
                    val scale = 1f + progress * CollectionHeroImmersiveScrollScale
                    // Overscroll stretch (rubber-band), anchored at the artwork's top.
                    val pull = overscrollPx()
                    val stretch = if (pull > 0f) {
                        val p = pull / artworkHeightPx
                        CollectionHeroOverscrollMaxStretch * p / (1f + p)
                    } else {
                        0f
                    }
                    transformOrigin = TransformOrigin(0.5f, if (stretch > 0f) 0f else 0.5f)
                    scaleX = scale
                    scaleY = scale + stretch
                    alpha = 1f - progress
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    // The image's bottom dissolves into the page background.
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Black,
                            fadeStartFraction to Color.Black,
                            1f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
                .foamSurfaceVariant(),
            contentAlignment = Alignment.Center
        ) {
            content()
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .height(statusBarHeight + CollectionHeroStatusBarScrimExtraHeight)
                .graphicsLayer {
                    alpha = 1f - scrollProgress()
                    translationY = -parallaxShiftPx()
                }
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = CollectionHeroStatusBarScrimAlpha),
                        1f to Color.Transparent
                    )
                )
        )
    }
}

/**
 * The hero artwork's content, following the plugin image fallback chain: the
 * banner image, then the icon image, then the kind's own mark, then the first
 * letter. Rasters fill and crop; vectors stay in a centered slot so they
 * cannot blow up to the artwork's full size.
 */
@Composable
private fun PluginHeroArtworkContent(
    plugin: InstalledPlugin,
    banner: PluginImage?,
    iconImage: PluginImage?,
    iconPack: FoamIconPack?,
    fontFamily: FontFamily?
) {
    when {
        banner is PluginImage.Raster -> PluginImageContent(
            image = banner,
            modifier = Modifier.fillMaxSize()
        )
        iconImage is PluginImage.Raster -> PluginImageContent(
            image = iconImage,
            modifier = Modifier.fillMaxSize()
        )
        banner is PluginImage.Vector -> Box(
            modifier = Modifier.size(PluginHeroVectorSlot),
            contentAlignment = Alignment.Center
        ) {
            PluginImageContent(image = banner, modifier = Modifier.fillMaxSize())
        }
        iconImage is PluginImage.Vector -> Box(
            modifier = Modifier.size(PluginHeroVectorSlot),
            contentAlignment = Alignment.Center
        ) {
            PluginImageContent(image = iconImage, modifier = Modifier.fillMaxSize())
        }
        fontFamily != null -> if (plugin.kind == PluginKind.FONT_BUNDLE &&
            PluginFonts.bundleNames(plugin).isNotEmpty()
        ) {
            BundleFontMark(bundle = plugin, size = 72.dp)
        } else {
            BasicText(
                text = "Aa",
                style = FoamTheme.typography.titleLarge.copy(
                    fontFamily = fontFamily,
                    fontSize = 44.sp,
                    color = FoamTheme.accentColor
                )
            )
        }
        iconPack != null -> {
            val icon = rememberFoamIcons(
                iconPack,
                iconPack.effectiveVariant(FoamIconStyle.FLAT)
            ).current.play
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = FoamTheme.accentColor,
                modifier = Modifier.size(44.dp)
            )
        }
        else -> BasicText(
            text = plugin.manifest.name.take(1),
            style = FoamTheme.typography.titleLarge.copy(color = FoamTheme.accentColor)
        )
    }
}

/**
 * The hero's identity block, the list's leading item: the identity icon, the
 * plugin's title with the author just under it — the block vertically
 * centered against the identity icon and the toggle on the right (the title's
 * top anchors the scroll top bar's fade-in) — then the info chips (built-in,
 * kind, version) and any font warnings.
 */
@Composable
private fun PluginHeroHeader(
    plugin: InstalledPlugin,
    iconPack: FoamIconPack?,
    fontFamily: FontFamily?,
    fontWarnings: List<String>,
    onEnabledChange: (Boolean) -> Unit,
    onTitleTopPx: (Float) -> Unit
) {
    val author = plugin.manifest.author.ifEmpty { stringResource(R.string.plugin_unknown_author) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PluginIdentityIcon(plugin, iconPack, fontFamily)
            Spacer(modifier = Modifier.width(FoamDimens.spacingMedium))
            // The title + author block is vertically centered against the
            // identity icon and the toggle on the right; the author sits just
            // under the title.
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = plugin.manifest.name,
                    style = FoamTheme.typography.titleLarge,
                    modifier = Modifier.onGloballyPositioned { coordinates ->
                        onTitleTopPx(coordinates.positionInRoot().y)
                    }
                )
                BasicText(
                    text = author,
                    style = FoamTheme.typography.body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(FoamDimens.spacingSmall))
            FoamSwitch(checked = plugin.enabled, onCheckedChange = onEnabledChange)
        }
        Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(FoamDimens.spacingSmall)) {
            if (plugin.isBuiltIn) {
                PluginInfoChip(stringResource(R.string.plugin_built_in))
            }
            PluginInfoChip(plugin.kind.label)
            PluginInfoChip(plugin.manifest.version)
        }
        fontWarnings.forEach { warning ->
            Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
            BasicText(
                text = warning,
                style = FoamTheme.typography.caption.copy(color = FoamTheme.colors.bitPerfectInactive)
            )
        }
    }
}

/**
 * The identity icon slot: the plugin's declared icon image, then the font's
 * own "Aa" mark, then the icon pack's play mark, then the first letter.
 */
@Composable
private fun PluginIdentityIcon(
    plugin: InstalledPlugin,
    iconPack: FoamIconPack?,
    fontFamily: FontFamily?
) {
    val iconImage = rememberPluginImage(plugin, plugin.manifest.icon)
    Box(
        modifier = Modifier
            .size(PluginIdentityIconSize)
            .clip(RoundedCornerShape(FoamDimens.buttonRounding))
            .background(FoamTheme.tintedSurfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        when {
            iconImage != null -> PluginImageContent(
                image = iconImage,
                modifier = Modifier.fillMaxSize()
            )
            fontFamily != null -> if (plugin.kind == PluginKind.FONT_BUNDLE &&
                PluginFonts.bundleNames(plugin).isNotEmpty()
            ) {
                BundleFontMark(bundle = plugin, size = PluginIdentityIconSize)
            } else {
                BasicText(
                    text = "Aa",
                    style = FoamTheme.typography.titleLarge.copy(
                        fontFamily = fontFamily,
                        fontSize = 20.sp,
                        color = FoamTheme.accentColor
                    )
                )
            }
            iconPack != null -> {
                val icon = rememberFoamIcons(
                    iconPack,
                    iconPack.effectiveVariant(FoamIconStyle.FLAT)
                ).current.play
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = FoamTheme.accentColor,
                    modifier = Modifier.size(24.dp)
                )
            }
            else -> BasicText(
                text = plugin.manifest.name.take(1),
                style = FoamTheme.typography.titleLarge.copy(color = FoamTheme.accentColor)
            )
        }
    }
}

/**
 * The plugin's gallery: each tile keeps its image's own ratio at the row's
 * height, nothing is cropped. Vectors and still-loading images fall back to a
 * wide tile.
 */
@Composable
private fun PluginGallery(plugin: InstalledPlugin) {
    val tileHeight = 320.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(FoamDimens.spacingSmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        plugin.manifest.gallery.forEach { path ->
            val image = rememberPluginImage(plugin, path)
            val tileWidth = when (val raster = image as? PluginImage.Raster) {
                null -> 132.dp
                else -> tileHeight * raster.bitmap.width / raster.bitmap.height
            }
            Box(
                modifier = Modifier
                    .size(width = tileWidth, height = tileHeight)
                    .clip(RoundedCornerShape(FoamDimens.buttonRounding))
                    .background(FoamTheme.tintedSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (image != null) {
                    PluginImageContent(image = image, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

/** Neutral info chip used in the plugin hero for kind, version and author. */
@Composable
private fun PluginInfoChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(FoamDimens.cornerRadiusSmall))
            .background(FoamTheme.tintedSurfaceVariant)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        BasicText(text = text, style = FoamTheme.typography.caption)
    }
}

/**
 * Every [FoamIconRole] of [pack] resolved in [style], chunked into rows of 6
 * (Row + weight cells), like the icon settings screen's role grid. Roles the
 * pack does not draw keep the default icon, rendered semi-transparent to show
 * what the pack actually covers.
 */
@Composable
private fun IconPreviewCard(pack: InstalledIconPack, style: FoamIconStyle) {
    val effective = pack.effectiveVariant(style)
    val icons = rememberFoamIcons(pack, effective).current
    FoamCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(FoamDimens.paddingMedium)) {
            FoamIconRole.entries.chunked(6).forEachIndexed { index, row ->
                if (index > 0) Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(FoamDimens.spacingTiny)
                ) {
                    row.forEach { role ->
                        IconPreviewCell(
                            label = role.label,
                            icon = icons[role],
                            isFallback = pack.vectorFor(effective, role) == null,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    // Pad the last row so the cells keep their 1/6 width.
                    repeat(6 - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** One grid cell: the role's icon over a tiny role-name caption. */
@Composable
private fun IconPreviewCell(
    label: String,
    icon: ImageVector,
    isFallback: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isFallback) FoamTheme.colors.textPrimary.copy(alpha = FallbackIconAlpha)
            else FoamTheme.colors.textPrimary,
            modifier = Modifier.size(FoamDimens.iconMedium)
        )
        Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
        BasicText(
            text = label,
            style = FoamTheme.typography.caption.copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun FontPreviewCard(family: FontFamily?) {
    FoamCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(FoamDimens.paddingMedium)) {
            BasicText(
                text = "The quick brown fox jumps over the lazy dog",
                style = FoamTheme.typography.titleMedium.copy(fontFamily = family)
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
            BasicText(
                text = "0123456789",
                style = FoamTheme.typography.body.copy(fontFamily = family)
            )
        }
    }
}

@Composable
private fun PluginInfoCard(title: String, lines: List<String>) {
    FoamCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(FoamDimens.paddingMedium)) {
            BasicText(text = title, style = FoamTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
            lines.forEach { line ->
                BasicText(text = line, style = FoamTheme.typography.caption)
                Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
            }
        }
    }
}

/**
 * One author setting inside the parameters card, following the standard
 * settings-row contract (FoamSwitchItem / FoamSliderItem): the single
 * [verticalPadding] inset is applied symmetrically at the row level for
 * every entry type — rows that carry a vertical padding of their own opt out
 * of it (0.dp), so no entry type hardcodes its own spacing.
 */
@Composable
private fun PluginSettingRow(
    setting: PluginSetting,
    value: String?,
    onChange: (String) -> Unit,
    verticalPadding: Dp = FoamDimens.spacingStandard
) {
    Column(modifier = Modifier.padding(vertical = verticalPadding)) {
        when (setting.type) {
            PluginSettingType.TOGGLE -> FoamSwitchItem(
                title = setting.label,
                description = setting.description,
                checked = value?.toBooleanStrictOrNull() ?: false,
                onCheckedChange = { onChange(it.toString()) },
                verticalPadding = 0.dp
            )
            PluginSettingType.SELECT -> Column {
                Column(modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)) {
                    BasicText(text = setting.label, style = FoamTheme.typography.titleMedium)
                    setting.description?.let {
                        BasicText(text = it, style = FoamTheme.typography.body)
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = FoamDimens.paddingMedium),
                    horizontalArrangement = Arrangement.spacedBy(FoamDimens.spacingSmall),
                    verticalArrangement = Arrangement.spacedBy(FoamDimens.spacingSmall)
                ) {
                    setting.options.forEach { option ->
                        val selected = option.value == value
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(FoamDimens.cornerRadiusSmall))
                                .background(
                                    if (selected) FoamTheme.accentColor else FoamTheme.tintedSurfaceVariant
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = FoamTheme.colors.textPrimary),
                                    onClick = { onChange(option.value) }
                                )
                                .padding(horizontal = 14.dp, vertical = FoamDimens.spacingSmall)
                        ) {
                            BasicText(
                                text = option.label,
                                style = FoamTheme.typography.body.copy(
                                    color = if (selected) FoamTheme.colors.background
                                    else FoamTheme.colors.textPrimary
                                )
                            )
                        }
                    }
                }
            }
            PluginSettingType.RANGE -> {
                val min = setting.min ?: 0f
                val max = setting.max ?: 1f
                // The thumb tracks the raw drag from the row's own state, so a
                // commit landing mid-drag never yanks it. Only the readout and
                // the committed value snap onto the manifest's step grid
                // (default 1 when the manifest declares none).
                var localValue by remember {
                    mutableFloatStateOf(value?.toFloatOrNull()?.coerceIn(min, max) ?: min)
                }
                // Last value written to the store: a realtime commit fires only
                // when the snapped value crosses a grid point, never per frame.
                var committed by remember { mutableStateOf(value) }
                LaunchedEffect(value) {
                    if (value != committed) {
                        committed = value
                        localValue = value?.toFloatOrNull()?.coerceIn(min, max) ?: min
                    }
                }
                FoamSliderItem(
                    title = setting.label,
                    description = setting.description,
                    value = localValue,
                    valueRange = min..max,
                    valueDisplay = PluginValues.snappedStep(localValue, min, max, setting.step),
                    onValueChange = { raw ->
                        localValue = raw
                        val snapped = PluginValues.snappedStep(raw, min, max, setting.step)
                        if (snapped != committed) {
                            committed = snapped
                            onChange(snapped)
                        }
                    },
                    verticalPadding = 0.dp
                )
            }
            PluginSettingType.TEXT, PluginSettingType.COLOR -> Column {
                Column(modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)) {
                    BasicText(text = setting.label, style = FoamTheme.typography.titleMedium)
                    setting.description?.let {
                        BasicText(text = it, style = FoamTheme.typography.body)
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                PluginTextField(
                    value = value.orEmpty(),
                    onValueChange = onChange,
                    placeholder = setting.defaultValue.orEmpty(),
                    modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)
                )
            }
            PluginSettingType.UNKNOWN -> Unit
        }
    }
}