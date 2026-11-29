package com.foamplayer.app.scrobble.librefm

import android.util.Log
import com.foamplayer.scrobble.lastfm.LastFmLogger
import com.foamplayer.scrobble.librefm.LibreFmClient
import javax.inject.Inject
import javax.inject.Singleton

/** Builds a [LibreFmClient] for the scrobbler and the settings screen. */
@Singleton
class LibreFmClientFactory @Inject constructor() {

    fun create(): LibreFmClient = LibreFmClient(
        logger = LastFmLogger { message -> Log.d(LOG_TAG, message) }
    )

    companion object {
        private const val LOG_TAG = "LibreFm"
    }
}
