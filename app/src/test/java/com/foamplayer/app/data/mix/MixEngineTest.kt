package com.foamplayer.app.data.mix

import com.foamplayer.app.data.db.entities.TrackEntity
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests the weighted engine: batch size, uniqueness, fallbacks and modifier handling. */
class MixEngineTest {

    private val engine = MixEngine()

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

    private fun mix(
        sources: List<MixSourceConfig>,
        modifiers: List<MixModifierConfig> = emptyList()
    ) = Mix(id = "test", name = "Test", sources = sources, modifiers = modifiers)

    @Test
    fun `generates the requested number of unique tracks`() {
        val tracks = (1L..30L).map { track(it) }
        val picks = engine.generate(
            mix = mix(listOf(MixSourceConfig(MixSourceType.PURE_RANDOM, 100f))),
            tracks = tracks,
            count = 10,
            random = Random(1)
        )

        assertEquals(10, picks.size)
        assertEquals(10, picks.map { it.id }.toSet().size)
    }

    @Test
    fun `an empty library returns an empty batch`() {
        val picks = engine.generate(
            mix = mix(listOf(MixSourceConfig(MixSourceType.PURE_RANDOM, 100f))),
            tracks = emptyList(),
            count = 10
        )

        assertTrue(picks.isEmpty())
    }

    @Test
    fun `a library smaller than the batch repeats only after every track`() {
        val tracks = (1L..3L).map { track(it) }
        val picks = engine.generate(
            mix = mix(listOf(MixSourceConfig(MixSourceType.PURE_RANDOM, 100f))),
            tracks = tracks,
            count = 5,
            random = Random(2)
        )

        assertEquals(5, picks.size)
        assertTrue(picks.all { it.id in 1L..3L })
        // Repeats only start once every track has been used.
        assertEquals(setOf(1L, 2L, 3L), picks.take(3).map { it.id }.toSet())
    }

    @Test
    fun `a source with nothing to offer is skipped and its weight redistributed`() {
        val tracks = (1L..20L).map { track(it, playCount = 0) }
        val picks = engine.generate(
            mix = mix(
                listOf(
                    // Most played has nothing to offer while every count is zero.
                    MixSourceConfig(MixSourceType.MOST_PLAYED, 50f),
                    MixSourceConfig(MixSourceType.PURE_RANDOM, 50f)
                )
            ),
            tracks = tracks,
            count = 10,
            random = Random(3)
        )

        assertEquals(10, picks.size)
        assertEquals(10, picks.map { it.id }.toSet().size)
    }

    @Test
    fun `exclude disliked keeps disliked tracks out while enough alternatives exist`() {
        val liked = (1L..5L).map { track(it, score = 0) }
        val disliked = (6L..10L).map { track(it, score = -1) }
        val picks = engine.generate(
            mix = mix(
                sources = listOf(MixSourceConfig(MixSourceType.PURE_RANDOM, 100f)),
                modifiers = listOf(MixModifierConfig(MixModifierType.EXCLUDE_DISLIKED))
            ),
            tracks = liked + disliked,
            count = 5,
            random = Random(4)
        )

        assertEquals(5, picks.size)
        assertTrue(picks.all { it.score >= 0 })
    }

    @Test
    fun `no repeat avoids the last N history tracks`() {
        val tracks = (1L..10L).map { track(it) }
        val history = listOf(track(1), track(2), track(3))
        val picks = engine.generate(
            mix = mix(
                sources = listOf(MixSourceConfig(MixSourceType.PURE_RANDOM, 100f)),
                modifiers = listOf(
                    MixModifierConfig(MixModifierType.NO_REPEAT, params = mapOf("count" to "3"))
                )
            ),
            tracks = tracks,
            count = 5,
            history = history,
            random = Random(5)
        )

        assertEquals(5, picks.size)
        // The window slides: only the very first pick must avoid the whole history.
        assertTrue(picks.first().id !in setOf(1L, 2L, 3L))
    }

    @Test
    fun `max consecutive artist accounts for the current track`() {
        val a = (1L..5L).map { track(it, artist = "A") }
        val b = (6L..10L).map { track(it, artist = "B") }
        val picks = engine.generate(
            mix = mix(
                sources = listOf(MixSourceConfig(MixSourceType.PURE_RANDOM, 100f)),
                modifiers = listOf(
                    MixModifierConfig(
                        MixModifierType.MAX_CONSECUTIVE_ARTIST,
                        params = mapOf("max" to "1")
                    )
                )
            ),
            tracks = a + b,
            count = 2,
            history = listOf(track(100, artist = "A")),
            random = Random(6)
        )

        assertEquals(2, picks.size)
        assertNotEquals("A", picks.first().artist)
    }

    @Test
    fun `max consecutive artist applies to picks inside the same batch`() {
        val tracks = listOf(
            track(1, artist = "A"),
            track(2, artist = "A"),
            track(3, artist = "B")
        )
        val picks = engine.generate(
            mix = mix(
                sources = listOf(MixSourceConfig(MixSourceType.PURE_RANDOM, 100f)),
                modifiers = listOf(
                    MixModifierConfig(
                        MixModifierType.MAX_CONSECUTIVE_ARTIST,
                        params = mapOf("max" to "1")
                    )
                )
            ),
            tracks = tracks,
            count = 2,
            random = Random(7)
        )

        assertEquals(2, picks.size)
        assertNotEquals(picks[0].artist, picks[1].artist)
    }

    @Test
    fun `an exhausted source repeats its own pool instead of random tracks`() {
        val played = (1L..5L).map { track(it, playCount = 10) }
        val unplayed = (6L..25L).map { track(it, playCount = 0) }
        val picks = engine.generate(
            mix = mix(listOf(MixSourceConfig(MixSourceType.MOST_PLAYED, 100f))),
            tracks = played + unplayed,
            count = 8,
            random = Random(9)
        )

        assertEquals(8, picks.size)
        // Every pick stays inside the mix's own played pool; the fallback never
        // degrades into random unplayed tracks.
        assertTrue(picks.all { it.id in 1L..5L })
        // Fresh picks first: the played pool is drawn once before repeats start.
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), picks.take(5).map { it.id }.toSet())
    }

    @Test
    fun `most played fills the queue from the top of the ranking`() {
        val top = (1L..3L).map { track(it, playCount = 40) }
        val low = (4L..15L).map { track(it, playCount = 1) }
        val topBatches = (1..200).count { seed ->
            val picks = engine.generate(
                mix = mix(listOf(MixSourceConfig(MixSourceType.MOST_PLAYED, 100f))),
                tracks = top + low,
                count = 3,
                random = Random(seed)
            )
            picks.all { it.id in 1L..3L }
        }

        // The top of the play-count ranking fills the queue before the
        // 1-listen tail; a linear count weighting would surface the tail often.
        assertTrue("topBatches=$topBatches", topBatches > 180)
    }

    @Test
    fun `excluded ids are never picked`() {
        val tracks = (1L..10L).map { track(it) }
        val picks = engine.generate(
            mix = mix(listOf(MixSourceConfig(MixSourceType.PURE_RANDOM, 100f))),
            tracks = tracks,
            count = 5,
            excludedIds = setOf(1L, 2L, 3L, 4L, 5L),
            random = Random(8)
        )

        assertEquals(5, picks.size)
        assertTrue(picks.none { it.id in setOf(1L, 2L, 3L, 4L, 5L) })
    }
}
