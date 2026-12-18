package com.foamplayer.app.ui.screens.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.foamplayer.app.R
import com.foamplayer.scrobble.listenbrainz.ListenBrainzApi
import com.foamplayer.app.ui.modals.ListenBrainzLoginModal
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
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
                SettingsSectionTitle(text = stringResource(R.string.scrobble_section_account))

                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                val username = account?.username?.takeIf { it.isNotBlank() }

                ScrobbleAccountCard(
                    signedIn = account != null,
                    signedInText = if (username != null) {
                        stringResource(R.string.listenbrainz_logged_in_as, username)
                    } else {
                        stringResource(R.string.listenbrainz_connected)
                    },
                    scrobbleTitle = stringResource(R.string.listenbrainz_scrobble),
                    scrobbleDescription = null,
                    scrobbleChecked = settings.listenBrainzScrobblingEnabled,
                    onScrobbleChange = viewModel::setScrobblingEnabled,
                    profileLabel = username?.let { stringResource(R.string.listenbrainz_open_profile) },
                    onOpenProfile = username?.let { { openUrl(context, ListenBrainzApi.profileUrl(it)) } },
                    signOutLabel = stringResource(R.string.listenbrainz_log_out),
                    onSignOut = viewModel::disconnect,
                    signInLabel = stringResource(R.string.listenbrainz_log_in),
                    onSignIn = { showLoginModal = true }
                )

                ScrobbleAuthStatusRow(
                    status = connectState.toScrobbleAuthStatus(),
                    waitingText = stringResource(R.string.listenbrainz_validating),
                    connectedText = stringResource(R.string.listenbrainz_connected),
                    failureFallbackText = stringResource(R.string.listenbrainz_invalid_token)
                )

                LaunchedEffect(connectState) {
                    if (connectState is ListenBrainzConnectUiState.Success) {
                        delay(SUCCESS_STATE_RESET_DELAY_MS)
                        viewModel.resetConnectState()
                    }
                }

                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item {
                SettingsSectionTitle(text = stringResource(R.string.scrobble_section_listening))

                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                ScrobbleListeningCard(
                    nowPlayingEnabled = settings.scrobbleNowPlayingEnabled,
                    onNowPlayingChange = viewModel::setNowPlayingEnabled,
                    firstArtistOnlyEnabled = settings.scrobbleOnlyFirstArtist,
                    onFirstArtistOnlyChange = viewModel::setScrobbleOnlyFirstArtist
                )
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

private fun ListenBrainzConnectUiState.toScrobbleAuthStatus(): ScrobbleAuthStatus = when (this) {
    is ListenBrainzConnectUiState.Idle -> ScrobbleAuthStatus.Idle
    is ListenBrainzConnectUiState.Validating -> ScrobbleAuthStatus.Waiting
    is ListenBrainzConnectUiState.Success -> ScrobbleAuthStatus.Success
    is ListenBrainzConnectUiState.Failure -> ScrobbleAuthStatus.Failure(message)
}
