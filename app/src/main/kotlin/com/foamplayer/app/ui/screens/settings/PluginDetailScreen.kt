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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.data.settings.DEFAULT_ICON_PACK_ID
import com.foamplayer.app.data.settings.DEFAULT_NAVBAR_PLUGIN_ID
import com.foamplayer.app.data.settings.FoamIconStyle
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamSliderItem
import com.foamplayer.app.ui.components.FoamSwitch
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.components.PluginImageContent
import com.foamplayer.app.ui.components.rememberPluginImage
import com.foamplayer.app.ui.iconpacks.InstalledIconPack
import com.foamplayer.app.ui.iconpacks.rememberInstalledIconPack
import com.foamplayer.app.ui.modals.FoamBottomModal
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamIconRole
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.rememberFoamIcons
import com.foamplayer.app.ui.theme.rememberPackRoleIcon
import com.foamplayer.app.ui.theme.rememberPluginFontFamily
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

/**
 * Outcome of a manual update check. A null [version] means the plugin is up
 * to date; the strings resolve at display time via [stringResource].
 */
private data class UpdateCheckResult(val version: String?)

/**
 * One plugin's page: identity, live preview, author parameters, license,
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

    SettingsPage(title = plugin?.manifest?.name ?: stringResource(R.string.plugins), onBack = onBack) {
        if (plugin == null) {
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
            return@SettingsPage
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
                        PluginKind.ICONS -> viewModel.setIconPack(DEFAULT_ICON_PACK_ID)
                        PluginKind.NAVBAR -> viewModel.setNavBarPlugin(DEFAULT_NAVBAR_PLUGIN_ID)
                        else -> Unit
                    }
                }
                viewModel.setPluginEnabled(plugin, enabled)
            }
        }
        val iconPack = if (plugin.kind == PluginKind.ICONS) rememberInstalledIconPack(plugin) else null
        val fontFamily = if (plugin.kind == PluginKind.FONT) rememberPluginFontFamily(plugin) else null
        // Resource lookups stay out of composition; the context here is only
        // handed to PluginFonts.resolve, not used to query resources.
        val fontContext = LocalContext.current
        val fontWarnings = remember(fontContext, plugin.namespace, plugin.fingerprint) {
            if (plugin.kind == PluginKind.FONT) PluginFonts.resolve(fontContext, plugin).warnings
            else emptyList()
        }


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
                PluginHero(plugin, iconPack, fontFamily, fontWarnings, toggleEnabled)
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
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
    }

    if (showRemove && plugin != null) {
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
                        val wasFont = settings.appFont == plugin.namespace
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

@Composable
private fun PluginHero(
    plugin: InstalledPlugin,
    iconPack: com.foamplayer.app.ui.iconpacks.FoamIconPack?,
    fontFamily: androidx.compose.ui.text.font.FontFamily?,
    fontWarnings: List<String>,
    onEnabledChange: (Boolean) -> Unit
) {
    val author = plugin.manifest.author.ifEmpty { stringResource(R.string.plugin_unknown_author) }
    FoamCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(FoamTheme.accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                // Fallback chain: banner image, then the icon image, then the
                // kind's own mark, then the first letter.
                val banner = rememberPluginImage(plugin, plugin.manifest.banner)
                val iconImage = rememberPluginImage(plugin, plugin.manifest.icon)
                when {
                    banner != null -> PluginImageContent(
                        image = banner,
                        modifier = Modifier.fillMaxSize()
                    )
                    iconImage != null -> PluginImageContent(
                        image = iconImage,
                        modifier = Modifier.fillMaxSize()
                    )
                    fontFamily != null -> BasicText(
                        text = "Aa",
                        style = FoamTheme.typography.titleLarge.copy(
                            fontFamily = fontFamily,
                            fontSize = 44.sp,
                            color = FoamTheme.accentColor
                        )
                    )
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
            Column(modifier = Modifier.padding(FoamDimens.paddingMedium)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = plugin.manifest.name,
                        style = FoamTheme.typography.titleLarge
                    )
                    if (plugin.isBuiltIn) {
                        Spacer(modifier = Modifier.width(FoamDimens.spacingSmall))
                        BasicText(
                            text = stringResource(R.string.plugin_built_in),
                            style = FoamTheme.typography.caption
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    FoamSwitch(checked = plugin.enabled, onCheckedChange = onEnabledChange)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(FoamDimens.spacingSmall)) {
                    PluginInfoChip(plugin.kind.label)
                    PluginInfoChip(plugin.manifest.version)
                    PluginInfoChip(author)
                }
                if (plugin.manifest.description.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
                    BasicText(text = plugin.manifest.description, style = FoamTheme.typography.body)
                }
                if (plugin.manifest.gallery.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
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
                            // Each tile keeps its image's own ratio at the
                            // row's height: nothing is cropped. Vectors and
                            // still-loading images fall back to a wide tile.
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
                fontWarnings.forEach { warning ->
                    Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
                    BasicText(
                        text = warning,
                        style = FoamTheme.typography.caption.copy(color = FoamTheme.colors.bitPerfectInactive)
                    )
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
private fun FontPreviewCard(family: androidx.compose.ui.text.font.FontFamily?) {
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

@Composable
private fun PluginSettingRow(
    setting: PluginSetting,
    value: String?,
    onChange: (String) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = FoamDimens.spacingSmall)) {
        when (setting.type) {
            PluginSettingType.TOGGLE -> {
                FoamSwitchItem(
                    title = setting.label,
                    description = setting.description,
                    checked = value?.toBooleanStrictOrNull() ?: false,
                    onCheckedChange = { onChange(it.toString()) },
                    verticalPadding = 0.dp
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
            }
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
                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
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
                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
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
                Spacer(modifier = Modifier.height(FoamDimens.spacingSmall))
            }
            PluginSettingType.UNKNOWN -> Unit
        }
    }
}
