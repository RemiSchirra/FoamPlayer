package com.foamplayer.app.data.mix

import com.foamplayer.app.data.db.entities.TrackEntity
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests the built-in sources and modifiers individually. */
class MixSourceModifierTest {

    private val now = 1_000_000_000_000L
    private val day = 86_400_000L

    private fun track(
        id: Long,
        artist: String = "Artist $id",
        album: String = "Album $id",
        genre: String? = "Rock",
        playCount: Int = 0,
        lastPlayedAt: Long? = null,
        score: Int = 0,
        dateAdded: Long = 0
    ) = TrackEntity(
        id = id,
        title = "Track $id",
        artist = artist,
        album = album,
        albumArtist = artist,
        genre = genre,
        composer = null,
        year = null,
        trackNumber = null,
        discNumber = null,
        duration = 180_000,
        bitrate = 320,
        sampleRate = 44_100,
        bitDepth = 16,
        channels = 2,
        format = "mp3",
        path = "/music/$id.mp3",
        size = 1_000,
        albumArtPath = null,
        playCount = playCount,
        lastPlayedAt = lastPlayedAt,
        score = score,
        instrumental = false,
        dateAdded = dateAdded
    )

    private fun source(type: String): MixSource = MixRegistry.source(type)!!

    private fun pick(
        type: String,
        tracks: List<TrackEntity>,
        current: TrackEntity? = null,
        params: Map<String, String> = emptyMap(),
        allowed: (TrackEntity) -> Boolean = { true }
    ): TrackEntity? = source(type).pick(
        context = MixPickContext(tracks = tracks, currentTrack = current, now = now),
        params = params,
        isAllowed = allowed,
        multiplier = { 1.0 },
        random = Random(1)
    )

    @Test
    fun `most played has nothing to offer until a track is played`() {
        val tracks = listOf(track(1), track(2))
        assertNull(pick(MixSourceType.MOST_PLAYED, tracks))
        assertNotNull(pick(MixSourceType.MOST_PLAYED, listOf(track(1, playCount = 3))))
    }

    @Test
    fun `least played includes never played tracks`() {
        val tracks = listOf(track(1), track(2), track(3, playCount = 10))
        assertNotNull(pick(MixSourceType.LEAST_PLAYED, tracks))
    }

    @Test
    fun `favorites only considers super likes`() {
        val tracks = listOf(track(1, score = 2), track(2, score = 1), track(3, score = 0))
        assertEquals(1L, pick(MixSourceType.FAVORITES, tracks)?.id)
        assertNull(pick(MixSourceType.FAVORITES, listOf(track(1, score = 1))))
    }

    @Test
    fun `liked ignores neutral and disliked tracks`() {
        val tracks = listOf(track(1, score = 0), track(2, score = -1), track(3, score = 1))
        assertEquals(3L, pick(MixSourceType.LIKED, tracks)?.id)
    }

    @Test
    fun `forgotten favorites only considers old listens`() {
        val tracks = listOf(
            track(1, score = 2, lastPlayedAt = now - day),
            track(2, score = 2, lastPlayedAt = now - 200 * day)
        )
        assertEquals(2L, pick(MixSourceType.FORGOTTEN_FAVORITES, tracks)?.id)
    }

    @Test
    fun `recently added only considers tracks inside the window`() {
        val tracks = listOf(
            track(1, dateAdded = now - day),
            track(2, dateAdded = now - 200 * day)
        )
        assertEquals(1L, pick(MixSourceType.RECENTLY_ADDED, tracks)?.id)
    }

    @Test
    fun `same artist excludes the current track`() {
        val current = track(100, artist = "A")
        val tracks = listOf(track(1, artist = "A"), track(2, artist = "B"))
        assertEquals(1L, pick(MixSourceType.SAME_ARTIST, tracks, current)?.id)
    }

    @Test
    fun `same artist matches any credited artist`() {
        val current = track(100, artist = "A; B")
        val tracks = listOf(track(1, artist = "B"), track(2, artist = "C"))
        assertEquals(1L, pick(MixSourceType.SAME_ARTIST, tracks, current)?.id)
    }

    @Test
    fun `multi artist tracks are eligible in every artist group`() {
        val tracks = listOf(track(1, artist = "A; B", playCount = 5))
        assertNotNull(pick(MixSourceType.TOP_ARTISTS, tracks))
    }

