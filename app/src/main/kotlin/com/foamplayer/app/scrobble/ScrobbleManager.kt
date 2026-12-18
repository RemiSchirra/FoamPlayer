package com.foamplayer.app.scrobble

import com.foamplayer.app.scrobble.lastfm.LastFmScrobbler
import com.foamplayer.app.scrobble.librefm.LibreFmScrobbler
import com.foamplayer.app.scrobble.listenbrainz.ListenBrainzScrobbler
import javax.inject.Inject
import javax.inject.Singleton

/** Starts every scrobbling service; each one only runs while enabled. */
@Singleton
class ScrobbleManager @Inject constructor(
    private val lastFmScrobbler: LastFmScrobbler,
    private val libreFmScrobbler: LibreFmScrobbler,
    private val listenBrainzScrobbler: ListenBrainzScrobbler
) {
    fun start() {
        lastFmScrobbler.start()
        libreFmScrobbler.start()
        listenBrainzScrobbler.start()
    }

    fun stop() {
        lastFmScrobbler.stop()
        libreFmScrobbler.stop()
        listenBrainzScrobbler.stop()
    }
}
