package com.foamplayer.app.scrobble.listenbrainz

import com.foamplayer.app.audio.engine.AudioEngine
import com.foamplayer.app.data.repository.SettingsRepository
import com.foamplayer.app.scrobble.ConnectivityObserver
import com.foamplayer.app.scrobble.ScrobbleTarget
import com.foamplayer.app.scrobble.monitorScrobbling
import com.foamplayer.scrobble.Scrobble
import com.foamplayer.scrobble.ScrobbleTrack
import com.foamplayer.scrobble.listenbrainz.ListenBrainzApiException
import com.foamplayer.scrobble.listenbrainz.ListenBrainzApi
import com.foamplayer.scrobble.listenbrainz.ListenBrainzClient
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Bridges [AudioEngine] playback to ListenBrainz while the feature is enabled
 * and a user token is stored. See [monitorScrobbling] for the shared playback,
 * retry and offline-queue behaviour.
 */
@Singleton
class ListenBrainzScrobbler @Inject constructor(
    private val audioEngine: AudioEngine,
    private val settingsRepository: SettingsRepository,
    private val tokenStore: ListenBrainzTokenStore,
    private val scrobbleQueue: ListenBrainzScrobbleQueue,
    private val connectivityObserver: ConnectivityObserver,
    private val clientFactory: ListenBrainzClientFactory
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false
    private var syncJob: Job? = null

    fun start() {
        if (started) return
        started = true

        syncJob = scope.launch {
            combine(settingsRepository.settings, tokenStore.account) { settings, account ->
                ScrobblingState(
                    enabled = settings.listenBrainzScrobblingEnabled,
                    scrobbleOnlyFirstArtist = settings.scrobbleOnlyFirstArtist,
                    nowPlayingEnabled = settings.scrobbleNowPlayingEnabled,
                    account = account
                )
            }
                .distinctUntilChanged()
                .collectLatest { state ->
                    val account = state.account
                    if (!state.enabled || account == null) return@collectLatest
                    val client = clientFactory.create()
                    try {
                        monitorScrobbling(
                            audioEngine = audioEngine,
                            scrobbleQueue = scrobbleQueue,
                            connectivityObserver = connectivityObserver,
                            target = ListenBrainzTarget(client, account, tokenStore),
                            scrobbleOnlyFirstArtist = state.scrobbleOnlyFirstArtist,
                            nowPlayingEnabled = state.nowPlayingEnabled,
                            logTag = LOG_TAG
                        )
                    } finally {
                        client.close()
                    }
                }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        syncJob?.cancel()
        syncJob = null
    }

    private data class ScrobblingState(
        val enabled: Boolean,
        val scrobbleOnlyFirstArtist: Boolean,
        val nowPlayingEnabled: Boolean,
        val account: ListenBrainzAccount?
    )

    private class ListenBrainzTarget(
        private val client: ListenBrainzClient,
        private val account: ListenBrainzAccount,
        private val tokenStore: ListenBrainzTokenStore
    ) : ScrobbleTarget {
        override val maxBatchSize: Int = ListenBrainzApi.MAX_LISTENS_PER_REQUEST

        override suspend fun updateNowPlaying(track: ScrobbleTrack): Result<Unit> =
            client.updateNowPlaying(account.token, track)

        override suspend fun scrobble(scrobbles: List<Scrobble>): Result<Unit> =
            if (scrobbles.size == 1) {
                client.submitListen(account.token, scrobbles.first())
            } else {
                client.submitListens(account.token, scrobbles)
            }

        override fun isAuthenticationError(error: Throwable): Boolean =
            (error as? ListenBrainzApiException)?.isUnauthorized == true

        override suspend fun onAuthenticationError() {
            tokenStore.clear()
        }
    }

    companion object {
        private const val LOG_TAG = "ListenBrainzScrobbler"
    }
}
