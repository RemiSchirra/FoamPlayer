package com.foamplayer.app.data.mix

import com.foamplayer.app.data.db.entities.TrackEntity

/** Marker for a track with no credited artist, album or genre. */
internal const val UNKNOWN_GROUP = "\u0000unknown"

/**
 * The parsed multi-value fields of one track. [String.multiValues] splits and
 * normalizations run once per track instead of once per candidate visit, so
 * modifiers and sources stop re-splitting shared strings on every draw.
 */
internal class TrackKeys(track: TrackEntity) {
    /** Lowercased credited-artist values (may be empty). */
    val artists: List<String> = track.artist.multiValues().map(String::lowercase).distinct()

    /** Artist group keys: [artists], or the unknown marker when uncredited. */
    val artistGroups: List<String> = artists.ifEmpty { listOf(UNKNOWN_GROUP) }

    /** Lowercased genre values (may be empty). */
    val genres: List<String> = track.genre.multiValues().map(String::lowercase).distinct()

    /** Lowercased album group key. */
    val albumGroup: String = track.album.trim().ifEmpty { UNKNOWN_GROUP }.lowercase()
}

/**
 * Batch-local cache of [TrackKeys]: one parse per track per [MixEngine.generate]
 * call, shared by every source, modifier and slot. Cache lifetime is a single
 * batch, so library edits between refills can never serve stale keys.
 */
class TrackKeyCache {
    private val byId = HashMap<Long, TrackKeys>()

    internal fun keys(track: TrackEntity): TrackKeys = byId.getOrPut(track.id) { TrackKeys(track) }
}
