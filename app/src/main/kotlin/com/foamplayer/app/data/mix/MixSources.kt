package com.foamplayer.app.data.mix

import com.foamplayer.app.data.db.entities.TrackEntity
import kotlin.math.exp
import kotlin.random.Random

/** Stable type names of the built-in sources. */
object MixSourceType {
    const val MOST_PLAYED = "most_played"
    const val LEAST_PLAYED = "least_played"
    const val RECENTLY_PLAYED = "recently_played"
    const val NOT_RECENTLY_PLAYED = "not_recently_played"
    const val FAVORITES = "favorites"
    const val LIKED = "liked"
    const val FORGOTTEN_FAVORITES = "forgotten_favorites"
    const val RECENTLY_ADDED = "recently_added"
    const val PURE_RANDOM = "pure_random"
    const val TOP_ARTISTS = "top_artists"
    const val LEAST_ARTISTS = "least_artists"
    const val TOP_ALBUMS = "top_albums"
    const val LEAST_ALBUMS = "least_albums"
    const val TOP_GENRES = "top_genres"
    const val LEAST_GENRES = "least_genres"
    const val SAME_ARTIST = "same_artist"
    const val SAME_ALBUM = "same_album"
    const val SAME_GENRE = "same_genre"
}

/** Stable type names of the built-in modifiers. */
object MixModifierType {
    const val EXCLUDE_DISLIKED = "exclude_disliked"
    const val SCORE_MULTIPLIER = "score_multiplier"
    const val NO_REPEAT = "no_repeat"
    const val MAX_CONSECUTIVE_ARTIST = "max_consecutive_artist"
    const val MAX_CONSECUTIVE_GENRE = "max_consecutive_genre"
    const val FRESHNESS_PENALTY = "freshness_penalty"
}

/** Registry of every known source and modifier, keyed by their stable [MixSource.type]. */
object MixRegistry {

    private val sourcesByType = LinkedHashMap<String, MixSource>()
    private val modifiersByType = LinkedHashMap<String, MixModifier>()

    init {
        BuiltInMixSources.all.forEach(::registerSource)
        BuiltInMixModifiers.all.forEach(::registerModifier)
    }

    /** Adds or replaces a source. Returns the registered instance. */
    fun registerSource(source: MixSource): MixSource {
        sourcesByType[source.type] = source
        return source
    }

    /** Adds or replaces a modifier. Returns the registered instance. */
    fun registerModifier(modifier: MixModifier): MixModifier {
        modifiersByType[modifier.type] = modifier
        return modifier
    }

    fun source(type: String): MixSource? = sourcesByType[type]

    fun modifier(type: String): MixModifier? = modifiersByType[type]

    /** Every registered source, in registration order (the settings picker's order). */
    val sources: List<MixSource> get() = sourcesByType.values.toList()

    /** Every registered modifier, in registration order (the settings picker's order). */
    val modifiers: List<MixModifier> get() = modifiersByType.values.toList()
}

// ---------------------------------------------------------------- shared math

private const val DAY_MS = 86_400_000L

// Fixed look-back windows of the time-based sources. They used to be
// user-tunable, but the window rarely changed the outcome: the recency
// weighting already ranks the candidates.
private const val RECENTLY_PLAYED_DAYS = 30
private const val NOT_RECENTLY_PLAYED_DAYS = 90
private const val FORGOTTEN_FAVORITES_DAYS = 180
private const val RECENTLY_ADDED_DAYS = 30

// How fast the most-played draw's interest fades down the play-count ranking:
// the weight halves roughly every 5-6 ranks, so the top of the ranking shares
// the draws (refreshes differ) while the long 1-listen tail stays out.
private const val MOST_PLAYED_RANK_DECAY = 8.0

/** Returns a weighted random element; null for an empty list, uniform when every weight is zero. */
internal fun List<TrackEntity>.pickWeighted(
    random: Random,
    weight: (TrackEntity) -> Double
): TrackEntity? {
    if (isEmpty()) return null
    val weights = DoubleArray(size)
    var total = 0.0
    forEachIndexed { index, track ->
        val value = weight(track)
        val safe = if (value.isFinite() && value > 0.0) value else 0.0
        weights[index] = safe
        total += safe
    }
    if (total <= 0.0) return randomOrNull(random)
    var roll = random.nextDouble(total)
    for (index in indices) {
        roll -= weights[index]
        if (roll < 0.0) return this[index]
    }
    return last()
}

