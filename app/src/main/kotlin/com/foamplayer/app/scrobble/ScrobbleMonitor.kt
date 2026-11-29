package com.foamplayer.app.scrobble

import android.util.Log
import com.foamplayer.app.audio.engine.AudioEngine
import com.foamplayer.app.data.db.entities.TrackEntity
import com.foamplayer.scrobble.Scrobble
import com.foamplayer.scrobble.ScrobbleTrack
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * One connected scrobbling service. Each provider adapts its client to this
 * interface so the playback, retry and offline-queue logic lives in one place.
 */
internal interface ScrobbleTarget {
    /** Maximum number of scrobbles one request may carry. */
    val maxBatchSize: Int

    suspend fun updateNowPlaying(track: ScrobbleTrack): Result<Unit>

    suspend fun scrobble(scrobbles: List<Scrobble>): Result<Unit>

    /** Whether [error] means the stored account is no longer valid. */
    fun isAuthenticationError(error: Throwable): Boolean

    /** Drops the stored account so the settings screen shows its disconnected state. */
    suspend fun onAuthenticationError()
}

/**
 * Bridges [AudioEngine] playback to one scrobbling service while its feature is
 * enabled and an account is connected.
 *
 * - Sends a now-playing update when the playing track changes, unless
 *   [nowPlayingEnabled] is off.
 * - Submits one scrobble per track, driven by the same listen threshold as the
 *   library's play counter ([AudioEngine.listenedTrackEvents]).
 * - When "scrobble only the first artist" is enabled, multi-artist tracks
 *   (the app-wide "; " convention) are submitted with their first credited
 *   artist only.
 * - Failed scrobbles are kept in the provider's [ScrobbleQueue] and drained in
 *   batches once connectivity returns; authentication failures never enqueue.
 */
internal suspend fun monitorScrobbling(
    audioEngine: AudioEngine,
    scrobbleQueue: ScrobbleStore,
    connectivityObserver: ConnectivityObserver,
    target: ScrobbleTarget,
    scrobbleOnlyFirstArtist: Boolean,
    nowPlayingEnabled: Boolean,
    logTag: String
) = coroutineScope {
    if (nowPlayingEnabled) {
        var lastNowPlayingSignature: String? = null

        launch {
            audioEngine.playbackState.collectLatest { state ->
                val track = state.currentTrack
                if (!state.isPlaying || track == null || !track.canScrobble) {
                    return@collectLatest
                }

                val signature = "${track.id}:${track.title}:${track.artist}"
                if (signature == lastNowPlayingSignature) return@collectLatest

                // Collapse rapid skips into a single now-playing update.
                delay(NOW_PLAYING_DEBOUNCE_MS.milliseconds)
                val result = target.updateNowPlaying(track.toScrobbleTrack(scrobbleOnlyFirstArtist))
                if (result.isSuccess) {
                    lastNowPlayingSignature = signature
                    Log.d(logTag, "now playing: ${track.artist} - ${track.title}")
                } else {
                    handleFailure(logTag, target, "updateNowPlaying", result.exceptionOrNull())
                }
            }
        }
    }

    launch {
        audioEngine.listenedTrackEvents.collect { event ->
            val track = audioEngine.playbackState.value.queue
                .firstOrNull { it.id == event.trackId }
            if (track == null) {
                Log.w(logTag, "listened track ${event.trackId} is no longer in the queue")
                return@collect
            }
            if (!track.canScrobble) return@collect

            val now = System.currentTimeMillis()
            val timestampSeconds = ((now - event.playedMs) / 1000L)
                .coerceIn(0L, now / 1000L)

            val scrobble = Scrobble(
                track = track.toScrobbleTrack(scrobbleOnlyFirstArtist),
                timestampSeconds = timestampSeconds
            )
            val result = target.scrobble(listOf(scrobble))
            if (result.isSuccess) {
                Log.d(logTag, "scrobbled: ${track.artist} - ${track.title}")
            } else {
                val error = result.exceptionOrNull()
                if (error == null || !target.isAuthenticationError(error)) {
                    scrobbleQueue.enqueue(scrobble)
                }
                handleFailure(logTag, target, "scrobble", error)
            }
        }
    }

    launch {
        combine(scrobbleQueue.pending, connectivityObserver.isOnline) { pending, isOnline ->
            pending to isOnline
        }
            .collectLatest { (pending, isOnline) ->
                if (pending.isEmpty() || !isOnline) return@collectLatest
                var consecutiveFailures = 0
                while (true) {
                    val current = scrobbleQueue.pending.first()
                    if (current.isEmpty()) return@collectLatest

                    val batch = current.take(target.maxBatchSize)
                    val (valid, invalid) = batch.partition { it.track.isValid }
                    if (invalid.isNotEmpty()) {
                        Log.w(logTag, "dropping ${invalid.size} corrupt queued scrobbles")
                        scrobbleQueue.removeAll(invalid)
                    }
                    if (valid.isEmpty()) continue

                    val result = target.scrobble(valid)
                    if (result.isSuccess) {
                        consecutiveFailures = 0
                        scrobbleQueue.removeAll(batch)
                    } else {
                        consecutiveFailures++
                        handleFailure(logTag, target, "flush", result.exceptionOrNull())
                        if (consecutiveFailures >= MAX_FLUSH_ATTEMPTS) {
                            Log.w(
                                logTag,
                                "flush paused after $consecutiveFailures failed attempts"
                            )
                            return@collectLatest
                        }
                        delay(FLUSH_RETRY_MS.milliseconds)
                    }
                }
            }
    }
}

private suspend fun handleFailure(
    logTag: String,
    target: ScrobbleTarget,
    action: String,
    error: Throwable?
) {
    if (error == null) return
    if (error is CancellationException) throw error
    Log.w(logTag, "$action failed: ${error.message}")
    if (target.isAuthenticationError(error)) {
        Log.w(logTag, "account is no longer authorized; disconnecting")
        target.onAuthenticationError()
    }
}

/** First artist credited on the track (the app-wide "; " convention). */
private val TrackEntity.firstCreditedArtist: String?
    get() = artist.split("; ")
        .map(String::trim)
        .firstOrNull(String::isNotEmpty)

/** Services ignore tracks shorter than 30 seconds. */
internal val TrackEntity.canScrobble: Boolean
    get() = title.isNotBlank() && artist.isNotBlank() &&
            duration >= MIN_SCROBBLE_DURATION_MS

/**
 * Maps the track to its scrobbling payload. With [firstArtistOnly] only the
 * first credited artist (the app-wide "; " convention) is submitted, since
 * these services treat the whole string as a single artist name.
 */
internal fun TrackEntity.toScrobbleTrack(firstArtistOnly: Boolean): ScrobbleTrack =
    ScrobbleTrack(
        artist = if (firstArtistOnly) {
            firstCreditedArtist ?: artist.trim()
        } else {
            artist.trim()
        },
        title = title.trim(),
        album = album.trim().takeIf { it.isNotEmpty() },
        albumArtist = albumArtist?.trim()?.takeIf { it.isNotEmpty() },
        durationSeconds = (duration / 1000L).toInt().takeIf { it > 0 },
        trackNumber = trackNumber?.takeIf { it > 0 }
    )

private const val NOW_PLAYING_DEBOUNCE_MS = 500L
private const val MIN_SCROBBLE_DURATION_MS = 30_000L

/** Delay between flush attempts while a batch keeps failing. */
private const val FLUSH_RETRY_MS = 5_000L

/** Consecutive failed flush attempts before waiting for the next change. */
private const val MAX_FLUSH_ATTEMPTS = 3
