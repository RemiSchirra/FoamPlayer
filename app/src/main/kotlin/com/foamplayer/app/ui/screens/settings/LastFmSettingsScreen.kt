package com.foamplayer.app.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicText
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
import com.foamplayer.scrobble.lastfm.LastFmApi
import com.foamplayer.app.ui.components.FoamCard
import com.foamplayer.app.ui.components.Quote
import com.foamplayer.app.ui.modals.LastFmCredentialsModal
import com.foamplayer.app.ui.modals.LastFmImportChoiceModal
import com.foamplayer.app.ui.modals.LastFmImportProgressModal
import com.foamplayer.app.ui.modals.LastFmImportResultModal
import com.foamplayer.app.ui.modals.LastFmLoginModal
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import kotlinx.coroutines.delay

/**
 * Settings > Misc > Last.fm: an account card (sign in, scrobbling, profile,
 * sign out) and a listening card (now-playing updates and first-artist
 * scrobbles), plus the scrobble history import. Tracks are submitted once they
 * pass the listening threshold configured in Settings > Library.
 */
@Composable
fun LastFmSettingsScreen(
    onBack: () -> Unit,
    viewModel: LastFmSettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val session by viewModel.session.collectAsState()
    val credentials by viewModel.credentials.collectAsState()
    val customApiKey by viewModel.customApiKey.collectAsState()
    val customApiSecret by viewModel.customApiSecret.collectAsState()
    val authState by viewModel.authState.collectAsState()
    val importState by viewModel.importState.collectAsState()
    val context = LocalContext.current
    val signedIn = session != null
    var showCredentialsModal by remember { mutableStateOf(false) }
    var showImportChoiceModal by remember { mutableStateOf(false) }
    var showLoginModal by remember { mutableStateOf(false) }

    BackHandler(enabled = authState is LastFmAuthUiState.Waiting) {
        viewModel.cancelAuthorization()
    }

    SettingsPage(
        title = stringResource(R.string.lastfm_section),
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
                        stringResource(R.string.lastfm_logged_in_as, username)
                    } else {
                        stringResource(R.string.lastfm_connected)
                    },
                    scrobbleTitle = stringResource(R.string.lastfm_scrobble),
                    scrobbleDescription = null,
                    scrobbleChecked = settings.lastFmScrobblingEnabled,
                    onScrobbleChange = viewModel::setScrobblingEnabled,
                    profileLabel = username?.let { stringResource(R.string.lastfm_open_profile) },
                    onOpenProfile = username?.let { { openUrl(context, LastFmApi.profileUrl(it)) } },
                    signOutLabel = stringResource(R.string.lastfm_log_out),
                    onSignOut = viewModel::disconnect,
                    signInLabel = stringResource(R.string.lastfm_log_in),
                    signInEnabled = authState !is LastFmAuthUiState.Waiting,
                    onSignIn = { showLoginModal = true }
                )

                ScrobbleAuthStatusRow(
                    status = authState.toScrobbleAuthStatus(),
                    waitingText = stringResource(R.string.lastfm_waiting_authorization),
                    connectedText = stringResource(R.string.lastfm_connected),
                    failureFallbackText = stringResource(R.string.lastfm_authorization_failed)
                )

                LaunchedEffect(authState) {
                    if (authState is LastFmAuthUiState.Success) {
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

                Spacer(modifier = Modifier.height(FoamDimens.spacingLarge))
            }

            item {
                SettingsSectionTitle(text = stringResource(R.string.scrobble_section_history))

                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))

                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(FoamDimens.paddingMedium)
                    ) {
                        BasicText(
                            text = stringResource(R.string.lastfm_import_history_title),
                            style = FoamTheme.typography.itemTitle
                        )
                        Spacer(modifier = Modifier.height(FoamDimens.spacingTiny))
                        BasicText(
                            text = stringResource(
                                if (session != null) {
                                    R.string.lastfm_import_history_desc
                                } else {
                                    R.string.lastfm_import_history_desc_logged_out
                                }
                            ),
                            style = FoamTheme.typography.body
                        )
                        Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
                        SettingsActionButton(
                            label = stringResource(R.string.lastfm_import_history_button),
                            enabled = session != null &&
                                    importState !is LastFmImportUiState.Running,
                            onClick = { showImportChoiceModal = true }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(FoamDimens.spacingMedium))
            }
        }
    }

    LastFmLoginModal(
        visible = showLoginModal,
        credentialSource = credentials.source,
        credentialsConfigured = credentials.isConfigured,
        waiting = authState is LastFmAuthUiState.Waiting,
        onDismiss = { showLoginModal = false },
        onOpenCredentials = { showCredentialsModal = true },
        onSignIn = {
            showLoginModal = false
            viewModel.startAuthorization(context)
        }
    )

    LastFmCredentialsModal(
        visible = showCredentialsModal,
        currentSource = credentials.source,
        appCredentialsConfigured = viewModel.appCredentialsConfigured,
        customApiKey = customApiKey,
        customApiSecret = customApiSecret,
        onDismiss = { showCredentialsModal = false },
        onUseAppCredentials = viewModel::useAppCredentials,
        onSaveCustomCredentials = viewModel::saveCustomCredentials
    )

    LastFmImportChoiceModal(
        visible = showImportChoiceModal,
        onDismiss = { showImportChoiceModal = false },
        onEraseAndImport = {
            showImportChoiceModal = false
            viewModel.importHistory(eraseHistory = true)
        },
        onImportWithoutErasing = {
            showImportChoiceModal = false
            viewModel.importHistory(eraseHistory = false)
        }
    )

    LastFmImportProgressModal(
        state = importState,
        onCancel = viewModel::cancelImport
    )

    LastFmImportResultModal(
        state = importState,
        onDismiss = viewModel::dismissImportResult
    )
}

private fun LastFmAuthUiState.toScrobbleAuthStatus(): ScrobbleAuthStatus = when (this) {
    is LastFmAuthUiState.Idle -> ScrobbleAuthStatus.Idle
    is LastFmAuthUiState.Waiting -> ScrobbleAuthStatus.Waiting
    is LastFmAuthUiState.Success -> ScrobbleAuthStatus.Success
    is LastFmAuthUiState.Failure -> ScrobbleAuthStatus.Failure(message)
}
