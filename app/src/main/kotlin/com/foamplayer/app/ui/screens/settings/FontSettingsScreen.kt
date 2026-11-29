package com.foamplayer.app.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.data.settings.AppFontWeight
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamEnumItem
import com.foamplayer.app.ui.components.FoamSliderStateItem
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.LocalFontScalePreview
import com.foamplayer.app.ui.theme.rememberPluginFontFamily
import com.foamplayer.plugins.PluginKind
import kotlinx.coroutines.launch

/**
 * Font settings (Settings > Appearance > Font): the system font plus every
 * installed font plugin, then the global text size and weight. Selecting a
 * font writes the normal `appFont` setting and applies the plugin's declared
 * secondary values.
 */
@Composable
fun FontSettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val plugins by viewModel.plugins.collectAsState()
    val scope = rememberCoroutineScope()
    // Live font-size preview: pushes the drag value into the theme while the
    // text-size slider is dragged, cleared when this screen leaves composition.
    val fontScalePreview = LocalFontScalePreview.current
    DisposableEffect(Unit) {
        onDispose { fontScalePreview.clear() }
    }
    // Disabled plugins are unavailable: the font list only shows enabled ones.
    val fonts = plugins.filter { it.kind == PluginKind.FONT && it.enabled }

    SettingsPage(title = stringResource(R.string.font), onBack = onBack) {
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
                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        FontRow(
                            name = stringResource(R.string.system_font),
                            detail = stringResource(R.string.system_font_desc),
                            fontFamily = null,
                            selected = settings.appFont == null,
                            onClick = viewModel::useSystemFont
                        )
                        fonts.forEach { plugin ->
                            SettingsSectionDivider()
                            FontRow(
                                name = plugin.manifest.name,
                                detail = plugin.manifest.version +
                                    if (plugin.isBuiltIn) " · " + stringResource(R.string.plugin_built_in)
                                    else "",
                                // Every row previews its own font, not the app font.
                                fontFamily = rememberPluginFontFamily(plugin),
                                selected = settings.appFont == plugin.namespace,
                                onClick = {
                                    scope.launch { viewModel.useFontPlugin(plugin) }
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item {
                BasicText(
                    text = stringResource(R.string.font_behavior),
                    style = FoamTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        // Commit-on-release: the drag value lives in the row,
                        // so dragging does not write through DataStore per
                        // frame. The live preview (see LocalFontScalePreview)
                        // makes the text follow the slider in real time.
                        FoamSliderStateItem(
                            title = stringResource(R.string.text_size),
                            description = stringResource(R.string.text_size_desc),
                            initialValue = settings.fontScale,
                            valueRange = 0.85f..1.15f,
                            steps = 5,
                            formatValue = { "${(it * 100).toInt()}%" },
                            onValueChange = { fontScalePreview.fontScale = it },
                            onValueChangeFinished = viewModel::setFontScale
                        )
                        SettingsSectionDivider()
                        Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                        FoamEnumItem(
                            title = stringResource(R.string.font_weight),
                            options = AppFontWeight.entries.toTypedArray(),
                            selectedOption = settings.fontWeight,
                            onOptionSelected = viewModel::setFontWeight,
                            getLabel = { it.label },
                            getFontWeight = { FontWeight(it.weight) },
                            inactiveChipColor = FoamTheme.tintedSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }
        }
    }
}

@Composable
private fun FontRow(
    name: String,
    detail: String,
    fontFamily: FontFamily?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = FoamTheme.colors.textPrimary),
                onClick = onClick
            )
            .padding(FoamDimens.paddingMedium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = name,
                style = FoamTheme.typography.body.copy(
                    color = FoamTheme.colors.textPrimary,
                    fontFamily = fontFamily,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            )
            Spacer(modifier = Modifier.height(2.dp))
            BasicText(text = detail, style = FoamTheme.typography.caption)
        }
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = FoamTheme.accentColor,
                modifier = Modifier.size(FoamDimens.iconSmall)
            )
        }
    }
}


