package com.foamplayer.app.data.mix

import com.foamplayer.app.data.db.entities.TrackEntity
import kotlin.random.Random

/**
 * Generates batches of unique tracks from a [Mix].
 *
 * Each slot draws a source with probability proportional to its weight, asks
 * it for a track, and retries with the remaining sources when it has nothing
 * eligible to offer (their weights are then redistributed automatically).
 * Modifiers are evaluated once per slot, so every source sees the same
 * exclusions and multipliers.
 *
 * Repeats stay inside the mix: when every source is out of fresh tracks, the
 * engine redraws from the sources' own pools, first skipping the most recent
 * tracks so a repeat never lands next to itself, then allowing any repeat.
 * A uniform random fallback only applies when a source has nothing to offer
 * at all (e.g. most played with no play counts); if the library is smaller
 * than the requested batch, the engine starts over and allows repeats.
 */
class MixEngine(private val registry: MixRegistry = MixRegistry) {

    fun generate(
        mix: Mix,
        tracks: List<TrackEntity>,
        currentTrack: TrackEntity? = null,
        count: Int,
        history: List<TrackEntity> = emptyList(),
        excludedIds: Set<Long> = emptySet(),
        random: Random = Random.Default,
        now: Long = System.currentTimeMillis()
    ): List<TrackEntity> {
        if (count <= 0 || tracks.isEmpty()) return emptyList()

        val sources = mix.sources.mapNotNull { config ->
            registry.source(config.type)?.let { source -> source to config }
        }.filter { (_, config) -> config.weight.isFinite() && config.weight > 0f }

        val modifiers = mix.modifiers
            .filter { it.enabled }
            .mapNotNull { config ->
                registry.modifier(config.type)?.let { modifier -> modifier to config.params }
            }

        val picks = ArrayList<TrackEntity>(count)
        val used = HashSet<Long>(excludedIds)
        val recent = ArrayList<TrackEntity>(history.size + count)
        recent.addAll(history)
        val context = MixPickContext(tracks = tracks, currentTrack = currentTrack, now = now)

        repeat(count) {
            var evaluation = Evaluation(modifiers, recent, now)
            // 1. Fresh tracks: nothing already queued or drawn this batch.
            // 2. Repeats inside the mix, skipping the most recent tracks so a
            //    repeat never lands next to itself.
            // 3. Repeats inside the mix with no exclusion, so even a tiny played
            //    pool keeps rotating. The random fallback only applies when a
            //    source has nothing to offer at all.
            var pick = pickFromSources(sources, context, evaluation, used, random)
                ?: pickFromSources(sources, context, evaluation, repeatAvoidIds(recent), random)
                ?: pickFromSources(sources, context, evaluation, emptySet(), random)
                ?: fallbackAllowed(tracks, used, evaluation, random)

            if (pick == null) {
                // Modifiers exclude every remaining track: relax them rather than
                // returning a short batch.
                pick = fallbackAny(tracks, used, random)
            }

            if (pick == null) {
                // The whole library has been used: allow repeats, like the old
                // auxiliary draw did for small libraries.
                used.clear()
                evaluation = Evaluation(modifiers, recent, now)
                pick = pickFromSources(sources, context, evaluation, used, random)
                    ?: fallbackAllowed(tracks, used, evaluation, random)
                    ?: tracks.randomOrNull(random)
            }

            if (pick == null) return@repeat
            picks += pick
            used += pick.id
            recent.add(0, pick)
        }

        return picks
    }

    /** Tries sources in weighted order, dropping the ones that have nothing eligible. */
    private fun pickFromSources(
        sources: List<Pair<MixSource, MixSourceConfig>>,
        context: MixPickContext,
        evaluation: Evaluation,
        used: Set<Long>,
        random: Random
    ): TrackEntity? {
        if (sources.isEmpty()) return null
        val remaining = sources.toMutableList()
        val isAllowed: (TrackEntity) -> Boolean = { track ->
            track.id !in used && evaluation.isAllowed(track)
        }
        val multiplier: (TrackEntity) -> Double = evaluation::multiplier
        while (remaining.isNotEmpty()) {
            val index = weightedSourceIndex(remaining, random)
            val (source, config) = remaining.removeAt(index)
            val pick = source.pick(context, config.params, isAllowed, multiplier, random)
            if (pick != null && pick.id !in used) return pick
        }
        return null
    }

    private fun weightedSourceIndex(
        sources: List<Pair<MixSource, MixSourceConfig>>,
        random: Random
    ): Int {
        val total = sources.sumOf { it.second.weight.toDouble() }
        if (total <= 0.0) return random.nextInt(sources.size)
        var roll = random.nextDouble(total)
        for (index in sources.indices) {
            roll -= sources[index].second.weight
            if (roll < 0.0) return index
        }
        return sources.lastIndex
    }

    private fun fallbackAllowed(
        tracks: List<TrackEntity>,
        used: Set<Long>,
        evaluation: Evaluation,
        random: Random
    ): TrackEntity? = tracks
        .filter { it.id !in used && evaluation.isAllowed(it) }
        .randomOrNull(random)

    private fun fallbackAny(
        tracks: List<TrackEntity>,
        used: Set<Long>,
        random: Random
    ): TrackEntity? = tracks
        .filter { it.id !in used }
        .randomOrNull(random)

    /** Modifier verdicts for one slot, memoized per track id. */
    private class Evaluation(
        private val modifiers: List<Pair<MixModifier, Map<String, String>>>,
        private val history: List<TrackEntity>,
        private val now: Long
    ) {
        private val allowed = HashMap<Long, Boolean>()
        private val multipliers = HashMap<Long, Double>()

        fun isAllowed(track: TrackEntity): Boolean = allowed.getOrPut(track.id) {
            val context = MixModifierContext(track, history, now)
            modifiers.all { (modifier, params) -> modifier.isAllowed(context, params) }
        }

        fun multiplier(track: TrackEntity): Double = multipliers.getOrPut(track.id) {
            val context = MixModifierContext(track, history, now)
            var result = 1.0
            modifiers.forEach { (modifier, params) ->
                val value = modifier.multiplier(context, params)
                if (value.isFinite() && value >= 0.0) result *= value
            }
            result
        }
    }

    /**
     * Ids of the tracks a repeat must not land next to: the current track, the
     * picks of the running batch and the most recently played history.
     */
    private fun repeatAvoidIds(recent: List<TrackEntity>): Set<Long> =
        recent.take(REPEAT_RECENT_WINDOW).mapTo(HashSet()) { it.id }

    private companion object {

        /** How many of the most recent tracks a repeat pass must skip. */
        const val REPEAT_RECENT_WINDOW = 10
    }
}
