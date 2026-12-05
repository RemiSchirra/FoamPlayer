package com.foamplayer.app.data.mix

import androidx.annotation.StringRes
import com.foamplayer.app.data.db.entities.TrackEntity
import kotlin.random.Random

/** Everything a source needs to rate and pick tracks. */
data class MixPickContext(
    val tracks: List<TrackEntity>,
    val currentTrack: TrackEntity?,
    val now: Long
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
}
