package com.foamplayer.app.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.data.settings.parseBundleFontValue
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.PluginImageAvatar
import com.foamplayer.app.ui.components.PluginImageSlot
import com.foamplayer.app.ui.components.PluginLetterAvatar
import com.foamplayer.app.ui.components.rememberPluginImage
import com.foamplayer.app.ui.modals.FoamBottomModal
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.foamSurface
import com.foamplayer.app.ui.theme.rememberBundleFontFamily
import com.foamplayer.app.ui.theme.rememberPluginFontFamily
import com.foamplayer.plugins.InstalledPlugin
import com.foamplayer.plugins.PluginFonts
import com.foamplayer.plugins.PluginKind
import com.foamplayer.plugins.PluginPreview
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * Settings > Plugins: every installed plugin grouped by kind, with its
 * version and an update pill. "+ Add a plugin" opens the link / GitHub / zip
 * flow; a package is only shown in a preview sheet until the user confirms.
 */
@Composable
fun PluginsSettingsScreen(
    onBack: () -> Unit,
    onOpenPlugin: (String) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val plugins by viewModel.plugins.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val scope = rememberCoroutineScope()

    var showAdd by remember { mutableStateOf(false) }
    var sourceText by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<PluginPreview?>(null) }

    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // The add modal closes as soon as the file is picked and the preview
        // sheet becomes the confirmation step. A failed validation reopens the
        // add modal with the error so it stays actionable.
        showAdd = false
        loading = true
        error = null
        scope.launch {
            val result = viewModel.preparePluginZip(uri)
            loading = false
            result.onSuccess { preview = it }.onFailure {
                error = it.message
                showAdd = true
            }
        }
    }

    fun prepareSource() {
        val text = sourceText.trim()
        if (text.isEmpty()) return
        loading = true
        error = null
        scope.launch {
            // "owner/repo" (with or without the github.com prefix) resolves
            // the repository's newest release; anything else is a zip link.
            val bareRepo = !text.contains("://") &&
                    text.trimEnd('/').count { it == '/' } == 1
            val isGitHub = text.contains("github.com/", ignoreCase = true) || bareRepo
            val result = if (isGitHub) viewModel.preparePluginGitHub(text)
            else viewModel.preparePluginLink(text)
            loading = false
            result.onSuccess { preview = it }.onFailure { error = it.message }
        }
    }

    SettingsPage(title = stringResource(R.string.plugins), onBack = onBack) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FoamDimens.paddingMedium),
            contentPadding = PaddingValues(
                top = SettingsHeaderZoneHeight,
                bottom = LocalBottomBarClearance.current
            )
        ) {
            item {
                AddPluginButton(
                    label = stringResource(R.string.add_plugin),
                    onClick = {
                        showAdd = true
                        error = null
                    }
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            PluginKind.entries
                .filter { it.shipped }
                .forEach { kind ->
                    val ofKind = plugins.filter { it.kind == kind }
                    if (ofKind.isEmpty()) return@forEach
                    item(key = "header-${kind.name}") {
                        SettingsSectionTitle(text = kindSectionTitle(kind))
                        Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    }
                    item(key = "list-${kind.name}") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(FoamDimens.spacingSmall)
                        ) {
                            ofKind.forEach { plugin ->
                                PluginCard(
                                    plugin = plugin,
                                    fontFamily = pluginFontFamily(plugin, settings.appFont),
                                    onClick = { onOpenPlugin(plugin.namespace) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                    }
                }
        }
    }

    FoamBottomModal(visible = showAdd, onDismissRequest = { if (!loading) showAdd = false }) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicText(
                text = stringResource(R.string.add_plugin_via_link),
                style = FoamTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            PluginTextField(
                value = sourceText,
                onValueChange = { sourceText = it },
                placeholder = stringResource(R.string.plugin_source_hint)
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            SettingsActionButton(
                label = stringResource(R.string.plugin_verify_source),
                enabled = !loading && sourceText.isNotBlank(),
                accent = false,
                onClick = { prepareSource() }
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            BasicText(
                text = stringResource(R.string.add_plugin_from_file),
                style = FoamTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            SettingsActionButton(
                label = stringResource(R.string.choose_zip),
                enabled = !loading,
                onClick = { zipLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
            )
            if (loading) {
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                BasicText(
                    text = stringResource(R.string.plugin_preparing),
                    style = FoamTheme.typography.caption
                )
            }
            error?.let {
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                BasicText(
                    text = it,
                    style = FoamTheme.typography.caption.copy(color = FoamTheme.colors.noLyrics)
                )
            }
            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
        }
    }

    preview?.let { staged ->
        PluginPreviewSheet(
            preview = staged,
            onDismiss = { preview = null },
            onInstall = {
                scope.launch {
                    val result = viewModel.installPlugin(staged)
                    result.onSuccess { preview = null }
                        .onFailure { error = it.message }
                }
            }
        )
    }
}

internal fun pluginInUse(
    plugin: InstalledPlugin,
    kind: PluginKind,
    iconPackId: String,
    appFont: String?,
    navbarPlugin: String
): Boolean = when (kind) {
    PluginKind.ICONS -> iconPackId == plugin.namespace
    // A bundle is in use when the app font value selects it by namespace,
    // regardless of which of its fonts is active.
    PluginKind.FONT -> appFont == plugin.namespace
    PluginKind.FONT_BUNDLE -> parseBundleFontValue(appFont)?.first == plugin.namespace
    PluginKind.NAVBAR -> navbarPlugin == plugin.namespace
    else -> false
}

@Composable
internal fun kindSectionTitle(kind: PluginKind): String = when (kind) {
    PluginKind.ICONS -> stringResource(R.string.plugin_kind_icons)
    PluginKind.FONT -> stringResource(R.string.plugin_kind_fonts)
    PluginKind.FONT_BUNDLE -> stringResource(R.string.plugin_kind_font_bundles)
    PluginKind.NAVBAR -> stringResource(R.string.plugin_kind_navbar)
    else -> kind.label
}

/**
 * Localized kind label for UI use; the enum's [PluginKind.label] stays
 * English for non-UI use.
 */
@Composable
internal fun PluginKind.displayLabel(): String = when (this) {
    PluginKind.NAVBAR -> stringResource(R.string.plugin_kind_navbar)
    else -> label
}

/**
 * The "Aa" mark's font for a plugin card: the font of a font plugin, the
 * font the app font value selects for a font bundle - falling back to the
 * bundle's first font when none is - or null otherwise. Matches the full
 * screen's preview font.
 */
@Composable
private fun pluginFontFamily(plugin: InstalledPlugin, appFont: String?): FontFamily? =
    when (plugin.kind) {
        PluginKind.FONT -> rememberPluginFontFamily(plugin)
        PluginKind.FONT_BUNDLE -> {
            val fontName = parseBundleFontValue(appFont)
                ?.takeIf { it.first == plugin.namespace }
                ?.second
                ?: plugin.manifest.bundles.keys.firstOrNull()
            rememberBundleFontFamily(plugin, fontName)
        }
        else -> null
    }

/** Letters ringed around a font bundle's mark. */
private const val BundleFontMarkRingCount = 7

/** Radius of the ring letters' circle, as a fraction of the mark's size. */
private const val BundleFontMarkRingRadius = 0.32f

/**
 * A font bundle's mark: the first font's initial in the center and seven
 * initials ringed around it — one per font in manifest order, looping back
 * to the first font under seven and ignoring the rest over seven — each
 * drawn in its own font. The ring letters sit evenly on a circle around the
 * center letter, each kept upright.
 */
@Composable
internal fun BundleFontMark(
    bundle: InstalledPlugin,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val fonts = PluginFonts.bundleNames(bundle)
        .take(BundleFontMarkRingCount)
        .map { name -> name to rememberBundleFontFamily(bundle, name) }
    if (fonts.isEmpty()) return
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        List(BundleFontMarkRingCount) { index -> fonts[index % fonts.size] }
            .forEachIndexed { index, (fontName, family) ->
                BasicText(
                    text = fontName.take(1),
                    style = FoamTheme.typography.titleLarge.copy(
                        fontFamily = family,
                        fontSize = (size.value * 0.17f).sp,
                        color = FoamTheme.accentColor
                    ),
                    modifier = Modifier.graphicsLayer {
                        val angle = (2.0 * PI * index / BundleFontMarkRingCount).toFloat()
                        val radius = size.toPx() * BundleFontMarkRingRadius
                        translationX = radius * sin(angle)
                        translationY = -radius * cos(angle)
                    }
                )
            }
        BasicText(
            text = fonts.first().first.take(1),
            style = FoamTheme.typography.titleLarge.copy(
                fontFamily = fonts.first().second,
                fontSize = (size.value * 0.34f).sp,
                color = FoamTheme.accentColor
            )
        )
    }
}

/** Alpha of the add-plugin entry card's translucent tinted surface. */
private const val AddPluginSurfaceAlpha = 0.6f

/** Alpha of the add-plugin entry card's dashed outline. */
private const val AddPluginOutlineAlpha = 0.4f

/**
 * "+ Add a plugin" entry card. Same shape and padding as the plugin cards,
 * but visually secondary: a translucent tinted surface with a dashed
 * outline, a leading + icon and the label.
 */
@Composable
private fun AddPluginButton(
    label: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(FoamDimens.cornerRadiusMedium)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PluginImageSlot + FoamDimens.paddingMedium * 2)
            .clip(shape)
            .foamSurface(shape = shape, alpha = AddPluginSurfaceAlpha)
            .dashedOutline(
                color = FoamTheme.colors.textPrimary.copy(alpha = AddPluginOutlineAlpha),
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = FoamTheme.colors.textPrimary),
                onClick = onClick
            )
            .padding(FoamDimens.paddingMedium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = FoamTheme.colors.textPrimary,
            modifier = Modifier
                .padding(horizontal = FoamDimens.spacingSmall)
                .size(28.dp)
        )
        Spacer(modifier = Modifier.width(FoamDimens.spacingMedium))
        BasicText(
            text = label,
            style = FoamTheme.typography.titleMedium.copy(
                color = FoamTheme.colors.textPrimary,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

/**
 * Dashed outline of [shape] in [color], inset by half the stroke width so the
 * dashes stay inside the clipped bounds.
 *
 * [dashLength] and [gapLength] are targets: the outline's real length is
 * measured and the dash pattern is scaled slightly so a whole number of
 * dash + gap periods fits exactly. That way the pattern closes seamlessly
 * and the last dash never merges with the first one, whatever the size.
 */
private fun Modifier.dashedOutline(
    color: Color,
    shape: Shape,
    strokeWidth: Dp = 2.dp,
    dashLength: Dp = 12.dp,
    gapLength: Dp = 8.dp
): Modifier = drawWithCache {
    val stroke = strokeWidth.toPx()
    val outline = shape.createOutline(
        size = Size(size.width - stroke, size.height - stroke),
        layoutDirection = layoutDirection,
        density = this
    )
    val path = Path().apply {
        when (outline) {
            is Outline.Rectangle -> addRect(outline.rect)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Generic -> addPath(outline.path)
        }
    }
    val perimeter = PathMeasure().apply { setPath(path, false) }.length
    val dash = dashLength.toPx()
    val gap = gapLength.toPx()
    val period = dash + gap
    val periodCount = if (perimeter > 0f) {
        (perimeter / period).roundToInt().coerceAtLeast(1)
    } else {
        1
    }
    val scale = if (perimeter > 0f) perimeter / (periodCount * period) else 1f
    val style = Stroke(
        width = stroke,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash * scale, gap * scale))
    )
    onDrawBehind {
        translate(stroke / 2f, stroke / 2f) {
            drawPath(path = path, color = color, style = style)
        }
    }
}

/** Avatar slot inside a plugin card: larger than [PluginImageSlot]'s shared size. */
private val PluginCardIconSlot = 44.dp

/**
 * One plugin's card. The whole card opens the plugin page, with the ripple
 * bounded to the card via FoamCard's onClick; the switch toggles availability
 * independently.
 */
@Composable
private fun PluginCard(
    plugin: InstalledPlugin,
    fontFamily: FontFamily?,
    onClick: () -> Unit
) {
    val author = plugin.manifest.author.ifEmpty { stringResource(R.string.plugin_unknown_author) }
    FoamCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = FoamDimens.paddingMedium,
            vertical = 14.dp // (card height - icon) / 2: keeps the card at 72dp
        ),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The plugin's declared image inside the tinted mark box (like
            // the font marks below); the font's "Aa" mark, then the first
            // letter when there is none.
            val iconImage = rememberPluginImage(plugin, plugin.manifest.icon)
            when {
                iconImage != null -> PluginImageAvatar(
                    image = iconImage,
                    modifier = Modifier.size(PluginCardIconSlot)
                )
                fontFamily != null -> Box(
                    modifier = Modifier
                        .size(PluginCardIconSlot)
                        .clip(RoundedCornerShape(FoamDimens.buttonRounding))
                        .background(FoamTheme.tintedSurfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (plugin.kind == PluginKind.FONT_BUNDLE &&
                        PluginFonts.bundleNames(plugin).isNotEmpty()
                    ) {
                        BundleFontMark(bundle = plugin, size = PluginCardIconSlot)
                    } else {
                        BasicText(
                            text = "Aa",
                            style = FoamTheme.typography.titleLarge.copy(
                                fontFamily = fontFamily,
                                fontSize = 16.sp,
                                color = FoamTheme.accentColor
                            )
                        )
                    }
                }
                else -> PluginLetterAvatar(
                    text = plugin.manifest.name.take(1),
                    modifier = Modifier.size(PluginCardIconSlot)
                )
            }
            Spacer(modifier = Modifier.width(FoamDimens.paddingMedium))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = plugin.manifest.name,
                        style = FoamTheme.typography.body.copy(
                            color = FoamTheme.colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Spacer(modifier = Modifier.width(FoamDimens.spacingSmall))
                    BasicText(text = plugin.manifest.version, style = FoamTheme.typography.caption)
                    if (plugin.update != null) {
                        Spacer(modifier = Modifier.width(FoamDimens.spacingSmall))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(FoamDimens.cornerRadiusSmall))
                                .background(FoamTheme.accentColor)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            BasicText(
                                text = stringResource(R.string.plugin_update),
                                style = FoamTheme.typography.caption.copy(
                                    color = FoamTheme.colors.background,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(text = author, style = FoamTheme.typography.caption)
            }
            Spacer(modifier = Modifier.width(FoamDimens.spacingMedium))
            Icon(
                imageVector = FoamTheme.icons.current.chevronRight,
                contentDescription = null,
                tint = FoamTheme.colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun PluginPreviewSheet(
    preview: PluginPreview,
    onDismiss: () -> Unit,
    onInstall: () -> Unit
) {
    val author = preview.manifest.author.ifEmpty { stringResource(R.string.plugin_unknown_author) }
    FoamBottomModal(visible = true, onDismissRequest = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The staged package's declared image; the first letter when
                // there is none. The package is not installed yet, so the
                // image loads from the staging folder through a throwaway
                // plugin view of the preview.
                val stagedPlugin = remember(preview) {
                    InstalledPlugin(
                        manifest = preview.manifest,
                        namespace = preview.namespace,
                        source = preview.source,
                        installedAt = 0L,
                        fingerprint = preview.fingerprint,
                        assetRoot = preview.stagedDirectory
                    )
                }
                val iconImage = rememberPluginImage(stagedPlugin, preview.manifest.icon)
                if (iconImage != null) {
                    PluginImageAvatar(
                        image = iconImage,
                        modifier = Modifier.size(PluginImageSlot)
                    )
                } else {
                    PluginLetterAvatar(
                        text = preview.manifest.name.take(1),
                        modifier = Modifier.size(PluginImageSlot)
                    )
                }
                Spacer(modifier = Modifier.width(FoamDimens.spacingMedium))
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = preview.manifest.name,
                        style = FoamTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    BasicText(
                        text = "${preview.kind.displayLabel()} - ${preview.manifest.version} - $author",
                        style = FoamTheme.typography.caption
                    )
                }
            }
            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            BasicText(text = preview.manifest.description, style = FoamTheme.typography.body)
            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            BasicText(
                text = stringResource(R.string.plugin_files, preview.fileCount),
                style = FoamTheme.typography.caption
            )
            preview.warnings.forEach { warning ->
                Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
                BasicText(
                    text = warning,
                    style = FoamTheme.typography.caption.copy(color = FoamTheme.colors.bitPerfectInactive)
                )
            }
            Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            SettingsActionButton(
                label = if (preview.isUpdate) stringResource(R.string.plugin_update_install)
                else stringResource(R.string.plugin_install),
                onClick = onInstall
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
            SettingsActionButton(
                label = stringResource(R.string.cancel),
                onClick = onDismiss,
                accent = false
            )
            Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
        }
    }
}

@Composable
internal fun PluginTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FoamDimens.searchBarRounding))
            .background(FoamTheme.tintedSurfaceVariant)
            .padding(horizontal = FoamDimens.paddingMedium, vertical = FoamDimens.spacingMedium)
    ) {
        if (value.isEmpty()) {
            BasicText(text = placeholder, style = FoamTheme.typography.body)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = FoamTheme.typography.body.copy(color = FoamTheme.colors.textPrimary),
            cursorBrush = SolidColor(FoamTheme.accentColor),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}