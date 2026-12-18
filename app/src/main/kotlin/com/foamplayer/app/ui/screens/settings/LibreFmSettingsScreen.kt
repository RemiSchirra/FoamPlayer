package com.foamplayer.app.ui.screens.settings

import androidx.activity.compose.BackHandler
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
import com.foamplayer.scrobble.librefm.LibreFmApi
import com.foamplayer.app.ui.modals.LibreFmLoginModal
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import kotlinx.coroutines.delay

/**
 * Settings > Misc > Libre.fm: an account card (sign in, scrobbling, profile,
 * sign out) and a listening card (now-playing updates and first-artist
 * scrobbles). Tracks are submitted once they pass the listening threshold
 * configured in Settings > Library.
 */
@Composable
fun LibreFmSettingsScreen(
    onBack: () -> Unit,
    viewModel: LibreFmSettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val session by viewModel.session.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val context = LocalContext.current
    val signedIn = session != null
    var showLoginModal by remember { mutableStateOf(false) }

    BackHandler(enabled = authState is LibreFmAuthUiState.Waiting) {
        viewModel.cancelAuthorization()
    }

    SettingsPage(
        title = stringResource(R.string.librefm_section),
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

                val username = session?.username?.takeIf { it.isNotBlank() }

                ScrobbleAccountCard(
                    signedIn = signedIn,
                    signedInText = if (username != null) {
                        stringResource(R.string.librefm_logged_in_as, username)
                    } else {
                        stringResource(R.string.librefm_connected)
                    },
                    scrobbleTitle = stringResource(R.string.librefm_scrobble),
                    scrobbleDescription = null,
                    scrobbleChecked = settings.libreFmScrobblingEnabled,
                    onScrobbleChange = viewModel::setScrobblingEnabled,
                    profileLabel = username?.let { stringResource(R.string.librefm_open_profile) },
                    onOpenProfile = username?.let { { openUrl(context, LibreFmApi.profileUrl(it)) } },
                    signOutLabel = stringResource(R.string.librefm_log_out),
                    onSignOut = viewModel::disconnect,
                    signInLabel = stringResource(R.string.librefm_log_in),
                    signInEnabled = authState !is LibreFmAuthUiState.Waiting,
                    onSignIn = { showLoginModal = true }
                )

                ScrobbleAuthStatusRow(
                    status = authState.toScrobbleAuthStatus(),
                    waitingText = stringResource(R.string.librefm_waiting_authorization),
                    connectedText = stringResource(R.string.librefm_connected),
                    failureFallbackText = stringResource(R.string.librefm_authorization_failed)
                )

                LaunchedEffect(authState) {
                    if (authState is LibreFmAuthUiState.Success) {
                        delay(SUCCESS_STATE_RESET_DELAY_MS)
                        viewModel.resetAuthState()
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

    LibreFmLoginModal(
        visible = showLoginModal,
        waiting = authState is LibreFmAuthUiState.Waiting,
        onDismiss = { showLoginModal = false },
        onSignIn = {
            showLoginModal = false
            viewModel.startAuthorization(context)
        }
    )
}

private fun LibreFmAuthUiState.toScrobbleAuthStatus(): ScrobbleAuthStatus = when (this) {
    is LibreFmAuthUiState.Idle -> ScrobbleAuthStatus.Idle
    is LibreFmAuthUiState.Waiting -> ScrobbleAuthStatus.Waiting
    is LibreFmAuthUiState.Success -> ScrobbleAuthStatus.Success
    is LibreFmAuthUiState.Failure -> ScrobbleAuthStatus.Failure(message)
}
