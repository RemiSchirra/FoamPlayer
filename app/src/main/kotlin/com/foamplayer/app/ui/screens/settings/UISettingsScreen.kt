package com.foamplayer.app.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamNavigationButton
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance

@Composable
fun UISettingsScreen(
    onBack: () -> Unit,
    onNavigateToColors: () -> Unit,
    onNavigateToPlayer: () -> Unit,
    onNavigateToNavBar: () -> Unit,
    onNavigateToBackground: () -> Unit,
    onNavigateToIcons: () -> Unit,
    onNavigateToFont: () -> Unit,
    onNavigateToCollections: () -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()

    SettingsPage(
        title = stringResource(R.string.user_interface),
        onBack = onBack
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(
                top = SettingsHeaderZoneHeight,
                bottom = LocalBottomBarClearance.current
            )
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)) {
                    SettingsSectionTitle(text = stringResource(R.string.application))
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                    FoamCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            FoamNavigationButton(
                                title = stringResource(R.string.colors),
                                onClick = onNavigateToColors,
                            )
                            SettingsSectionDivider()
                            FoamNavigationButton(
                                title = stringResource(R.string.background),
                                onClick = onNavigateToBackground,
                            )
                            SettingsSectionDivider()
                            FoamNavigationButton(
                                title = stringResource(R.string.navigation_bar),
                                onClick = onNavigateToNavBar,
                            )
                            SettingsSectionDivider()
                            FoamNavigationButton(
                                title = stringResource(R.string.icon_pack),
                                onClick = onNavigateToIcons,
                            )
                            SettingsSectionDivider()
                            FoamNavigationButton(
                                title = stringResource(R.string.font),
                                onClick = onNavigateToFont,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item {
                Column(modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)) {
                    SettingsSectionTitle(text = stringResource(R.string.screens))
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                    FoamCard(modifier = Modifier.fillMaxWidth()) {
                        Column {
                            FoamNavigationButton(
                                title = stringResource(R.string.player),
                                onClick = onNavigateToPlayer,
                            )
                            SettingsSectionDivider()
                            FoamNavigationButton(
                                title = stringResource(R.string.home),
                                onClick = onNavigateToHome,
                            )
                            SettingsSectionDivider()
                            FoamNavigationButton(
                                title = stringResource(R.string.collections),
                                onClick = onNavigateToCollections,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item {
                Column(modifier = Modifier.padding(horizontal = FoamDimens.paddingMedium)) {
                    SettingsSectionTitle(text = stringResource(R.string.language))
                    Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                    val languages = listOf(
                        "auto" to "Automatic",
                        "en" to "English",
                        "fr" to "Français"
                    )
                    val selectedLanguage = languages.find { it.first == settings.language }
                        ?: languages[0]

                    SettingsDropdownCard(
                        value = selectedLanguage.second,
                        modalTitle = stringResource(R.string.language),
                        options = languages,
                        selected = selectedLanguage,
                        optionLabel = { it.second },
                        onOptionSelected = { viewModel.setLanguage(it.first) }
                    )
                }
                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

        }
    }
}

// The icon-style chips moved to IconSettingsScreen (Settings > User interface > Icons).
