package com.foamplayer.app.data.mix

import androidx.annotation.StringRes
import com.foamplayer.app.data.db.entities.TrackEntity

/** One candidate track plus the playback history a modifier may inspect. */
data class MixModifierContext(
    val track: TrackEntity,
    /** Most recent first: the current track, then the tracks played before it, then the batch picks. */
    val history: List<TrackEntity>,
    val now: Long
)

/**
 * A global rule applied on top of every source. [isAllowed] is a hard
 * exclusion; [multiplier] is a soft weight factor. Both are combined in list
 * order by [MixEngine].
 */
interface MixModifier {
    val type: String

    @get:StringRes
    val labelRes: Int

    @get:StringRes
    val descriptionRes: Int

    /** Parameters rendered by the automatic settings form. */
    val params: List<MixParamSpec> get() = emptyList()

    fun isAllowed(context: MixModifierContext, params: Map<String, String>): Boolean = true

    fun multiplier(context: MixModifierContext, params: Map<String, String>): Double = 1.0

    /**
     * False when [isAllowed] and [multiplier] depend only on the candidate
     * track, so [MixEngine] precomputes the verdicts once per batch instead of
     * once per candidate per slot. True for rules that inspect
     * [MixModifierContext.history] (repeat windows, consecutive-run caps).
     */
    val historyDependent: Boolean get() = false

    /**
     * Builds the per-slot verdicts over [history] (most recent first). Called
     * once per slot for history-dependent modifiers and shared by every source
     * and fallback pass; built-ins parse the window once so each candidate
     * verdict stays cheap. Default: the shared per-candidate path.
     */
    fun prepareSlot(
        history: List<TrackEntity>,
        params: Map<String, String>,
        keys: TrackKeyCache,
        now: Long
    ): MixSlotModifier = MixSlotModifierLegacy(this, params, history, now)
}

/** Per-slot verdicts of the history-dependent modifiers. */
interface MixSlotModifier {
    fun isAllowed(track: TrackEntity): Boolean

    fun multiplier(track: TrackEntity): Double = 1.0
}

/** [MixSlotModifier] wrapper over the shared [MixModifier] per-candidate path. */
internal class MixSlotModifierLegacy(
    private val modifier: MixModifier,
    private val params: Map<String, String>,
    private val history: List<TrackEntity>,
    private val now: Long
) : MixSlotModifier {
    override fun isAllowed(track: TrackEntity): Boolean =
        modifier.isAllowed(MixModifierContext(track, history, now), params)

    override fun multiplier(track: TrackEntity): Double =
        modifier.multiplier(MixModifierContext(track, history, now), params)
}
