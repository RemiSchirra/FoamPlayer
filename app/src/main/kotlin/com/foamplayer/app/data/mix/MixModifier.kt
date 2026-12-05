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
}