/**
 * Picks a group with probability proportional to [groupWeight], then a uniformly
 * random track inside it. Groups without tracks are ignored, as are zero-weight
 * groups when at least one group has weight.
 */
internal fun <K> Map<K, List<TrackEntity>>.pickGroup(
    random: Random,
    groupWeight: (K, List<TrackEntity>) -> Double
): TrackEntity? {
    val entries = entries.filter { it.value.isNotEmpty() }
    if (entries.isEmpty()) return null
    val weights = entries.map { (key, tracks) ->
        groupWeight(key, tracks).let { if (it.isFinite() && it > 0.0) it else 0.0 }
    }
    val total = weights.sum()
    if (total <= 0.0) return entries.random(random).value.random(random)
    var roll = random.nextDouble(total)
    for (index in entries.indices) {
        roll -= weights[index]
        if (roll < 0.0) return entries[index].value.random(random)
    }
    return entries.last().value.random(random)
}

private fun String.normalizedGroupKey(): String = trim().lowercase()

private const val UNKNOWN_GROUP = "\u0000unknown"

/** Splits a stored multi-value field (genres, credited artists) into its trimmed, non-blank values. */
internal fun String?.multiValues(): List<String> =
    this?.split(com.foamplayer.app.data.repository.MULTI_VALUE_SEPARATOR)
        ?.map(String::trim)
        ?.filter(String::isNotEmpty)
        ?.distinct()
        .orEmpty()

/** A track belongs to every credited artist's group ("; "-separated). */
private fun TrackEntity.artistGroupKeys(): List<String> {
    val artists = artist.multiValues()
    return if (artists.isEmpty()) listOf(UNKNOWN_GROUP) else artists.map { it.normalizedGroupKey() }.distinct()
}

private fun TrackEntity.albumGroupKey(): String =
    album.trim().ifEmpty { UNKNOWN_GROUP }.lowercase()

private fun TrackEntity.genreGroupKeys(includeUnknown: Boolean): List<String> {
    val genres = genre.multiValues()
    if (genres.isEmpty()) return if (includeUnknown) listOf(UNKNOWN_GROUP) else emptyList()
    return genres.map { it.normalizedGroupKey() }.distinct()
}

private fun sharesGenre(a: TrackEntity, b: TrackEntity): Boolean {
    val left = a.genre.multiValues().map { it.lowercase() }.toSet()
    if (left.isEmpty()) return false
    return b.genre.multiValues().any { it.lowercase() in left }
}

/** A recency weight in (0, 1]: 1 at [timestamp], 0 at the window's end. */
private fun recencyWeight(timestamp: Long?, now: Long, windowMs: Long): Double {
    if (timestamp == null) return 0.0
    val age = (now - timestamp).coerceAtLeast(0L)
    if (age >= windowMs) return 0.0
    return 1.0 - age.toDouble() / windowMs
}

private fun daysWindowMs(days: Int): Long = days * DAY_MS

// -------------------------------------------------------------------- sources

private abstract class TrackSource(
    override val type: String,
    override val labelRes: Int,
    override val descriptionRes: Int
) : MixSource

private abstract class GroupSource(
    override val type: String,
    override val labelRes: Int,
    override val descriptionRes: Int
) : MixSource

/**
 * Most / least played tracks. "Most" ranks candidates by play count and
 * weights the draw by rank and by the square of the count: the top of the
 * ranking shares most of the draws, the long 1-listen tail stays out, and
 * ties are broken randomly so equal-count tracks rotate between refreshes.
 * It has nothing to offer until at least one track has been played. "Least"
 * always does (unplayed tracks are all tied) and keeps a weighted draw
 * favoring unplayed tracks.
 */
