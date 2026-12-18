package com.foamplayer.scrobble.listenbrainz

/** Endpoints and limits of the ListenBrainz core API. */
object ListenBrainzApi {
    const val BASE_URL = "https://api.listenbrainz.org/1/"
    const val SETTINGS_URL = "https://listenbrainz.org/settings/"

    /** The user's public profile page on the ListenBrainz website. */
    fun profileUrl(username: String): String = "https://listenbrainz.org/user/$username"

    /** Maximum number of listens accepted by one `submit-listens` request. */
    const val MAX_LISTENS_PER_REQUEST = 1000

    /** Reported in `additional_info.submission_client`. */
    const val CLIENT_NAME = "FoamPlayer"
}
