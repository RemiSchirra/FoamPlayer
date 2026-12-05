package com.foamplayer.app.data.mix

import com.foamplayer.app.data.db.entities.TrackEntity
import kotlin.random.Random

/**
 * Generates batches of unique tracks from a [Mix].
 *
 * The batch runs in three phases. History-independent modifier verdicts and
 * multipliers are precomputed in one pass over the library, leaving a pool of
 * statically eligible candidates. Each source is then prepared once for the
 * batch (group maps, parsed multi-value fields). Per slot only the
 * history-dependent modifiers are rebuilt — a rolling window over the picks —
 * and the sources draw from the precomputed structures with allocation-free
 * walks, so large libraries no longer pay a full re-filter, a modifier sweep
 * and fresh string splits per candidate per draw.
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

        // Phase 1: history-independent verdicts and multipliers in one pass.
        // The survivors are the pool every source draws from, indexed by id so
        // the slot phase resolves arrays without per-candidate map churn.
        val staticModifiers = modifiers.filter { (modifier, _) -> !modifier.historyDependent }
        val candidates = ArrayList<TrackEntity>(tracks.size)
        val staticMultipliers = DoubleArray(tracks.size)
        val candidateIndex = HashMap<Long, Int>(tracks.size * 2)
        for (track in tracks) {
            val modifierContext = MixModifierContext(track, emptyList(), now)
            var allowed = true
            var multiplier = 1.0
            for ((modifier, params) in staticModifiers) {
                if (!modifier.isAllowed(modifierContext, params)) {
                    allowed = false
                    break
                }
                val value = modifier.multiplier(modifierContext, params)
                if (value.isFinite() && value >= 0.0) multiplier *= value
            }
            if (allowed) {
                candidateIndex[track.id] = candidates.size
                staticMultipliers[candidates.size] = multiplier
                candidates.add(track)
            }
        }

        // Phase 2: each source prepares its per-batch structures once.
        val keys = TrackKeyCache()
        val context = MixPickContext(
            tracks = candidates,
            currentTrack = currentTrack,
            now = now,
            keys = keys
        )
        val prepared = sources.map { (source, config) ->
            PreparedSource(source.prepare(context, config.params), config.weight)
        }

        val picks = ArrayList<TrackEntity>(count)
        val used = HashSet<Long>(excludedIds)
        val recent = ArrayList<TrackEntity>(history.size + count)
        recent.addAll(history)
        val historyModifiers = modifiers.filter { (modifier, _) -> modifier.historyDependent }

        // Phase 3: one slot per pick; only the history-dependent verdicts are
        // rebuilt, computed eagerly for the whole pool in one tight loop per
        // slot, so every source and pass pays one id lookup plus an array read.
        repeat(count) {
            val slotModifiers = historyModifiers.map { (modifier, params) ->
                modifier.prepareSlot(recent, params, keys, now)
            }
            val slotAllowed = BooleanArray(candidates.size)
            for (index in candidates.indices) {
                slotAllowed[index] = slotModifiers.all { it.isAllowed(candidates[index]) }
            }
            val slotMultipliers = DoubleArray(candidates.size)
            for (index in candidates.indices) {
                var result = staticMultipliers[index]
                slotModifiers.forEach { slot ->
                    val value = slot.multiplier(candidates[index])
                    if (value.isFinite() && value >= 0.0) result *= value
                }
                slotMultipliers[index] = result
            }
            val isAllowed: (TrackEntity) -> Boolean = { track ->
                slotAllowed[candidateIndex.getValue(track.id)]
            }
            val multiplier: (TrackEntity) -> Double = { track ->
                slotMultipliers[candidateIndex.getValue(track.id)]
            }

            // 1. Fresh tracks: nothing already queued or drawn this batch.
            // 2. Repeats inside the mix, skipping the most recent tracks so a
            //    repeat never lands next to itself.
            // 3. Repeats inside the mix with no exclusion, so even a tiny played
            //    pool keeps rotating. The random fallback only applies when a
            //    source has nothing to offer at all.
            var pick = pickFromSources(prepared, used, isAllowed, multiplier, random)
                ?: pickFromSources(prepared, repeatAvoidIds(recent), isAllowed, multiplier, random)
                ?: pickFromSources(prepared, emptySet(), isAllowed, multiplier, random)
                ?: fallbackAllowed(candidates, used, isAllowed, random)

            if (pick == null) {
                // Modifiers exclude every remaining track: relax them rather than
                // returning a short batch.
                pick = fallbackAny(tracks, used, random)
            }

            if (pick == null) {
                // The whole library has been used: allow repeats, like the old
                // auxiliary draw did for small libraries.
                used.clear()
                pick = pickFromSources(prepared, used, isAllowed, multiplier, random)
                    ?: fallbackAllowed(candidates, used, isAllowed, random)
                    ?: tracks.randomOrNull(random)
            }

            if (pick == null) return@repeat
            picks += pick
            used += pick.id
            recent.add(0, pick)
        }

        return picks
    }

    /** A source prepared for the batch, with its selection weight. */
    private class PreparedSource(
        val prepared: MixPreparedSource,
        val weight: Float
    )

    /** Tries sources in weighted order, dropping the ones that have nothing eligible. */
    private fun pickFromSources(
        sources: List<PreparedSource>,
        excluded: Set<Long>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? {
        if (sources.isEmpty()) return null
        val remaining = sources.toMutableList()
        while (remaining.isNotEmpty()) {
            val index = weightedSourceIndex(remaining, random)
            val source = remaining.removeAt(index)
            val pick = source.prepared.pick(excluded, isAllowed, multiplier, random)
            if (pick != null && pick.id !in excluded) return pick
        }
        return null
    }

    private fun weightedSourceIndex(
        sources: List<PreparedSource>,
        random: Random
    ): Int {
        val total = sources.sumOf { it.weight.toDouble() }
        if (total <= 0.0) return random.nextInt(sources.size)
        var roll = random.nextDouble(total)
        for (index in sources.indices) {
            roll -= sources[index].weight
            if (roll < 0.0) return index
        }
        return sources.lastIndex
    }

    private fun fallbackAllowed(
        candidates: List<TrackEntity>,
        used: Set<Long>,
        isAllowed: (TrackEntity) -> Boolean,
        random: Random
    ): TrackEntity? = candidates
        .filter { it.id !in used && isAllowed(it) }
        .randomOrNull(random)

    private fun fallbackAny(
        tracks: List<TrackEntity>,
        used: Set<Long>,
        random: Random
    ): TrackEntity? = tracks
        .filter { it.id !in used }
        .randomOrNull(random)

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
