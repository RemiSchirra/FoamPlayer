package com.foamplayer.app.audio.engine

/**
 * Listen accounting for the playing occurrence.
 *
 * A track counts as listened once the forward playback accumulated by [accumulate] reaches the
 * occurrence's listen threshold. The threshold is resolved once per occurrence — at [begin] /
 * [resume], and re-resolved on settings changes via [updateThreshold] — so the per-frame tick
 * path reads a cached value instead of re-scanning the queue every playing frame. Accounting is
 * position-driven rather than timer-driven (timers stall in Doze) and the pending occurrence is
 * cleared as soon as it is counted, so pauses and seeks can never count the same play twice.
 *
 * The occurrence is stashed around a crossfade so an aborted fade can restore the outgoing
 * progress (and its threshold) instead of losing it.
 */
internal class ListenAccounting(
    /** Larger forward jumps are seeks, not played audio, and don't count as listened. */
    private val maxTickGapMs: Long = MAX_TICK_GAP_MS
) {
    /** Track whose occurrence is being counted, or null once counted/cleared. */
    var pendingTrackId: Long? = null
        private set

    /** Resolved listen threshold (played ms) for the pending occurrence. */
    var thresholdMs: Long = 0L
        private set

    /** Forward playback accumulated for the pending occurrence. */
    var elapsedMs: Long = 0L
        private set

    /** (trackId, elapsed, threshold) of an outgoing occurrence, kept while a crossfade is in flight. */
    var stashedOccurrence: Triple<Long, Long, Long>? = null
        private set

    /** Position at the previous accumulation tick, -1 until the first tick of an occurrence. */
    private var lastPositionMs: Long = -1L

    /** Begins an occurrence for [trackId] with [resolvedThresholdMs] resolved up front. */
    fun begin(trackId: Long, resolvedThresholdMs: Long) {
        pendingTrackId = trackId
        thresholdMs = resolvedThresholdMs
        elapsedMs = 0L
        lastPositionMs = -1L
    }

    fun clear() {
        pendingTrackId = null
        thresholdMs = 0L
        elapsedMs = 0L
        lastPositionMs = -1L
        stashedOccurrence = null
    }

    /** Keeps the outgoing occurrence for a possible fade abort, unless the fade targets the same track. */
    fun stashOutgoing(targetTrackId: Long) {
        val outgoing = pendingTrackId ?: return
        if (outgoing == targetTrackId) return
        stashedOccurrence = Triple(outgoing, elapsedMs, thresholdMs)
    }

    fun discardStash() {
        stashedOccurrence = null
    }

    /**
     * Restores the stashed occurrence (with its original threshold) when it belongs to [trackId],
     * otherwise starts a fresh one with [fallbackThresholdMs].
     */
    fun resume(trackId: Long, fallbackThresholdMs: Long) {
        val stash = stashedOccurrence
        stashedOccurrence = null
        if (stash != null && stash.first == trackId) {
            pendingTrackId = trackId
            elapsedMs = stash.second
            thresholdMs = stash.third
            lastPositionMs = -1L
        } else {
            begin(trackId, fallbackThresholdMs)
        }
    }

    /** Re-resolves the threshold for the pending occurrence (a settings change landed mid-track). */
    fun updateThreshold(resolvedThresholdMs: Long) {
        if (pendingTrackId != null) thresholdMs = resolvedThresholdMs
    }

    /**
     * Adds the forward delta since the previous tick to [elapsedMs].
     *
     * Pauses add nothing (the caller skips them), a backward seek replays, and a forward jump or a
     * gap over [maxTickGapMs] adds nothing.
     *
     * @return the total played time when the occurrence reached its threshold (the occurrence is
     *   cleared first), or null while it is still below the threshold.
     */
    fun accumulate(positionMs: Long): Long? {
        if (pendingTrackId == null) return null
        val last = lastPositionMs
        val delta = if (last >= 0L) {
            (positionMs - last).takeIf { it in 1..maxTickGapMs } ?: 0L
        } else {
            0L
        }
        lastPositionMs = positionMs
        if (delta <= 0L) return null

        elapsedMs += delta
        if (elapsedMs < thresholdMs) return null

        val playedMs = elapsedMs
        pendingTrackId = null
        return playedMs
    }

    companion object {
        const val MAX_TICK_GAP_MS = 2_000L
    }
}
