package com.foamplayer.app.data.mix

import com.foamplayer.app.data.db.entities.TrackEntity

private const val DAY_MS = 86_400_000L

/** Hard-excludes disliked tracks (score -1). */
private object ExcludeDislikedModifier : MixModifier {
    override val type = MixModifierType.EXCLUDE_DISLIKED
    override val labelRes = com.foamplayer.app.R.string.mix_modifier_exclude_disliked
    override val descriptionRes = com.foamplayer.app.R.string.mix_modifier_exclude_disliked_desc

    override fun isAllowed(context: MixModifierContext, params: Map<String, String>): Boolean =
        context.track.score >= 0
}

/** Soft score multipliers: liked and favorite tracks become more likely. */
private object ScoreMultiplierModifier : MixModifier {
    override val type = MixModifierType.SCORE_MULTIPLIER
    override val labelRes = com.foamplayer.app.R.string.mix_modifier_score_multiplier
    override val descriptionRes = com.foamplayer.app.R.string.mix_modifier_score_multiplier_desc

    override val params = listOf(
        MixParamSpec(
            key = "like",
            labelRes = com.foamplayer.app.R.string.mix_param_like_multiplier,
            kind = MixParamKind.SLIDER,
            default = "2",
            min = 0f,
            max = 10f,
            step = 0.5f,
            display = MixParamDisplay.MULTIPLIER
        ),
        MixParamSpec(
            key = "favorite",
            labelRes = com.foamplayer.app.R.string.mix_param_favorite_multiplier,
            kind = MixParamKind.SLIDER,
            default = "4",
            min = 0f,
            max = 10f,
            step = 0.5f,
            display = MixParamDisplay.MULTIPLIER
        ),
        MixParamSpec(
            key = "dislike",
            labelRes = com.foamplayer.app.R.string.mix_param_dislike_multiplier,
            kind = MixParamKind.SLIDER,
            default = "0.5",
            min = 0f,
            max = 1f,
            step = 0.05f,
            display = MixParamDisplay.MULTIPLIER
        )
    )

    override fun multiplier(context: MixModifierContext, params: Map<String, String>): Double =
        when (context.track.score) {
            2 -> params.floatParam("favorite", 4f).toDouble()
            1 -> params.floatParam("like", 2f).toDouble()
            -1 -> params.floatParam("dislike", 0.5f).toDouble()
            else -> 1.0
        }
}

/** Excludes the last N tracks (current track + history + this batch's picks). */
private object NoRepeatModifier : MixModifier {
    override val type = MixModifierType.NO_REPEAT
    override val labelRes = com.foamplayer.app.R.string.mix_modifier_no_repeat
    override val descriptionRes = com.foamplayer.app.R.string.mix_modifier_no_repeat_desc

    override val params = listOf(
        MixParamSpec(
            key = "count",
            labelRes = com.foamplayer.app.R.string.mix_param_tracks,
            kind = MixParamKind.SLIDER,
            default = "20",
            min = 1f,
            max = 100f,
            step = 1f,
            unitRes = com.foamplayer.app.R.string.mix_unit_tracks,
            descriptionRes = com.foamplayer.app.R.string.mix_param_tracks_desc
        )
    )

    override val historyDependent = true

    override fun isAllowed(context: MixModifierContext, params: Map<String, String>): Boolean {
        val count = params.intParam("count", 20).coerceIn(1, 100)
        // Shared per-candidate path (direct callers); the engine uses [prepareSlot].
        val limit = minOf(count, context.history.size)
        for (index in 0 until limit) {
            if (context.history[index].id == context.track.id) return false
        }
        return true
    }

    override fun prepareSlot(
        history: List<TrackEntity>,
        params: Map<String, String>,
        keys: TrackKeyCache,
        now: Long
    ): MixSlotModifier {
        val count = params.intParam("count", 20).coerceIn(1, 100)
        // One id set per slot: the window slides with the batch picks, and each
        // candidate verdict is a hash lookup instead of a [history.size] sweep.
        val window = HashSet<Long>(count)
        val limit = minOf(count, history.size)
        for (index in 0 until limit) window += history[index].id
        return object : MixSlotModifier {
            override fun isAllowed(track: TrackEntity): Boolean = track.id !in window
        }
    }
}

/** Caps how many tracks in a row may share one artist. */
private object MaxConsecutiveArtistModifier : MixModifier {
    override val type = MixModifierType.MAX_CONSECUTIVE_ARTIST
    override val labelRes = com.foamplayer.app.R.string.mix_modifier_max_artist
    override val descriptionRes = com.foamplayer.app.R.string.mix_modifier_max_artist_desc

    override val params = listOf(
        MixParamSpec(
            key = "max",
            labelRes = com.foamplayer.app.R.string.mix_param_max,
            kind = MixParamKind.SLIDER,
            default = "1",
            min = 1f,
            max = 10f,
            step = 1f,
            descriptionRes = com.foamplayer.app.R.string.mix_param_max_desc
        )
    )

    override val historyDependent = true

    override fun isAllowed(context: MixModifierContext, params: Map<String, String>): Boolean {
        val max = params.intParam("max", 1).coerceIn(1, 10)
        val artists = context.track.artist.multiValues().map { it.lowercase() }.toSet()
        if (artists.isEmpty()) return true
        val run = context.history.takeWhile { previous ->
            previous.artist.multiValues().any { it.lowercase() in artists }
        }.size
        return run < max
    }