    @Test
    fun `same genre matches any of the current track's genres`() {
        val current = track(100, genre = "Rock; Pop")
        val tracks = listOf(track(1, genre = "Pop"), track(2, genre = "Jazz"))
        assertEquals(1L, pick(MixSourceType.SAME_GENRE, tracks, current)?.id)
    }

    @Test
    fun `top groups have nothing to offer until a track is played`() {
        val tracks = listOf(track(1, artist = "A", album = "X", genre = "Rock"))
        assertNull(pick(MixSourceType.TOP_ARTISTS, tracks))
        assertNull(pick(MixSourceType.TOP_ALBUMS, tracks))
        assertNull(pick(MixSourceType.TOP_GENRES, tracks))
    }

    @Test
    fun `least groups include never played groups`() {
        val tracks = listOf(track(1, artist = "A", album = "X", genre = "Rock"))
        assertNotNull(pick(MixSourceType.LEAST_ARTISTS, tracks))
        assertNotNull(pick(MixSourceType.LEAST_ALBUMS, tracks))
        assertNotNull(pick(MixSourceType.LEAST_GENRES, tracks))
    }

    @Test
    fun `unknown genre bucket can be excluded`() {
        val tracks = listOf(track(1, genre = null, playCount = 5))
        assertNull(
            pick(MixSourceType.TOP_GENRES, tracks, params = mapOf("include_unknown" to "false"))
        )
        assertNotNull(
            pick(MixSourceType.TOP_GENRES, tracks, params = mapOf("include_unknown" to "true"))
        )
    }

    @Test
    fun `multi genre tracks are eligible in every genre group`() {
        val tracks = listOf(track(1, genre = "Rock; Pop", playCount = 5))
        assertNotNull(pick(MixSourceType.TOP_GENRES, tracks))
    }

    @Test
    fun `weighted pick follows the weight ratio`() {
        val low = track(1)
        val high = track(2)
        val picks = (1..2_000).map { seed ->
            listOf(low, high).pickWeighted(Random(seed)) { track ->
                if (track.id == high.id) 9.0 else 1.0
            }
        }

        val highCount = picks.count { it?.id == high.id }
        assertTrue("high=$highCount", highCount > 1_600)
    }

    @Test
    fun `most played strongly favors the highest count`() {
        val tracks = listOf(track(1, playCount = 1), track(2, playCount = 9))
        val picks = (1..500).map { seed ->
            source(MixSourceType.MOST_PLAYED).pick(
                context = MixPickContext(tracks, null, now),
                params = emptyMap(),
                isAllowed = { true },
                multiplier = { 1.0 },
                random = Random(seed)
            )
        }

        val highCount = picks.count { it?.id == 2L }
        assertTrue("high=$highCount", highCount > 400)
    }

    @Test
    fun `most played is dominated by the top play-count tier`() {
        val tracks = listOf(
            track(1, playCount = 50),
            track(2, playCount = 50),
            track(3, playCount = 10),
            track(4, playCount = 1)
        )
        val picks = (1..200).map { seed ->
            source(MixSourceType.MOST_PLAYED).pick(
                context = MixPickContext(tracks, null, now),
                params = emptyMap(),
                isAllowed = { true },
                multiplier = { 1.0 },
                random = Random(seed)
            )
        }

        // A linear count weighting would let the 1-listen tail surface; the
        // top of the ranking owns the draws while lower counts stay rare.
        val topCount = picks.count { it?.id == 1L || it?.id == 2L }
        assertTrue("top=$topCount", topCount > 180)
    }

    @Test
    fun `most played rotates equal-count tracks across draws`() {
        val tracks = (1L..5L).map { track(it, playCount = 50) }
        val picks = (1..100).map { seed ->
            source(MixSourceType.MOST_PLAYED).pick(
                context = MixPickContext(tracks, null, now),
                params = emptyMap(),
                isAllowed = { true },
                multiplier = { 1.0 },
                random = Random(seed)
            )
        }

        // Equal-count tracks shuffle their ranks every draw, so refreshing
        // does not keep returning the same batch.
        assertEquals(5, picks.map { it?.id }.toSet().size)
    }

    @Test
    fun `least played strongly favors unplayed tracks`() {
        val tracks = listOf(track(1, playCount = 0), track(2, playCount = 9))
        val picks = (1..500).map { seed ->
            source(MixSourceType.LEAST_PLAYED).pick(
                context = MixPickContext(tracks, null, now),
                params = emptyMap(),
                isAllowed = { true },
                multiplier = { 1.0 },
                random = Random(seed)
            )
        }

        val unplayedCount = picks.count { it?.id == 1L }
        assertTrue("unplayed=$unplayedCount", unplayedCount > 400)
    }

