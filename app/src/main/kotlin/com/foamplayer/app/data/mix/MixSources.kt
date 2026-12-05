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
 * Two-pass weighted draw over the list with no list copies: weights are
 * computed once per eligible track into a scratch array while the total is
 * summed, then a single roll walks the stored weights. [isEligible] must be
 * applied before any weight is computed. When every eligible weight is zero:
 * null, or a uniform draw among the eligible tracks when
 * [zeroWeightFallsBackToUniform] (pickWeighted's zero-weight fallback).
 */
private inline fun List<TrackEntity>.drawWeighted(
    random: Random,
    isEligible: (TrackEntity) -> Boolean,
    zeroWeightFallsBackToUniform: Boolean,
    weight: (TrackEntity) -> Double
): TrackEntity? {
    val weights = DoubleArray(size)
    var total = 0.0
    var eligibleCount = 0
    for (index in this.indices) {
        if (!isEligible(this[index])) continue
        val value = weight(this[index])
        val safe = if (value.isFinite() && value > 0.0) value else 0.0
        weights[index] = safe
        total += safe
        eligibleCount++
    }
    if (total <= 0.0) {
        if (!zeroWeightFallsBackToUniform) return null
        if (eligibleCount == 0) return null
        var target = random.nextInt(eligibleCount)
        for (track in this) {
            if (!isEligible(track)) continue
            if (target == 0) return track
            target--
        }
        return null
    }
    var roll = random.nextDouble(total)
    var lastIndex = -1
    for (index in this.indices) {
        if (!isEligible(this[index])) continue
        lastIndex = index
        roll -= weights[index]
        if (roll < 0.0) return this[index]
    }
    return if (lastIndex >= 0) this[lastIndex] else null
}

/** Splits a stored multi-value field (genres, credited artists) into its trimmed, non-blank values. */
internal fun String?.multiValues(): List<String> =
    this?.split(com.foamplayer.app.data.repository.MULTI_VALUE_SEPARATOR)
        ?.map(String::trim)
        ?.filter(String::isNotEmpty)
        ?.distinct()
        .orEmpty()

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
        val tracks = context.tracks
        // Max over the eligible tracks, needed before any weight: "most" has
        // nothing to offer until at least one track has been played.
        var max = 0
        for (track in tracks) {
            if (isAllowed(track)) max = maxOf(max, track.playCount.coerceAtLeast(0))
        }
        if (!inverse && max <= 0) return null
        if (inverse) {
            // Least played: a weighted draw that favors unplayed tracks.
            return tracks.drawWeighted(
                random,
                isAllowed,
                zeroWeightFallsBackToUniform = true
            ) { track ->
                (max - track.playCount.coerceAtLeast(0) + 1).toDouble() * multiplier(track)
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
        for (track in tracks) {
            if (!isAllowed(track)) continue
            histogram.merge(track.playCount.coerceAtLeast(0), 1, Int::plus)
        }
        val levelWeight = HashMap<Int, Double>(histogram.size)
        var higher = 0
        for (level in histogram.keys.sortedDescending()) {
            levelWeight[level] = exp(-higher / MOST_PLAYED_RANK_DECAY)
            higher += histogram.getValue(level)
        }
        return tracks.drawWeighted(
            random,
            isAllowed,
            zeroWeightFallsBackToUniform = false
        ) { track ->
            val count = track.playCount.coerceAtLeast(0)
            count * count * (levelWeight[count] ?: 0.0) * multiplier(track)
        }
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
        return context.tracks.drawWeighted(
            random,
            { isAllowed(it) && (it.lastPlayedAt ?: Long.MIN_VALUE) >= cutoff },
            zeroWeightFallsBackToUniform = true
        ) { track ->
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
        return context.tracks.drawWeighted(
            random,
            { isAllowed(it) && (it.lastPlayedAt == null || it.lastPlayedAt < cutoff) },
            zeroWeightFallsBackToUniform = true
        ) { multiplier(it) }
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
    ): TrackEntity? = context.tracks.drawWeighted(
        random,
        { isAllowed(it) && it.score >= 2 },
        zeroWeightFallsBackToUniform = true
    ) { multiplier(it) }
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
    ): TrackEntity? = context.tracks.drawWeighted(
        random,
        { isAllowed(it) && it.score >= 1 },
        zeroWeightFallsBackToUniform = true
    ) { it.score.toDouble() * multiplier(it) }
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
        return context.tracks.drawWeighted(
            random,
            { isAllowed(it) && it.score >= 1 && (it.lastPlayedAt == null || it.lastPlayedAt < cutoff) },
            zeroWeightFallsBackToUniform = true
        ) { it.score.toDouble() * multiplier(it) }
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
        return context.tracks.drawWeighted(
            random,
            { isAllowed(it) && it.dateAdded > 0 && it.dateAdded >= cutoff },
            zeroWeightFallsBackToUniform = true
        ) { track ->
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
    ): TrackEntity? = context.tracks.drawWeighted(
        random,
        isAllowed,
        zeroWeightFallsBackToUniform = true
    ) { multiplier(it) }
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
    ): TrackEntity? = prepare(context, params).pick(
        excluded = emptySet(),
        isAllowed = isAllowed,
        multiplier = multiplier,
        random = random
    )

    /**
     * Groups are built once per batch over the statically eligible pool: the
     * per-draw walk only accumulates counts and score sums, so grouping and
     * its string parsing never run per pick.
     */
    override fun prepare(context: MixPickContext, params: Map<String, String>): MixPreparedSource {
        val includeUnknown = params.boolParam("include_unknown", true)
        val groups = ArrayList<MutableList<Int>>() // group index -> track indices
        val groupIndexByKey = HashMap<String, Int>()
        val trackGroups = ArrayList<IntArray>(context.tracks.size) // track index -> group indices
        for ((trackIndex, track) in context.tracks.withIndex()) {
            val keys = context.keys.keys(track)
            val memberships = when (kind) {
                GroupKind.ARTIST -> keys.artistGroups
                GroupKind.ALBUM -> listOf(keys.albumGroup)
                GroupKind.GENRE ->
                    if (keys.genres.isEmpty()) {
                        if (includeUnknown) listOf(UNKNOWN_GROUP) else emptyList()
                    } else {
                        keys.genres
                    }
            }
            val indices = IntArray(memberships.size)
            for ((i, key) in memberships.withIndex()) {
                val groupIndex = groupIndexByKey.getOrPut(key) {
                    groups.add(ArrayList())
                    groups.lastIndex
                }
                indices[i] = groupIndex
                groups[groupIndex].add(trackIndex)
            }
            trackGroups.add(indices)
        }
        return PreparedGroups(context.tracks, groups, trackGroups, inverse)
    }

    /** Per-draw accumulator over the batch's group structure. */
    private class PreparedGroups(
        private val tracks: List<TrackEntity>,
        private val groupTracks: List<List<Int>>,
        private val trackGroups: List<IntArray>,
        private val inverse: Boolean
    ) : MixPreparedSource {
        // One slot per group, reused across the batch's draws: no per-draw map churn.
        private val counts = IntArray(groupTracks.size)
        private val playSums = DoubleArray(groupTracks.size)
        private val multiplierSums = DoubleArray(groupTracks.size)
        private val weights = DoubleArray(groupTracks.size)

        override fun pick(
            excluded: Set<Long>,
            isAllowed: (TrackEntity) -> Boolean,
            multiplier: (TrackEntity) -> Double,
            random: Random
        ): TrackEntity? {
            if (groupTracks.isEmpty()) return null
            counts.fill(0)
            playSums.fill(0.0)
            multiplierSums.fill(0.0)
            var eligibleTracks = 0
            for ((trackIndex, track) in tracks.withIndex()) {
                if (track.id in excluded || !isAllowed(track)) continue
                eligibleTracks++
                val playCount = track.playCount.coerceAtLeast(0).toDouble()
                val trackMultiplier = multiplier(track)
                for (groupIndex in trackGroups[trackIndex]) {
                    counts[groupIndex]++
                    playSums[groupIndex] += playCount
                    multiplierSums[groupIndex] += trackMultiplier
                }
            }
            if (eligibleTracks == 0) return null

            // Listening score per eligible group, and the top of that ranking.
            var maxScore = 0.0
            for (groupIndex in groupTracks.indices) {
                if (counts[groupIndex] > 0) maxScore = maxOf(maxScore, playSums[groupIndex])
            }
            if (!inverse && maxScore <= 0.0) return null

            // Group weight: score base × average track multiplier.
            var total = 0.0
            var eligibleGroups = 0
            for (groupIndex in groupTracks.indices) {
                if (counts[groupIndex] == 0) {
                    weights[groupIndex] = 0.0
                    continue
                }
                val raw = playSums[groupIndex]
                val base = if (inverse) (maxScore - raw + 1.0) else raw
                val average = multiplierSums[groupIndex] / counts[groupIndex]
                val value = base * (if (average.isFinite()) average else 1.0)
                val safe = if (value.isFinite() && value > 0.0) value else 0.0
                weights[groupIndex] = safe
                total += safe
                eligibleGroups++
            }

            var chosen = -1
            if (total <= 0.0) {
                // Uniform among the eligible groups (pickGroup's zero-weight fallback).
                chosen = eligibleGroupAt(random.nextInt(eligibleGroups))
            } else {
                var roll = random.nextDouble(total)
                for (groupIndex in groupTracks.indices) {
                    roll -= weights[groupIndex]
                    if (roll < 0.0) {
                        chosen = groupIndex
                        break
                    }
                }
                if (chosen == -1) chosen = eligibleGroupAt(eligibleGroups - 1)
            }
            return pickTrackInGroup(chosen, excluded, isAllowed, random)
        }

        /** Index of the [ordinal]-th eligible group, in group order. */
        private fun eligibleGroupAt(ordinal: Int): Int {
            var remaining = ordinal
            for (groupIndex in groupTracks.indices) {
                if (counts[groupIndex] == 0) continue
                if (remaining == 0) return groupIndex
                remaining--
            }
            return groupTracks.lastIndex
        }

        /** Uniform random eligible track inside the chosen group. */
        private fun pickTrackInGroup(
            groupIndex: Int,
            excluded: Set<Long>,
            isAllowed: (TrackEntity) -> Boolean,
            random: Random
        ): TrackEntity? {
            var count = 0
            for (trackIndex in groupTracks[groupIndex]) {
                val track = tracks[trackIndex]
                if (track.id !in excluded && isAllowed(track)) count++
            }
            if (count == 0) return null
            var target = random.nextInt(count)
            for (trackIndex in groupTracks[groupIndex]) {
                val track = tracks[trackIndex]
                if (track.id in excluded || !isAllowed(track)) continue
                if (target == 0) return track
                target--
            }
            return null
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
        val artists = context.keys.keys(current).artists
        if (artists.isEmpty()) return null
        return context.tracks.drawWeighted(
            random,
            { track ->
                isAllowed(track) && track.id != current.id &&
                    context.keys.keys(track).artists.any { it in artists }
            },
            zeroWeightFallsBackToUniform = true
        ) { multiplier(it) }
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
        val albumGroup = context.keys.keys(current).albumGroup
        if (albumGroup == UNKNOWN_GROUP) return null
        return context.tracks.drawWeighted(
            random,
            { track ->
                isAllowed(track) && track.id != current.id &&
                    context.keys.keys(track).albumGroup == albumGroup
            },
            zeroWeightFallsBackToUniform = true
        ) { multiplier(it) }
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
        val genres = context.keys.keys(current).genres
        return context.tracks.drawWeighted(
            random,
            { track ->
                isAllowed(track) && track.id != current.id &&
                    context.keys.keys(track).genres.any { it in genres }
            },
            zeroWeightFallsBackToUniform = true
        ) { multiplier(it) }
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
