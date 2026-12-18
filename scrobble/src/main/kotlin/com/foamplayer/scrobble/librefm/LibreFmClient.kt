package com.foamplayer.scrobble.librefm

import com.foamplayer.scrobble.Scrobble
import com.foamplayer.scrobble.ScrobbleTrack
import com.foamplayer.scrobble.lastfm.LastFmClient
import com.foamplayer.scrobble.lastfm.LastFmLogger
import com.foamplayer.scrobble.lastfm.LastFmSessionResult
import io.ktor.client.HttpClient

/**
 * Client for Libre.fm's GNU FM API. Libre.fm implements the Last.fm 2.0
 * methods (`auth.getToken`, `auth.getSession`, `track.updateNowPlaying`,
 * `track.scrobble`), so this is a thin wrapper around [LastFmClient] with
 * Libre.fm's endpoints and the fixed GNU FM credentials.
 */
class LibreFmClient(
    logger: LastFmLogger? = null,
    httpClient: HttpClient? = null
) {
    private val delegate = LastFmClient(
        apiKey = LibreFmApi.API_KEY,
        apiSecret = LibreFmApi.API_SECRET,
        logger = logger,
        httpClient = httpClient,
        baseUrl = LibreFmApi.BASE_URL,
        authPageUrl = LibreFmApi.AUTH_PAGE_URL
    )

    /** GNU FM needs no per-build credentials, so this is always configured. */
    val isConfigured: Boolean get() = true

    suspend fun createAuthorizationSession(): Result<LibreFmAuthorizationSession> =
        delegate.createAuthorizationSession()

    suspend fun fetchSession(token: String): LastFmSessionResult =
        delegate.fetchSession(token)

    suspend fun updateNowPlaying(
        session: LibreFmSession,
        track: ScrobbleTrack
    ): Result<Unit> = delegate.updateNowPlaying(session, track)

    suspend fun scrobble(
        session: LibreFmSession,
        scrobble: Scrobble
    ): Result<Unit> = delegate.scrobble(session, scrobble)

    suspend fun scrobbleBatch(
        session: LibreFmSession,
        scrobbles: List<Scrobble>
    ): Result<Unit> = delegate.scrobbleBatch(session, scrobbles)

    fun close() = delegate.close()

    companion object {
        /** GNU FM accepts at most 50 scrobbles per `track.scrobble` call. */
        const val MAX_SCROBBLES_PER_REQUEST = LastFmClient.MAX_SCROBBLES_PER_REQUEST
    }
}
