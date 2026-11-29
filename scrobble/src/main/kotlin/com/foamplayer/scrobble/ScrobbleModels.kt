package com.foamplayer.scrobble

/**
 * The track fields every scrobbling service accepts. Services map the fields
 * they do not support (for example ListenBrainz has no album artist) when they
 * build their request payload.
 */
data class ScrobbleTrack(
    val artist: String,
    val title: String,
    val album: String? = null,
    val albumArtist: String? = null,
    val durationSeconds: Int? = null,
    val trackNumber: Int? = null
) {
    val isValid: Boolean get() = artist.isNotBlank() && title.isNotBlank()
}

/**
 * One completed listen. [timestampSeconds] is when the track started playing,
 * as every supported service expects it.
 */
data class Scrobble(
    val track: ScrobbleTrack,
    val timestampSeconds: Long
)