    override fun prepareSlot(
        history: List<TrackEntity>,
        params: Map<String, String>,
        keys: TrackKeyCache,
        now: Long
    ): MixSlotModifier {
        val max = params.intParam("max", 1).coerceIn(1, 10)
        // Only the first [max] entries can push a run over the cap; their artist
        // keys parse once per slot via the batch cache, so each candidate verdict
        // is small-set membership instead of fresh string splits.
        val limit = minOf(max, history.size)
        val window = ArrayList<List<String>>(limit)
        for (index in 0 until limit) window += keys.keys(history[index]).artists
        return object : MixSlotModifier {
            override fun isAllowed(track: TrackEntity): Boolean {
                val artists = keys.keys(track).artists
                if (artists.isEmpty()) return true
                if (window.size < max) return true // the run can never reach the cap
                for (previous in window) {
                    if (previous.none { it in artists }) return true // run stops before the cap
                }
                return false // the first [max] entries all share the artist
            }
        }
    }
}

/** Caps how many tracks in a row may share a genre. */
private object MaxConsecutiveGenreModifier : MixModifier {
    override val type = MixModifierType.MAX_CONSECUTIVE_GENRE
    override val labelRes = com.foamplayer.app.R.string.mix_modifier_max_genre
    override val descriptionRes = com.foamplayer.app.R.string.mix_modifier_max_genre_desc

    override val params = listOf(
        MixParamSpec(
            key = "max",
            labelRes = com.foamplayer.app.R.string.mix_param_max,
            kind = MixParamKind.SLIDER,
            default = "2",
            min = 1f,
            max = 10f,
            step = 1f,
            descriptionRes = com.foamplayer.app.R.string.mix_param_max_desc
        )
    )

    override val historyDependent = true

    override fun isAllowed(context: MixModifierContext, params: Map<String, String>): Boolean {
        val max = params.intParam("max", 2).coerceIn(1, 10)
        val genres = context.track.genre.multiValues().map { it.lowercase() }.toSet()
        if (genres.isEmpty()) return true
        val run = context.history.takeWhile { previous ->
            previous.genre.multiValues().any { it.lowercase() in genres }
        }.size
        return run < max
    }

    override fun prepareSlot(
        history: List<TrackEntity>,
        params: Map<String, String>,
        keys: TrackKeyCache,
        now: Long
    ): MixSlotModifier {
        val max = params.intParam("max", 2).coerceIn(1, 10)
        // Only the first [max] entries can push a run over the cap; their genre
        // keys parse once per slot via the batch cache, so each candidate verdict
        // is small-set membership instead of fresh string splits.
        val limit = minOf(max, history.size)
        val window = ArrayList<List<String>>(limit)
        for (index in 0 until limit) window += keys.keys(history[index]).genres
        return object : MixSlotModifier {
            override fun isAllowed(track: TrackEntity): Boolean {
                val genres = keys.keys(track).genres
                if (genres.isEmpty()) return true
                if (window.size < max) return true // the run can never reach the cap
                for (previous in window) {
                    if (previous.none { it in genres }) return true // run stops before the cap
                }
                return false // the first [max] entries all share the genre
            }
        }
    }
}

/** Damps tracks played recently so the mix does not loop over the same songs. */
private object FreshnessPenaltyModifier : MixModifier {
    override val type = MixModifierType.FRESHNESS_PENALTY
    override val labelRes = com.foamplayer.app.R.string.mix_modifier_freshness
    override val descriptionRes = com.foamplayer.app.R.string.mix_modifier_freshness_desc

    override val params = listOf(
        MixParamSpec(
            key = "days",
            labelRes = com.foamplayer.app.R.string.mix_param_days,
            kind = MixParamKind.SLIDER,
            default = "30",
            min = 1f,
            max = 365f,
            step = 1f,
            unitRes = com.foamplayer.app.R.string.mix_unit_days,
            descriptionRes = com.foamplayer.app.R.string.mix_param_days_desc
        ),
        MixParamSpec(
            key = "strength",
            labelRes = com.foamplayer.app.R.string.mix_param_strength,
            kind = MixParamKind.SLIDER,
            default = "0.8",
            min = 0f,
            max = 1f,
            step = 0.05f,
            display = MixParamDisplay.PERCENT,
            descriptionRes = com.foamplayer.app.R.string.mix_param_strength_desc
        )
    )

    override fun multiplier(context: MixModifierContext, params: Map<String, String>): Double {
        val strength = params.floatParam("strength", 0.8f).toDouble().coerceIn(0.0, 1.0)
        if (strength <= 0.0) return 1.0
        val lastPlayed = context.track.lastPlayedAt ?: return 1.0
        val windowMs = params.intParam("days", 30).coerceIn(1, 3650) * DAY_MS.toDouble()
        val age = (context.now - lastPlayed).coerceAtLeast(0L).toDouble()
        if (age >= windowMs) return 1.0
        val recency = 1.0 - age / windowMs
        return 1.0 / (1.0 + strength * recency)
    }
}

/** Every built-in modifier, in the order shown by the settings picker. */
internal object BuiltInMixModifiers {
    val all: List<MixModifier> = listOf(
        ExcludeDislikedModifier,
        ScoreMultiplierModifier,
        NoRepeatModifier,
        MaxConsecutiveArtistModifier,
        MaxConsecutiveGenreModifier,
        FreshnessPenaltyModifier
    )
}
