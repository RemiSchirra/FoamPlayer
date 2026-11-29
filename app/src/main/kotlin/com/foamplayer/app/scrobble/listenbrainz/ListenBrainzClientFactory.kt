package com.foamplayer.app.scrobble.listenbrainz

import android.util.Log
import com.foamplayer.scrobble.listenbrainz.ListenBrainzClient
import javax.inject.Inject
import javax.inject.Singleton

/** Builds a [ListenBrainzClient] for the scrobbler and the settings screen. */
@Singleton
class ListenBrainzClientFactory @Inject constructor() {

    fun create(): ListenBrainzClient = ListenBrainzClient(
        logger = { message -> Log.d(LOG_TAG, message) }
    )

    companion object {
        private const val LOG_TAG = "ListenBrainz"
    }
}
