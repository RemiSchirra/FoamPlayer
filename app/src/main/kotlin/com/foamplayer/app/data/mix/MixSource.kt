package com.foamplayer.app.data.mix

import androidx.annotation.StringRes
import com.foamplayer.app.data.db.entities.TrackEntity
import kotlin.random.Random

/**
 * Everything a source needs to rate and pick tracks. [tracks] is the pool the
 * source draws from — for [MixEngine.generate] batches it is the pre-filtered
 * set of tracks that passed the history-independent modifiers, not necessarily
 * the whole library.
 */
data class MixPickContext(
    val tracks: List<TrackEntity>,
    val currentTrack: TrackEntity?,
    val now: Long,
    /** Batch-local parsed multi-value cache: shared fields parse once per track. */
    val keys: TrackKeyCache = TrackKeyCache()
)

/**
 * A way of choosing tracks. Sources rate every eligible track on a normalized
 * scale internally, so their raw numbers (play counts, timestamps) never
 * overpower each other. Group-based sources are expected to pick a group with
 * a weighted draw first and then a uniformly random eligible track inside it.
 */
interface MixSource {
    val type: String

    @get:StringRes
    val labelRes: Int

    @get:StringRes
    val descriptionRes: Int

    /** Parameters rendered by the automatic settings form. */
    val params: List<MixParamSpec> get() = emptyList()

    /**
     * Picks one track, or null when this source has nothing eligible to offer.
     * [isAllowed] must be applied before any random choice; [multiplier] is the
     * product of the enabled modifiers' score multipliers.
     */
    fun pick(
        context: MixPickContext,
        params: Map<String, String>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity?

    /**
     * Prepares the source for one [MixEngine.generate] batch. [MixPickContext.tracks]
     * holds the batch's statically eligible pool; sources with per-batch
     * structures (e.g. a group map) override this to build them once. The
     * returned picker is drawn once per slot and must not be reused across
     * batches. The default delegates each draw to [pick].
     */
    fun prepare(context: MixPickContext, params: Map<String, String>): MixPreparedSource =
        MixPreparedSourceLegacy(this, context, params)
}

/**
 * A [MixSource] prepared for one generate() batch. The batch's static
 * eligibility is baked in; each draw only receives the slot's dynamic verdicts.
 */
interface MixPreparedSource {
    /**
     * Draws one track outside [excluded] that passes [isAllowed] (the slot's
     * history-dependent verdicts), weighted by [multiplier], or null when the
     * source has nothing eligible to offer.
     */
    fun pick(
        excluded: Set<Long>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity?
}

/** Default [MixPreparedSource]: per-draw delegation to the shared [MixSource.pick]. */
internal class MixPreparedSourceLegacy(
    private val source: MixSource,
    private val context: MixPickContext,
    private val params: Map<String, String>
) : MixPreparedSource {
    override fun pick(
        excluded: Set<Long>,
        isAllowed: (TrackEntity) -> Boolean,
        multiplier: (TrackEntity) -> Double,
        random: Random
    ): TrackEntity? = source.pick(
        context = context,
        params = params,
        isAllowed = { track -> track.id !in excluded && isAllowed(track) },
        multiplier = multiplier,
        random = random
    )
}