    @Test
    fun `top artists never picks a group with no plays when another was played`() {
        val tracks = listOf(
            track(1, artist = "Played", playCount = 5),
            track(2, artist = "Unplayed", playCount = 0)
        )
        val picks = (1..200).map { seed ->
            source(MixSourceType.TOP_ARTISTS).pick(
                context = MixPickContext(tracks, null, now),
                params = emptyMap(),
                isAllowed = { true },
                multiplier = { 1.0 },
                random = Random(seed)
            )
        }

        assertTrue(picks.all { it?.artist == "Played" })
    }

    // ---------------------------------------------------------------- modifiers

    private fun modifier(type: String): MixModifier = MixRegistry.modifier(type)!!

    private fun context(
        candidate: TrackEntity,
        history: List<TrackEntity> = emptyList()
    ) = MixModifierContext(track = candidate, history = history, now = now)

    @Test
    fun `exclude disliked rejects only score -1`() {
        val exclude = modifier(MixModifierType.EXCLUDE_DISLIKED)
        assertFalse(exclude.isAllowed(context(track(1, score = -1)), emptyMap()))
        assertTrue(exclude.isAllowed(context(track(2, score = 0)), emptyMap()))
        assertTrue(exclude.isAllowed(context(track(3, score = 1)), emptyMap()))
        assertTrue(exclude.isAllowed(context(track(4, score = 2)), emptyMap()))
    }

    @Test
    fun `score multiplier maps each rating`() {
        val multiplier = modifier(MixModifierType.SCORE_MULTIPLIER)
        val params = mapOf("like" to "2", "favorite" to "4", "dislike" to "0.5")

        assertEquals(4.0, multiplier.multiplier(context(track(1, score = 2)), params), 1e-9)
        assertEquals(2.0, multiplier.multiplier(context(track(2, score = 1)), params), 1e-9)
        assertEquals(0.5, multiplier.multiplier(context(track(3, score = -1)), params), 1e-9)
        assertEquals(1.0, multiplier.multiplier(context(track(4, score = 0)), params), 1e-9)
    }

    @Test
    fun `no repeat rejects the last N tracks`() {
        val noRepeat = modifier(MixModifierType.NO_REPEAT)
        val history = listOf(track(1), track(2), track(3))
        val params = mapOf("count" to "3")

        assertFalse(noRepeat.isAllowed(context(track(2), history), params))
        assertTrue(noRepeat.isAllowed(context(track(4), history), params))
    }

    @Test
    fun `max consecutive artist counts the current run`() {
        val maxArtist = modifier(MixModifierType.MAX_CONSECUTIVE_ARTIST)
        val history = listOf(track(1, artist = "A"), track(2, artist = "A"))
        val params = mapOf("max" to "2")

        assertFalse(maxArtist.isAllowed(context(track(3, artist = "A"), history), params))
        assertTrue(maxArtist.isAllowed(context(track(4, artist = "B"), history), params))
    }

    @Test
    fun `max consecutive artist matches any shared credit`() {
        val maxArtist = modifier(MixModifierType.MAX_CONSECUTIVE_ARTIST)
        val history = listOf(track(2, artist = "A; B"), track(1, artist = "B"))
        val params = mapOf("max" to "2")

        assertFalse(maxArtist.isAllowed(context(track(3, artist = "B"), history), params))
        assertTrue(maxArtist.isAllowed(context(track(4, artist = "C"), history), params))
    }

    @Test
    fun `max consecutive genre matches any shared genre`() {
        val maxGenre = modifier(MixModifierType.MAX_CONSECUTIVE_GENRE)
        val history = listOf(track(2, genre = "Pop"), track(3, genre = "Rock; Pop"))
        val params = mapOf("max" to "2")

        assertFalse(maxGenre.isAllowed(context(track(1, genre = "Pop"), history), params))
        assertTrue(maxGenre.isAllowed(context(track(4, genre = "Jazz"), history), params))
    }

    @Test
    fun `freshness penalty only damps recent plays`() {
        val freshness = modifier(MixModifierType.FRESHNESS_PENALTY)
        val params = mapOf("days" to "30", "strength" to "1")

        val recent = freshness.multiplier(
            context(track(1, lastPlayedAt = now - day)),
            params
        )
        val old = freshness.multiplier(
            context(track(2, lastPlayedAt = now - 100 * day)),
            params
        )

        assertTrue(recent < 1.0)
        assertEquals(1.0, old, 1e-9)
    }
}
