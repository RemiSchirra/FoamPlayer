package com.foamplayer.app.data.mix

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * A user-created recommendation algorithm. [sources] are weighted selection
 * criteria; [modifiers] are global rules applied on top of them. Built-in
 * presets are read-only and live in [MixPresets]; only custom mixes are
 * persisted.
 */
@Immutable
@Serializable
data class Mix(
    val id: String,
    val name: String,
    val sources: List<MixSourceConfig> = emptyList(),
    val modifiers: List<MixModifierConfig> = emptyList(),
    /** Display name resource for a built-in preset; custom mixes carry a literal [name]. */
    @StringRes val nameRes: Int? = null,
    /** Description resource for a built-in preset; custom mixes have none. */
    @StringRes val descriptionRes: Int? = null
) {
    val isPreset: Boolean get() = id.startsWith(MixPresets.PRESET_PREFIX)
}

/** One weighted source of a [Mix]. [params] holds the source's user settings. */
@Immutable
@Serializable
data class MixSourceConfig(
    val type: String,
    val weight: Float = 25f,
    val params: Map<String, String> = emptyMap()
)

/** One global rule of a [Mix]. Disabled modifiers stay configured but are ignored. */
@Immutable
@Serializable
data class MixModifierConfig(
    val type: String,
    val enabled: Boolean = true,
    val params: Map<String, String> = emptyMap()
)

/** How a parameter is rendered and formatted by the automatic settings form. */
enum class MixParamKind {
    SLIDER,
    SWITCH
}

/** How a slider parameter's value is displayed next to the slider. */
enum class MixParamDisplay {
    NUMBER,
    PERCENT,
    MULTIPLIER
}

/**
 * Description of one user-tunable parameter of a source or modifier. The
 * settings screen renders the form automatically from these specs, so a new
 * source or modifier only has to declare its parameters.
 */
@Immutable
data class MixParamSpec(
    val key: String,
    @StringRes val labelRes: Int,
    val kind: MixParamKind,
    val default: String,
    val min: Float = 0f,
    val max: Float = 1f,
    val step: Float = 1f,
    val display: MixParamDisplay = MixParamDisplay.NUMBER,
    @StringRes val unitRes: Int? = null,
    @StringRes val descriptionRes: Int? = null
)

/** Reads a float parameter, falling back to [default] when absent or malformed. */
fun Map<String, String>.floatParam(key: String, default: Float): Float =
    this[key]?.toFloatOrNull()?.takeIf { it.isFinite() } ?: default

/** Reads an integer parameter, falling back to [default] when absent or malformed. */
fun Map<String, String>.intParam(key: String, default: Int): Int =
    this[key]?.toFloatOrNull()?.takeIf { it.isFinite() }?.toInt() ?: default

/** Reads a boolean parameter, falling back to [default] when absent or malformed. */
fun Map<String, String>.boolParam(key: String, default: Boolean): Boolean =
    this[key]?.toBooleanStrictOrNull() ?: default

/** Builds a parameter map from a source/modifier's declared defaults. */
fun List<MixParamSpec>.defaultParams(): Map<String, String> =
    associate { it.key to it.default }
