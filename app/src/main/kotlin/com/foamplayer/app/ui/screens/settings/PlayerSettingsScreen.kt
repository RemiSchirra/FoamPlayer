package com.foamplayer.app.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.data.settings.MarqueeMode
import com.foamplayer.app.data.settings.PlayerMode
import com.foamplayer.app.data.settings.PlayerPagerEffect
import com.foamplayer.app.data.settings.SeekBarStyle
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamEnumItem
import com.foamplayer.app.ui.components.FoamSliderStateItem
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.LocalMiniPlayerRoundingPreview
import kotlin.math.roundToInt

@Composable
fun PlayerSettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val playerMode = settings.playerMode
    val isAnimateSeekBarEnabled = settings.animateSeekBarEnabled
    val seekBarStyle = settings.seekBarStyle
    val playerPagerEffect = settings.playerPagerEffect
    val isAutoOpenPlayerEnabled = settings.autoOpenPlayerEnabled
    val isAnimatedCoverEnabled = settings.animatedCoverEnabled
    val isAnimatedCoverAllowMobileData = settings.animatedCoverAllowMobileData
    val marqueeMode = settings.marqueeMode

    // Animations only play after the user toggles a switch, never on screen open
    // (even if the settings flow emits its stored value after the first frame).
    var animateChanges by remember { mutableStateOf(false) }
    val enterTransition = if (animateChanges) expandVertically() + fadeIn() else EnterTransition.None
    val exitTransition = if (animateChanges) shrinkVertically() + fadeOut() else ExitTransition.None

    // Slider min/max labels ("Square"/"Circle") resolve once per composition.
    val roundingMin = stringResource(R.string.square)
    val roundingMax = stringResource(R.string.circle)

    val roundingPreview = LocalMiniPlayerRoundingPreview.current
    DisposableEffect(Unit) {
        onDispose { roundingPreview.clear() }
    }

    SettingsPage(
        title = stringResource(R.string.player),
        onBack = onBack
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = SettingsHeaderZoneHeight,
                bottom = LocalBottomBarClearance.current
            )
        ) {
            item {
                Column(
                    modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)
                ) {
                    SettingsSectionTitle(text = stringResource(R.string.behaviour))
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    FoamCard(modifier = Modifier.fillMaxWidth()) {
                        FoamSwitchItem(
                            title = stringResource(R.string.auto_open_player),
                            description = stringResource(R.string.auto_open_player_desc),
                            checked = isAutoOpenPlayerEnabled,
                            onCheckedChange = { viewModel.setAutoOpenPlayerEnabled(it) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item {
                Column {
                    Column(
                        modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)
                    ) {
                        SettingsSectionTitle(text = stringResource(R.string.visuals))
                    }
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    PlayerModePicker(
                        selected = playerMode,
                        onSelect = {
                            animateChanges = true
                            viewModel.setPlayerMode(it)
                        }
                    )
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    FoamCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = FoamDimens.paddingMedium)
                    ) {
                        Column {
                            FoamSwitchItem(
                                title = stringResource(R.string.animate_seek_bar),
                                description = stringResource(R.string.animate_seek_bar_desc),
                                checked = isAnimateSeekBarEnabled,
                                onCheckedChange = { viewModel.setAnimateSeekBarEnabled(it) }
                            )
                            AnimatedVisibility(
                                visible = playerMode == PlayerMode.IMMERSIVE,
                                enter = enterTransition,
                                exit = exitTransition
                            ) {
                                Column {
                                    SettingsSectionDivider()
                                    FoamSwitchItem(
                                        title = stringResource(R.string.animated_cover),
                                        description = stringResource(R.string.animated_cover_desc),
                                        checked = isAnimatedCoverEnabled,
                                        onCheckedChange = {
                                            animateChanges = true
                                            viewModel.setAnimatedCoverEnabled(it)
                                        }
                                    )
                                    AnimatedVisibility(
                                        visible = isAnimatedCoverEnabled,
                                        enter = enterTransition,
                                        exit = exitTransition
                                    ) {
                                        Column {
                                            SettingsSectionDivider()
                                            FoamSwitchItem(
                                                title = stringResource(R.string.animated_cover_mobile_data),
                                                description = stringResource(R.string.animated_cover_mobile_data_desc),
                                                checked = isAnimatedCoverAllowMobileData,
                                                onCheckedChange = { viewModel.setAnimatedCoverAllowMobileData(it) }
                                            )
                                        }
                                    }
                                }
                            }
                            SettingsSectionDivider()
                            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                            FoamEnumItem(
                                title = stringResource(R.string.seek_bar_style),
                                description = stringResource(R.string.seek_bar_style_desc),
                                options = SeekBarStyle.entries.toTypedArray(),
                                selectedOption = seekBarStyle,
                                onOptionSelected = { viewModel.setSeekBarStyle(it) },
                                getLabel = { style ->
                                    when (style) {
                                        SeekBarStyle.NORMAL -> stringResource(R.string.seek_bar_style_normal)
                                        SeekBarStyle.WAVEFORM -> stringResource(R.string.seek_bar_style_waveform)
                                    }
                                },
                                inactiveChipColor = FoamTheme.tintedSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                            SettingsSectionDivider()
                            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                            FoamEnumItem(
                                title = stringResource(R.string.pager_effect),
                                description = stringResource(R.string.pager_effect_desc),
                                options = PlayerPagerEffect.entries.toTypedArray(),
                                selectedOption = playerPagerEffect,
                                onOptionSelected = { viewModel.setPlayerPagerEffect(it) },
                                getLabel = { effect ->
                                    when (effect) {
                                        PlayerPagerEffect.SLIDE -> stringResource(R.string.pager_effect_slide)
                                        PlayerPagerEffect.CROSSFADE -> stringResource(R.string.pager_effect_crossfade)
                                        PlayerPagerEffect.DEPTH -> stringResource(R.string.pager_effect_depth)
                                        PlayerPagerEffect.FLIP -> stringResource(R.string.pager_effect_flip)
                                        PlayerPagerEffect.CUBE -> stringResource(R.string.pager_effect_cube)
                                        PlayerPagerEffect.TILT -> stringResource(R.string.pager_effect_tilt)
                                    }
                                },
                                inactiveChipColor = FoamTheme.tintedSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                            SettingsSectionDivider()
                            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                            FoamEnumItem(
                                title = stringResource(R.string.marquee_title),
                                description = stringResource(R.string.marquee_desc),
                                options = MarqueeMode.entries.toTypedArray(),
                                selectedOption = marqueeMode,
                                onOptionSelected = { viewModel.setMarqueeMode(it) },
                                getLabel = { it.label },
                                inactiveChipColor = FoamTheme.tintedSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                        }
                    }
                    Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
                }
            }

            item {
                Column(
                    modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)
                ) {
                    SettingsSectionTitle(text = stringResource(R.string.interface_rounding))
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                    FoamCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            FoamSliderStateItem(
                                title = stringResource(R.string.mini_player),
                                initialValue = settings.miniPlayerRounding.toFloat(),
                                onValueChangeFinished = {
                                    viewModel.setMiniPlayerRounding(it.roundToInt())
                                },
                                onValueChange = { roundingPreview.miniPlayerRounding = it.roundToInt() },
                                steps = 9,
                                valueRange = 0f..100f,
                                formatValue = { "${it.roundToInt()}%" },
                                minMaxDisplay = roundingMin to roundingMax
                            )
                            SettingsSectionDivider()
                            FoamSliderStateItem(
                                title = stringResource(R.string.full_player),
                                initialValue = settings.fullPlayerRounding.toFloat(),
                                onValueChangeFinished = {
                                    viewModel.setFullPlayerRounding(it.roundToInt())
                                },
                                steps = 9,
                                valueRange = 0f..100f,
                                formatValue = { "${it.roundToInt()}%" },
                                minMaxDisplay = roundingMin to roundingMax
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingExtraLarge))
            }
        }
    }
}