private class PlayCountSource(
    type: String,
    labelRes: Int,
    descriptionRes: Int,
    private val inverse: Boolean
) : TrackSource(type, labelRes, descriptionRes) {

    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        val candidates = context.tracks.filter(isAllowed)
        if (candidates.isEmpty()) return null
        val max = candidates.maxOfOrNull { it.playCount.coerceAtLeast(0) } ?: 0
        if (!inverse && max <= 0) return null
        if (inverse) {
            // Least played: a weighted draw that favors unplayed tracks.
            return candidates.pickWeighted(random) { track ->
                val count = track.playCount.coerceAtLeast(0)
                (max - count + 1).toDouble() * multiplier(track)
            }
        }
        // Most played: weight the draw by the square of the count and by the
        // track's rank in the play-count histogram. A linear count weighting
        // lets a large 1-listen tail outweigh the few top tracks, while a
        // strict top-tier draw repeats the same batch on every refresh: the
        // exponential rank decay keeps the draws inside the top of the ranking
        // with real variety, and the squared count keeps the 1-listen tail
        // out. Ties share one rank bucket and draw uniformly, so equal-count
        // tracks rotate between refreshes. The histogram replaces a full sort
        // of the pool per pick: O(n) instead of O(n log n) with two list
        // copies. Modifiers still shape the choice.
        val histogram = HashMap<Int, Int>()
        for (track in candidates) {
            histogram.merge(track.playCount.coerceAtLeast(0), 1, Int::plus)
        }
        val levelWeight = HashMap<Int, Double>(histogram.size)
        var higher = 0
        for (level in histogram.keys.sortedDescending()) {
            levelWeight[level] = exp(-higher / MOST_PLAYED_RANK_DECAY)
            higher += histogram.getValue(level)
        }
        val weights = DoubleArray(candidates.size)
        var total = 0.0
        for (index in candidates.indices) {
            val track = candidates[index]
            val count = track.playCount.coerceAtLeast(0)
            val value = count * count * (levelWeight[count] ?: 0.0) * multiplier(track)
            weights[index] = if (value.isFinite() && value > 0.0) value else 0.0
            total += weights[index]
        }
        if (total <= 0.0) return null
        var roll = random.nextDouble(total)
        for (index in candidates.indices) {
            roll -= weights[index]
            if (roll < 0.0) return candidates[index]
        }
        return candidates.last()
    }
}

/** Recently played tracks, weighted by how recent the last listen is. */
private object RecentlyPlayedSource : TrackSource(
    type = MixSourceType.RECENTLY_PLAYED,
    labelRes = com.foamplayer.app.R.string.mix_source_recently_played,
    descriptionRes = com.foamplayer.app.R.string.mix_source_recently_played_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        val windowMs = daysWindowMs(RECENTLY_PLAYED_DAYS)
        val cutoff = context.now - windowMs
        val candidates = context.tracks.filter {
            isAllowed(it) && (it.lastPlayedAt ?: Long.MIN_VALUE) >= cutoff
        }
        if (candidates.isEmpty()) return null
        return candidates.pickWeighted(random) { track ->
            (recencyWeight(track.lastPlayedAt, context.now, windowMs) + 0.02) * multiplier(track)
        }
    }
}

/** Tracks not played within the window (never played counts as not recent). */
private object NotRecentlyPlayedSource : TrackSource(
    type = MixSourceType.NOT_RECENTLY_PLAYED,
    labelRes = com.foamplayer.app.R.string.mix_source_not_recently_played,
    descriptionRes = com.foamplayer.app.R.string.mix_source_not_recently_played_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        val cutoff = context.now - daysWindowMs(NOT_RECENTLY_PLAYED_DAYS)
        val candidates = context.tracks.filter {
            isAllowed(it) && (it.lastPlayedAt == null || it.lastPlayedAt < cutoff)
        }
        if (candidates.isEmpty()) return null
        return candidates.pickWeighted(random) { multiplier(it) }
    }
}

/** Tracks rated 2 (super like). */
private object FavoritesSource : TrackSource(
    type = MixSourceType.FAVORITES,
    labelRes = com.foamplayer.app.R.string.mix_source_favorites,
    descriptionRes = com.foamplayer.app.R.string.mix_source_favorites_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? = context.tracks
        .filter { isAllowed(it) && it.score >= 2 }
        .pickWeighted(random) { multiplier(it) }
}

/** Tracks rated 1 or 2, with a super like twice as likely as a like. */
private object LikedSource : TrackSource(
    type = MixSourceType.LIKED,
    labelRes = com.foamplayer.app.R.string.mix_source_liked,
    descriptionRes = com.foamplayer.app.R.string.mix_source_liked_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? = context.tracks
        .filter { isAllowed(it) && it.score >= 1 }
        .pickWeighted(random) { it.score.toDouble() * multiplier(it) }
}

