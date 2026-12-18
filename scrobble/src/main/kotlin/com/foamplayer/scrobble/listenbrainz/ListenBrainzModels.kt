package com.foamplayer.scrobble.listenbrainz

/** The ListenBrainz account a user token belongs to. */
data class ListenBrainzUser(val username: String)

/** Result of checking a user token with `GET /1/validate-token`. */
sealed interface ListenBrainzTokenResult {
    data class Valid(val user: ListenBrainzUser) : ListenBrainzTokenResult
    data object Invalid : ListenBrainzTokenResult
    data class Failed(val message: String?) : ListenBrainzTokenResult
}

/** A structured HTTP/API error returned by ListenBrainz. */
class ListenBrainzApiException(
    val code: Int,
    message: String
) : Exception(message) {
    /** The user token was revoked or is no longer accepted. */
    val isUnauthorized: Boolean get() = code == 401
}
