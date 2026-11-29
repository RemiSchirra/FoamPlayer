package com.foamplayer.app.ui.screens.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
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
import com.foamplayer.app.ui.modals.LibreFmLoginModal
import com.foamplayer.app.ui.navigation.LocalBottomBarClearance
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.scrobble.librefm.LibreFmApi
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
                FoamCard(modifier = Modifier.fillMaxWidth()) {
                    val username = session?.username?.takeIf { it.isNotBlank() }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (session != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(FoamDimens.paddingMedium)
                            ) {
                                BasicText(
                                    text = if (username != null) {
                                        stringResource(R.string.librefm_logged_in_as, username)
                                    } else {
                                        stringResource(R.string.librefm_connected)
                                    },
                                    style = FoamTheme.typography.titleMedium
                                )
                            }

                            SettingsSectionDivider()

                            FoamSwitchItem(
                                title = stringResource(R.string.librefm_scrobble),
                                checked = settings.libreFmScrobblingEnabled,
                                onCheckedChange = viewModel::setScrobblingEnabled
                            )

                            SettingsSectionDivider()

                            if (username != null) {
                                SettingsTextActionRow(
                                    label = stringResource(R.string.librefm_open_profile),
                                    onClick = {
                                        openUrl(context, LibreFmApi.profileUrl(username))
                                    }
                                )

                                SettingsSectionDivider()
                            }

                            SettingsTextActionRow(
                                label = stringResource(R.string.librefm_log_out),
                                onClick = viewModel::disconnect
                            )
                        } else {
                            SettingsTextActionRow(
                                label = stringResource(R.string.librefm_log_in),
                                enabled = authState !is LibreFmAuthUiState.Waiting,
                                onClick = { showLoginModal = true }
                            )
                        }
                    }
                }

                when (val state = authState) {
                    is LibreFmAuthUiState.Waiting -> SettingsStatusRow(
                        text = stringResource(R.string.librefm_waiting_authorization),
                        icon = {
                            CircularProgressIndicator(
                                modifier = Modifier.size(FoamDimens.iconSmall),
                                color = FoamTheme.accentColor,
                                strokeWidth = 2.dp
                            )
                        }
                    )
                    is LibreFmAuthUiState.Success -> SettingsStatusRow(
                        text = stringResource(R.string.librefm_connected),
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = FoamTheme.accentColor,
                                modifier = Modifier.size(FoamDimens.iconSmall)
                            )
                        }
                    )
                    is LibreFmAuthUiState.Failure -> SettingsStatusRow(
                        text = state.message
                            ?: stringResource(R.string.librefm_authorization_failed),
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = FoamTheme.accentColor,
                                modifier = Modifier.size(FoamDimens.iconSmall)
                            )
                        }
                    )
                    is LibreFmAuthUiState.Idle -> Unit
                }

                LaunchedEffect(authState) {
                    if (authState is LibreFmAuthUiState.Success) {
                        delay(SUCCESS_STATE_RESET_DELAY_MS)
                        viewModel.resetAuthState()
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