/** Liked / favorite tracks not played for more than the configured window. */
private object ForgottenFavoritesSource : TrackSource(
    type = MixSourceType.FORGOTTEN_FAVORITES,
    labelRes = com.foamplayer.app.R.string.mix_source_forgotten_favorites,
    descriptionRes = com.foamplayer.app.R.string.mix_source_forgotten_favorites_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        val cutoff = context.now - daysWindowMs(FORGOTTEN_FAVORITES_DAYS)
        return context.tracks
            .filter {
                isAllowed(it) && it.score >= 1 &&
                    (it.lastPlayedAt == null || it.lastPlayedAt < cutoff)
            }
            .pickWeighted(random) { it.score.toDouble() * multiplier(it) }
    }
}

/** Tracks added to the library recently, weighted by how fresh they are. */
private object RecentlyAddedSource : TrackSource(
    type = MixSourceType.RECENTLY_ADDED,
    labelRes = com.foamplayer.app.R.string.mix_source_recently_added,
    descriptionRes = com.foamplayer.app.R.string.mix_source_recently_added_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        val windowMs = daysWindowMs(RECENTLY_ADDED_DAYS)
        val cutoff = context.now - windowMs
        val candidates = context.tracks.filter {
            isAllowed(it) && it.dateAdded > 0 && it.dateAdded >= cutoff
        }
        if (candidates.isEmpty()) return null
        return candidates.pickWeighted(random) { track ->
            (recencyWeight(track.dateAdded, context.now, windowMs) + 0.02) * multiplier(track)
        }
    }
}

/** Uniform over every eligible track (modifiers still shape the weights). */
private object PureRandomSource : TrackSource(
    type = MixSourceType.PURE_RANDOM,
    labelRes = com.foamplayer.app.R.string.mix_source_random,
    descriptionRes = com.foamplayer.app.R.string.mix_source_random_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? = context.tracks
        .filter(isAllowed)
        .pickWeighted(random) { multiplier(it) }
}

/**
 * Group sources: the group is drawn by listening score, then one uniformly
 * random eligible track is drawn inside it. Least variants invert the score.
 */
private class GroupPlayCountSource(
    type: String,
    labelRes: Int,
    descriptionRes: Int,
    private val kind: GroupKind,
    private val inverse: Boolean
) : GroupSource(type, labelRes, descriptionRes) {

    enum class GroupKind { ARTIST, ALBUM, GENRE }

    override val params: List<MixParamSpec> =
        if (kind == GroupKind.GENRE) {
            listOf(
                MixParamSpec(
                    key = "include_unknown",
                    labelRes = com.foamplayer.app.R.string.mix_param_include_unknown,
                    kind = MixParamKind.SWITCH,
                    default = "true",
                    descriptionRes = com.foamplayer.app.R.string.mix_param_include_unknown_desc
                )
            )
        } else {
            emptyList()
        }

    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        val includeUnknown = params.boolParam("include_unknown", true)
        val groups = LinkedHashMap<String, MutableList<TrackEntity>>()
        context.tracks.forEach { track ->
            if (!isAllowed(track)) return@forEach
            val keys = when (kind) {
                GroupKind.ARTIST -> track.artistGroupKeys()
                GroupKind.ALBUM -> listOf(track.albumGroupKey())
                GroupKind.GENRE -> track.genreGroupKeys(includeUnknown)
            }
            keys.forEach { key -> groups.getOrPut(key) { mutableListOf() }.add(track) }
        }
        if (groups.isEmpty()) return null

        val rawScores = groups.mapValues { (_, tracks) ->
            tracks.sumOf { it.playCount.coerceAtLeast(0).toDouble() }
        }
        val maxScore = rawScores.values.maxOrNull() ?: 0.0
        if (!inverse && maxScore <= 0.0) return null

        return groups.pickGroup(random) { key, tracks ->
            val raw = rawScores[key] ?: 0.0
            val base = if (inverse) (maxScore - raw + 1.0) else raw
            val averageMultiplier = tracks.map(multiplier).average().takeIf { it.isFinite() } ?: 1.0
            base * averageMultiplier
        }
    }
}

