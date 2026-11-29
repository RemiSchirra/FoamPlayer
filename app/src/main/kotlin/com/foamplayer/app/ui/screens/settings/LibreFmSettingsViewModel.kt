package com.foamplayer.app.ui.screens.settings

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foamplayer.app.data.repository.SettingsRepository
import com.foamplayer.app.data.settings.AppSettings
import com.foamplayer.app.scrobble.librefm.LibreFmClientFactory
import com.foamplayer.app.scrobble.librefm.LibreFmTokenStore
import com.foamplayer.scrobble.librefm.LibreFmClient
import com.foamplayer.scrobble.lastfm.LastFmSessionResult
import com.foamplayer.scrobble.librefm.LibreFmSession
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Libre.fm browser authorization flow states surfaced in the settings screen. */
sealed interface LibreFmAuthUiState {
    data object Idle : LibreFmAuthUiState
    data object Waiting : LibreFmAuthUiState
    data object Success : LibreFmAuthUiState
    data class Failure(val message: String?) : LibreFmAuthUiState
}

@HiltViewModel
class LibreFmSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val tokenStore: LibreFmTokenStore,
    private val clientFactory: LibreFmClientFactory
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val session: StateFlow<LibreFmSession?> = tokenStore.session
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _authState = MutableStateFlow<LibreFmAuthUiState>(LibreFmAuthUiState.Idle)
    val authState: StateFlow<LibreFmAuthUiState> = _authState.asStateFlow()

    private var authJob: Job? = null

    fun setScrobblingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setLibreFmScrobblingEnabled(enabled)
        }
    }

    fun setNowPlayingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setScrobbleNowPlayingEnabled(enabled)
        }
    }

    fun setScrobbleOnlyFirstArtist(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setScrobbleOnlyFirstArtist(enabled)
        }
    }

    /**
     * Requests a token, opens Libre.fm's authorization page and polls until
     * the user approves it or [AUTHORIZATION_TIMEOUT_MS] elapses.
     */
    fun startAuthorization(context: Context) {
        if (authJob?.isActive == true) return
        _authState.value = LibreFmAuthUiState.Waiting

        authJob = viewModelScope.launch {
            val client = clientFactory.create()
            try {
                val authorization = client.createAuthorizationSession().getOrElse { error ->
                    _authState.value = LibreFmAuthUiState.Failure(error.message)
                    return@launch
                }

                val launched = runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, authorization.authorizationUrl.toUri()).apply {
                            addCategory(Intent.CATEGORY_BROWSABLE)
                        }
                    )
                }.isSuccess

                if (!launched) {
                    _authState.value = LibreFmAuthUiState.Failure(null)
                    return@launch
                }

                pollForSession(client, authorization.token)
            } finally {
                client.close()
            }
        }
    }

    private suspend fun pollForSession(client: LibreFmClient, token: String) {
        val deadline = System.currentTimeMillis() + AUTHORIZATION_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            delay(POLL_INTERVAL_MS)
            when (val result = client.fetchSession(token)) {
                is LastFmSessionResult.Authorized -> {
                    tokenStore.save(result.session)
                    _authState.value = LibreFmAuthUiState.Success
                    return
                }
                is LastFmSessionResult.Pending -> Unit
                is LastFmSessionResult.Failed -> {
                    _authState.value = LibreFmAuthUiState.Failure(result.message)
                    return
                }
            }
        }
        _authState.value = LibreFmAuthUiState.Failure(null)
    }

    fun cancelAuthorization() {
        authJob?.cancel()
        authJob = null
        if (_authState.value is LibreFmAuthUiState.Waiting) {
            _authState.value = LibreFmAuthUiState.Idle
        }
    }

    fun disconnect() {
        cancelAuthorization()
        viewModelScope.launch {
            tokenStore.clear()
        }
    }

    /** Returns to Idle unless an authorization is still waiting. */
    fun resetAuthState() {
        if (_authState.value !is LibreFmAuthUiState.Waiting) {
            _authState.value = LibreFmAuthUiState.Idle
        }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 2_000L
        private const val AUTHORIZATION_TIMEOUT_MS = 3 * 60_000L
    }
}
