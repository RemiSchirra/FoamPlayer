package com.foamplayer.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foamplayer.app.data.repository.SettingsRepository
import com.foamplayer.app.data.settings.AppSettings
import com.foamplayer.app.scrobble.listenbrainz.ListenBrainzAccount
import com.foamplayer.app.scrobble.listenbrainz.ListenBrainzClientFactory
import com.foamplayer.app.scrobble.listenbrainz.ListenBrainzTokenStore
import com.foamplayer.scrobble.listenbrainz.ListenBrainzTokenResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** State of the "paste a user token" connection flow. */
sealed interface ListenBrainzConnectUiState {
    data object Idle : ListenBrainzConnectUiState
    data object Validating : ListenBrainzConnectUiState
    data class Success(val username: String) : ListenBrainzConnectUiState
    data class Failure(val message: String?) : ListenBrainzConnectUiState
}

@HiltViewModel
class ListenBrainzSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val tokenStore: ListenBrainzTokenStore,
    private val clientFactory: ListenBrainzClientFactory
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val account: StateFlow<ListenBrainzAccount?> = tokenStore.account
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _connectState =
        MutableStateFlow<ListenBrainzConnectUiState>(ListenBrainzConnectUiState.Idle)
    val connectState: StateFlow<ListenBrainzConnectUiState> = _connectState.asStateFlow()

    private var connectJob: Job? = null

    fun setScrobblingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setListenBrainzScrobblingEnabled(enabled)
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

    /** Validates the token against ListenBrainz, then stores it on success. */
    fun connect(token: String) {
        if (connectJob?.isActive == true) return
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            _connectState.value = ListenBrainzConnectUiState.Failure(null)
            return
        }

        connectJob = viewModelScope.launch {
            _connectState.value = ListenBrainzConnectUiState.Validating
            val client = clientFactory.create()
            try {
                when (val result = client.validateToken(trimmed)) {
                    is ListenBrainzTokenResult.Valid -> {
                        tokenStore.save(trimmed, result.user.username)
                        _connectState.value =
                            ListenBrainzConnectUiState.Success(result.user.username)
                    }
                    is ListenBrainzTokenResult.Invalid ->
                        _connectState.value = ListenBrainzConnectUiState.Failure(null)
                    is ListenBrainzTokenResult.Failed ->
                        _connectState.value = ListenBrainzConnectUiState.Failure(result.message)
                }
            } finally {
                client.close()
            }
        }
    }

    fun disconnect() {
        connectJob?.cancel()
        connectJob = null
        _connectState.value = ListenBrainzConnectUiState.Idle
        viewModelScope.launch {
            tokenStore.clear()
        }
    }

    /** Returns to Idle unless a validation is still running. */
    fun resetConnectState() {
        if (_connectState.value !is ListenBrainzConnectUiState.Validating) {
            _connectState.value = ListenBrainzConnectUiState.Idle
        }
    }
}