/** Tracks sharing the current track's artist. */
private object SameArtistSource : TrackSource(
    type = MixSourceType.SAME_ARTIST,
    labelRes = com.foamplayer.app.R.string.mix_source_same_artist,
    descriptionRes = com.foamplayer.app.R.string.mix_source_same_artist_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        val current = context.currentTrack ?: return null
        val artists = current.artist.multiValues().map { it.lowercase() }.toSet()
        if (artists.isEmpty()) return null
        return context.tracks
            .filter {
                isAllowed(it) && it.id != current.id &&
                    it.artist.multiValues().any { value -> value.lowercase() in artists }
            }
            .pickWeighted(random) { multiplier(it) }
    }
}

/** Tracks from the current track's album. */
private object SameAlbumSource : TrackSource(
    type = MixSourceType.SAME_ALBUM,
    labelRes = com.foamplayer.app.R.string.mix_source_same_album,
    descriptionRes = com.foamplayer.app.R.string.mix_source_same_album_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        val current = context.currentTrack ?: return null
        val album = current.album.trim()
        if (album.isEmpty()) return null
        return context.tracks
            .filter {
                isAllowed(it) && it.id != current.id && it.album.trim().equals(album, ignoreCase = true)
            }
            .pickWeighted(random) { multiplier(it) }
    }
}

/** Tracks sharing at least one genre with the current track. */
private object SameGenreSource : TrackSource(
    type = MixSourceType.SAME_GENRE,
    labelRes = com.foamplayer.app.R.string.mix_source_same_genre,
    descriptionRes = com.foamplayer.app.R.string.mix_source_same_genre_desc
) {
    override fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        val current = context.currentTrack ?: return null
        return context.tracks
            .filter { isAllowed(it) && it.id != current.id && sharesGenre(it, current) }
            .pickWeighted(random) { multiplier(it) }
    }
}

/** Every built-in source, in the order shown by the settings picker. */
internal object BuiltInMixSources {
    val all: List<MixSource> = listOf(
        PlayCountSource(
            MixSourceType.MOST_PLAYED,
            com.foamplayer.app.R.string.mix_source_most_played,
            com.foamplayer.app.R.string.mix_source_most_played_desc,
            inverse = false
        ),
        PlayCountSource(
            MixSourceType.LEAST_PLAYED,
            com.foamplayer.app.R.string.mix_source_least_played,
            com.foamplayer.app.R.string.mix_source_least_played_desc,
            inverse = true
        ),
        RecentlyPlayedSource,
        NotRecentlyPlayedSource,
        FavoritesSource,
        LikedSource,
        ForgottenFavoritesSource,
        RecentlyAddedSource,
        PureRandomSource,
        GroupPlayCountSource(
            MixSourceType.TOP_ARTISTS,
            com.foamplayer.app.R.string.mix_source_top_artists,
            com.foamplayer.app.R.string.mix_source_top_artists_desc,
            GroupPlayCountSource.GroupKind.ARTIST,
            inverse = false
        ),
        GroupPlayCountSource(
            MixSourceType.LEAST_ARTISTS,
            com.foamplayer.app.R.string.mix_source_least_artists,
            com.foamplayer.app.R.string.mix_source_least_artists_desc,
            GroupPlayCountSource.GroupKind.ARTIST,
            inverse = true
        ),
        GroupPlayCountSource(
            MixSourceType.TOP_ALBUMS,
            com.foamplayer.app.R.string.mix_source_top_albums,
            com.foamplayer.app.R.string.mix_source_top_albums_desc,
            GroupPlayCountSource.GroupKind.ALBUM,
            inverse = false
        ),
        GroupPlayCountSource(
            MixSourceType.LEAST_ALBUMS,
            com.foamplayer.app.R.string.mix_source_least_albums,
            com.foamplayer.app.R.string.mix_source_least_albums_desc,
            GroupPlayCountSource.GroupKind.ALBUM,
            inverse = true
        ),
        GroupPlayCountSource(
            MixSourceType.TOP_GENRES,
            com.foamplayer.app.R.string.mix_source_top_genres,
            com.foamplayer.app.R.string.mix_source_top_genres_desc,
            GroupPlayCountSource.GroupKind.GENRE,
            inverse = false
        ),
        GroupPlayCountSource(
            MixSourceType.LEAST_GENRES,
            com.foamplayer.app.R.string.mix_source_least_genres,
            com.foamplayer.app.R.string.mix_source_least_genres_desc,
            GroupPlayCountSource.GroupKind.GENRE,
            inverse = true
        ),
        SameArtistSource,
        SameAlbumSource,
        SameGenreSource
    )
}
