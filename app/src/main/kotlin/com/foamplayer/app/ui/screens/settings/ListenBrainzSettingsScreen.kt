package com.foamplayer.app.ui.screens.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.FoamSwitchItem
import com.foamplayer.app.ui.components.Quote
import com.foamplayer.app.ui.modals.ListenBrainzLoginModal
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.scrobble.listenbrainz.ListenBrainzApi
import kotlinx.coroutines.delay

/**
 * Settings > Misc > ListenBrainz: an account card (paste a user token to sign
 * in, scrobbling, profile, sign out) and a listening card (now-playing updates
 * and first-artist scrobbles). Tracks are submitted once they pass the
 * listening threshold configured in Settings > Library.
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
    var showLoginModal by remember { mutableStateOf(false) }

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
                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    val connected = account
                    val username = connected?.username?.takeIf { it.isNotBlank() }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (connected != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(FoamDimens.paddingMedium)
                            ) {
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
                            }

                            SettingsSectionDivider()

                            FoamSwitchItem(
                                title = stringResource(R.string.listenbrainz_scrobble),
                                checked = settings.listenBrainzScrobblingEnabled,
                                onCheckedChange = viewModel::setScrobblingEnabled
                            )

                            SettingsSectionDivider()

                            if (username != null) {
                                SettingsTextActionRow(
                                    label = stringResource(R.string.listenbrainz_open_profile),
                                    onClick = {
                                        openUrl(context, ListenBrainzApi.profileUrl(username))
                                    }
                                )

                                SettingsSectionDivider()
                            }

                            SettingsTextActionRow(
                                label = stringResource(R.string.listenbrainz_log_out),
                                onClick = viewModel::disconnect
                            )
                        } else {
                            SettingsTextActionRow(
                                label = stringResource(R.string.listenbrainz_log_in),
                                onClick = { showLoginModal = true }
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
                        delay(SUCCESS_STATE_RESET_DELAY_MS)
                        viewModel.resetConnectState()
                    }
                }

                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            }

            item {
                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        FoamSwitchItem(
                            title = stringResource(R.string.scrobble_now_playing),
                            checked = settings.scrobbleNowPlayingEnabled,
                            onCheckedChange = viewModel::setNowPlayingEnabled
                        )

                        SettingsSectionDivider()

                        FoamSwitchItem(
                            title = stringResource(R.string.scrobble_first_artist),
                            checked = settings.scrobbleOnlyFirstArtist,
                            onCheckedChange = viewModel::setScrobbleOnlyFirstArtist
                        )
                    }
                }
            }
        }
    }

    ListenBrainzLoginModal(
        visible = showLoginModal,
        validating = connectState is ListenBrainzConnectUiState.Validating,
        onDismiss = { showLoginModal = false },
        onConnect = { token ->
            showLoginModal = false
            viewModel.connect(token)
        }
    )
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        )
    }
}

private const val SUCCESS_STATE_RESET_DELAY_MS = 2_600L
