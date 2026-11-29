package com.foamplayer.app.ui.screens.settings

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.components.Quote
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.app.ui.theme.foamSurfaceVariant
import com.foamplayer.scrobble.listenbrainz.ListenBrainzApi
import kotlinx.coroutines.delay

/**
 * Settings > Misc > ListenBrainz: paste a user token, then enable scrobbling.
 * Tracks are submitted once they pass the listening threshold configured in
 * Settings > Library.
 */
@Composable
fun ListenBrainzSettingsScreen(
    onBack: () -> Unit,
    viewModel: ListenBrainzSettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val account by viewModel.account.collectAsState()
    val connectState by viewModel.connectState.collectAsState()
    val context = LocalContext.current
    var token by remember { mutableStateOf("") }

    SettingsPage(
        title = stringResource(R.string.listenbrainz_section),
        onBack = onBack
    ) {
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
                Quote(
                    text = stringResource(R.string.listenbrainz_disclaimer),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(FoamDimens.paddingMedium)
                    ) {
                        val connected = account
                        if (connected != null) {
                            val username = connected.username.takeIf { it.isNotBlank() }
                            BasicText(
                                text = if (username != null) {
                                    stringResource(
                                        R.string.listenbrainz_logged_in_as,
                                        username
                                    )
                                } else {
                                    stringResource(R.string.listenbrainz_connected)
                                },
                                style = FoamTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                            SettingsActionButton(
                                label = stringResource(R.string.listenbrainz_log_out),
                                onClick = viewModel::disconnect
                            )
                        } else {
                            BasicText(
                                text = stringResource(R.string.listenbrainz_not_connected),
                                style = FoamTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
                            BasicText(
                                text = stringResource(R.string.listenbrainz_token_desc),
                                style = FoamTheme.typography.body
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingStandard))
                            BasicText(
                                text = stringResource(R.string.listenbrainz_token_label),
                                style = FoamTheme.typography.caption
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
                            TokenTextField(
                                value = token,
                                onValueChange = { token = it },
                                hint = stringResource(R.string.listenbrainz_token_hint)
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                            SettingsActionButton(
                                label = stringResource(R.string.listenbrainz_log_in),
                                enabled = token.isNotBlank() &&
                                        connectState !is ListenBrainzConnectUiState.Validating,
                                onClick = { viewModel.connect(token) }
                            )
                            Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
                            SettingsActionButton(
                                label = stringResource(R.string.listenbrainz_settings_link),
                                accent = false,
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Intent.ACTION_VIEW,
                                                ListenBrainzApi.SETTINGS_URL.toUri()
                                            ).apply {
                                                addCategory(Intent.CATEGORY_BROWSABLE)
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                when (val state = connectState) {
                    is ListenBrainzConnectUiState.Validating -> SettingsStatusRow(
                        text = stringResource(R.string.listenbrainz_validating),
                        icon = {
                            CircularProgressIndicator(
                                modifier = Modifier.size(FoamDimens.iconSmall),
                                color = FoamTheme.accentColor,
                                strokeWidth = 2.dp
                            )
                        }
                    )
                    is ListenBrainzConnectUiState.Success -> SettingsStatusRow(
                        text = stringResource(R.string.listenbrainz_connected),
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = FoamTheme.accentColor,
                                modifier = Modifier.size(FoamDimens.iconSmall)
                            )
                        }
                    )
                    is ListenBrainzConnectUiState.Failure -> SettingsStatusRow(
                        text = state.message
                            ?: stringResource(R.string.listenbrainz_invalid_token),
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = FoamTheme.accentColor,
                                modifier = Modifier.size(FoamDimens.iconSmall)
                            )
                        }
                    )
                    is ListenBrainzConnectUiState.Idle -> Unit
                }

                LaunchedEffect(connectState) {
                    if (connectState is ListenBrainzConnectUiState.Success) {
                        token = ""
                        delay(SUCCESS_STATE_RESET_DELAY_MS)
                        viewModel.resetConnectState()
                    }
                }

                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            }

            item {
                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    FoamSwitchItem(
                        title = stringResource(R.string.listenbrainz_scrobble),
                        description = if (account != null) {
                            stringResource(
                                R.string.listenbrainz_scrobble_desc,
                                settings.listenedThresholdPercent
                            )
                        } else {
                            stringResource(R.string.listenbrainz_scrobble_connect_first)
                        },
                        checked = settings.listenBrainzScrobblingEnabled,
                        onCheckedChange = viewModel::setScrobblingEnabled
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    FoamSwitchItem(
                        title = stringResource(R.string.scrobble_first_artist),
                        description = stringResource(R.string.scrobble_first_artist_desc),
                        checked = settings.scrobbleOnlyFirstArtist,
                        onCheckedChange = viewModel::setScrobbleOnlyFirstArtist
                    )
                }
            }
        }
    }
}

/** Pill-shaped single-line input matching the settings modal fields. */
@Composable
private fun TokenTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .foamSurfaceVariant()
            .padding(
                horizontal = FoamDimens.paddingLarge,
                vertical = FoamDimens.spacingStandard
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            BasicText(
                text = hint,
                style = FoamTheme.typography.body.copy(color = FoamTheme.colors.textSecondary)
            )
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

private const val SUCCESS_STATE_RESET_DELAY_MS = 2_600L
