package com.foamplayer.app.scrobble.librefm

import com.foamplayer.app.audio.engine.AudioEngine
import com.foamplayer.app.data.repository.SettingsRepository
import com.foamplayer.app.scrobble.ConnectivityObserver
import com.foamplayer.app.scrobble.ScrobbleTarget
import com.foamplayer.app.scrobble.monitorScrobbling
import com.foamplayer.scrobble.Scrobble
import com.foamplayer.scrobble.ScrobbleTrack
import com.foamplayer.scrobble.lastfm.LastFmApiException
import com.foamplayer.scrobble.librefm.LibreFmClient
import com.foamplayer.scrobble.librefm.LibreFmSession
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
 * Bridges [AudioEngine] playback to Libre.fm while the feature is enabled and a
 * session is connected. See [monitorScrobbling] for the shared playback,
 * retry and offline-queue behaviour.
 */
@Singleton
class LibreFmScrobbler @Inject constructor(
    private val audioEngine: AudioEngine,
    private val settingsRepository: SettingsRepository,
    private val tokenStore: LibreFmTokenStore,
    private val scrobbleQueue: LibreFmScrobbleQueue,
    private val connectivityObserver: ConnectivityObserver,
    private val clientFactory: LibreFmClientFactory
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false
    private var syncJob: Job? = null

    fun start() {
        if (started) return
        started = true

        syncJob = scope.launch {
            combine(settingsRepository.settings, tokenStore.session) { settings, session ->
                ScrobblingState(
                    enabled = settings.libreFmScrobblingEnabled,
                    scrobbleOnlyFirstArtist = settings.scrobbleOnlyFirstArtist,
                    nowPlayingEnabled = settings.scrobbleNowPlayingEnabled,
                    session = session
                )
            }
                .distinctUntilChanged()
                .collectLatest { state ->
                    val session = state.session
                    if (!state.enabled || session == null) return@collectLatest
                    val client = clientFactory.create()
                    try {
                        monitorScrobbling(
                            audioEngine = audioEngine,
                            scrobbleQueue = scrobbleQueue,
                            connectivityObserver = connectivityObserver,
                            target = LibreFmTarget(client, session, tokenStore),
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
        val session: LibreFmSession?
    )

    private class LibreFmTarget(
        private val client: LibreFmClient,
        private val session: LibreFmSession,
        private val tokenStore: LibreFmTokenStore
    ) : ScrobbleTarget {
        override val maxBatchSize: Int = LibreFmClient.MAX_SCROBBLES_PER_REQUEST

        override suspend fun updateNowPlaying(track: ScrobbleTrack): Result<Unit> =
            client.updateNowPlaying(session, track)

        override suspend fun scrobble(scrobbles: List<Scrobble>): Result<Unit> =
            if (scrobbles.size == 1) {
                client.scrobble(session, scrobbles.first())
            } else {
                client.scrobbleBatch(session, scrobbles)
            }

        override fun isAuthenticationError(error: Throwable): Boolean =
            (error as? LastFmApiException)?.isInvalidSession == true

        override suspend fun onAuthenticationError() {
            tokenStore.clear()
        }
    }

    companion object {
        private const val LOG_TAG = "LibreFmScrobbler"
    }
}
