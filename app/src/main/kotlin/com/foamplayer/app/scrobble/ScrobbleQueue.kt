package com.foamplayer.app.scrobble

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.foamplayer.scrobble.Scrobble
import com.foamplayer.scrobble.ScrobbleTrack
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** JSON shape of one queued scrobble in the DataStore. */
@Serializable
private data class PendingScrobbleDto(
    val artist: String,
    val title: String,
    val album: String? = null,
    val albumArtist: String? = null,
    val durationSeconds: Int? = null,
    val trackNumber: Int? = null,
    val timestampSeconds: Long
)

private fun Scrobble.toDto() = PendingScrobbleDto(
    artist = track.artist,
    title = track.title,
    album = track.album,
    albumArtist = track.albumArtist,
    durationSeconds = track.durationSeconds,
    trackNumber = track.trackNumber,
    timestampSeconds = timestampSeconds
)

private fun PendingScrobbleDto.toScrobble() = Scrobble(
    track = ScrobbleTrack(
        artist = artist,
        title = title,
        album = album,
        albumArtist = albumArtist,
        durationSeconds = durationSeconds,
        trackNumber = trackNumber
    ),
    timestampSeconds = timestampSeconds
)

/** The operations [monitorScrobbling] needs from a provider's offline backlog. */
interface ScrobbleStore {
    val pending: Flow<List<Scrobble>>

    suspend fun enqueue(scrobble: Scrobble)

    suspend fun enqueueAll(scrobbles: List<Scrobble>)

    suspend fun removeAll(scrobbles: List<Scrobble>)
}

/**
 * Persists scrobbles captured while a service was unreachable so they can be
 * submitted later, once connectivity returns.
 *
 * Every service gets its own instance (and DataStore key) through a small
 * provider-specific wrapper, so one service's backlog never blocks another's.
 * Entries are kept in chronological order (oldest first) and deduplicated on
 * submit. The queue is capped at [MAX_PENDING_SCROBBLES], dropping the oldest
 * entries: scrobbling services ignore listens older than roughly two weeks.
 */
class ScrobbleQueue(
    private val dataStore: DataStore<Preferences>,
    storageKey: String
) : ScrobbleStore {
    private val key = stringPreferencesKey(storageKey)
    private val json = Json { ignoreUnknownKeys = true }

    /** Pending scrobbles in chronological order (oldest first). */
    override val pending: Flow<List<Scrobble>> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> preferences[key].toScrobbles() }

    override suspend fun enqueue(scrobble: Scrobble) = enqueueAll(listOf(scrobble))

    /** Appends scrobbles, deduplicated and capped at [MAX_PENDING_SCROBBLES]. */
    override suspend fun enqueueAll(scrobbles: List<Scrobble>) {
        if (scrobbles.isEmpty()) return
        dataStore.edit { preferences ->
            val existing = preferences[key].toScrobbles()
            val updated = (existing + scrobbles)
                .distinctBy { it.deduplicationKey }
                .sortedBy { it.timestampSeconds }
                .takeLast(MAX_PENDING_SCROBBLES)
            preferences[key] = updated.encode()
        }
    }

    /** Removes the given scrobbles, e.g. after a batch was accepted by a service. */
    override suspend fun removeAll(scrobbles: List<Scrobble>) {
        if (scrobbles.isEmpty()) return
        dataStore.edit { preferences ->
            val existing = preferences[key].toScrobbles()
            val removed = scrobbles.map { it.deduplicationKey }.toSet()
            val updated = existing.filter { it.deduplicationKey !in removed }
            preferences[key] = updated.encode()
        }
    }

    private fun List<Scrobble>.encode(): String =
        json.encodeToString(
            ListSerializer(PendingScrobbleDto.serializer()),
            map { it.toDto() }
        )

    private fun String?.toScrobbles(): List<Scrobble> {
        if (isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString(
                ListSerializer(PendingScrobbleDto.serializer()),
                this
            ).map { it.toScrobble() }
        }.getOrDefault(emptyList())
    }

    private val Scrobble.deduplicationKey: String
        get() = "${track.artist}:${track.title}:${track.album.orEmpty()}:$timestampSeconds"

    companion object {
        /** Upper bound for the offline backlog, oldest entries dropped beyond it. */
        const val MAX_PENDING_SCROBBLES = 1_000
    }
}
