package com.foamplayer.app.data.repository

import com.foamplayer.app.data.db.dao.TrackSignatureRow
import com.foamplayer.app.data.db.entities.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests the scan-diff fingerprint: only rows whose stored (path, size, dateAdded)
 * signature differs from the scan result are upserted, and only stored paths the scan no
 * longer contains are deleted. This is what keeps an unchanged library from paying a
 * full-table rewrite (and a re-emission of every tracks observer) on every app open.
 */
class TrackRepositoryScanDeltaTest {

    private fun track(path: String, size: Long, dateAdded: Long = 0L) = TrackEntity(
        title = "T", artist = "A", album = "Al", albumArtist = null,
        genre = null, year = null, trackNumber = null, discNumber = null,
        duration = 1_000L, bitrate = 1_000, sampleRate = 44_100, bitDepth = 16,
        channels = 2, format = "mp3", path = path, size = size, albumArtPath = null,
        dateAdded = dateAdded
    )

    @Test
    fun `an unchanged library produces an empty delta`() {
        val scanned = listOf(track("/a", 100L, 1L), track("/b", 200L, 2L))
        val stored = listOf(
            TrackSignatureRow("/a", 100L, 1L),
            TrackSignatureRow("/b", 200L, 2L)
        ).associateBy { it.path }

        val delta = scanDelta(scanned, stored)

        assertTrue(delta.changedTracks.isEmpty())
        assertTrue(delta.stalePaths.isEmpty())
    }

    @Test
    fun `a new file is upserted`() {
        val scanned = listOf(track("/a", 100L, 1L), track("/new", 300L, 3L))
        val stored = listOf(TrackSignatureRow("/a", 100L, 1L)).associateBy { it.path }

        val delta = scanDelta(scanned, stored)

        assertEquals(listOf("/new"), delta.changedTracks.map { it.path })
        assertTrue(delta.stalePaths.isEmpty())
    }

    @Test
    fun `a changed file size is upserted`() {
        val scanned = listOf(track("/a", 150L, 1L))
        val stored = listOf(TrackSignatureRow("/a", 100L, 1L)).associateBy { it.path }

        val delta = scanDelta(scanned, stored)

        assertEquals(listOf("/a"), delta.changedTracks.map { it.path })
        assertTrue(delta.stalePaths.isEmpty())
    }

    @Test
    fun `a changed dateAdded is upserted`() {
        val scanned = listOf(track("/a", 100L, 9L))
        val stored = listOf(TrackSignatureRow("/a", 100L, 1L)).associateBy { it.path }

        val delta = scanDelta(scanned, stored)

        assertEquals(listOf("/a"), delta.changedTracks.map { it.path })
        assertTrue(delta.stalePaths.isEmpty())
    }

    @Test
    fun `a removed file is deleted`() {
        val scanned = listOf(track("/a", 100L, 1L))
        val stored = listOf(
            TrackSignatureRow("/a", 100L, 1L),
            TrackSignatureRow("/gone", 400L, 4L)
        ).associateBy { it.path }

        val delta = scanDelta(scanned, stored)

        assertTrue(delta.changedTracks.isEmpty())
        assertEquals(listOf("/gone"), delta.stalePaths)
    }

    @Test
    fun `an empty stored table upserts every scanned row`() {
        val scanned = listOf(track("/a", 100L, 1L), track("/b", 200L, 2L))

        val delta = scanDelta(scanned, emptyMap())

        assertEquals(setOf("/a", "/b"), delta.changedTracks.mapTo(HashSet()) { it.path })
        assertTrue(delta.stalePaths.isEmpty())
    }

    @Test
    fun `a mixed scan produces only the differing rows and the removed paths`() {
        val scanned = listOf(
            track("/same", 100L, 1L),
            track("/resized", 500L, 2L),
            track("/fresh", 300L, 3L)
        )
        val stored = listOf(
            TrackSignatureRow("/same", 100L, 1L),
            TrackSignatureRow("/resized", 200L, 2L),
            TrackSignatureRow("/deleted", 400L, 4L)
        ).associateBy { it.path }

        val delta = scanDelta(scanned, stored)

        assertEquals(setOf("/resized", "/fresh"), delta.changedTracks.mapTo(HashSet()) { it.path })
        assertEquals(listOf("/deleted"), delta.stalePaths)
    }
}
