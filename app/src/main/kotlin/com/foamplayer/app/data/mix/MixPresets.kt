package com.foamplayer.app.data.mix

import com.foamplayer.app.R

/**
 * Read-only built-in mixes. Editing one in the settings screen clones it into a
 * custom mix (see [cloneAsCustom]); presets themselves are never persisted.
 */
object MixPresets {

    /** Id prefix marking a built-in preset (as opposed to a user mix). */
    const val PRESET_PREFIX = "preset."

    /** The out-of-box selection. */
    const val DEFAULT_PRESET_ID = PRESET_PREFIX + "balanced"

    private fun source(type: String, weight: Float, vararg params: Pair<String, String>) =
        MixSourceConfig(type = type, weight = weight, params = params.toMap())

    private fun modifier(type: String, vararg params: Pair<String, String>) =
        MixModifierConfig(type = type, params = params.toMap())

    private val presets: List<Mix> = listOf(
        Mix(
            id = PRESET_PREFIX + "discovery",
            name = "Discovery",
            nameRes = R.string.mix_preset_discovery,
            descriptionRes = R.string.mix_preset_discovery_desc,
            sources = listOf(
                source(MixSourceType.RECENTLY_ADDED, 25f),
                source(MixSourceType.RECENTLY_PLAYED, 20f),
                source(MixSourceType.TOP_GENRES, 25f),
                source(MixSourceType.NOT_RECENTLY_PLAYED, 15f),
                source(MixSourceType.PURE_RANDOM, 15f)
            ),
            modifiers = listOf(
                modifier(MixModifierType.EXCLUDE_DISLIKED),
                modifier(MixModifierType.MAX_CONSECUTIVE_ARTIST, "max" to "2")
            )
        ),
        Mix(
            id = PRESET_PREFIX + "classics",
            name = "My Classics",
            nameRes = R.string.mix_preset_classics,
            descriptionRes = R.string.mix_preset_classics_desc,
            sources = listOf(
                source(MixSourceType.MOST_PLAYED, 35f),
                source(MixSourceType.FAVORITES, 25f),
                source(MixSourceType.TOP_ARTISTS, 20f),
                source(MixSourceType.TOP_ALBUMS, 20f)
            ),
            modifiers = listOf(
                modifier(MixModifierType.EXCLUDE_DISLIKED),
                modifier(MixModifierType.NO_REPEAT, "count" to "15")
            )
        ),
        Mix(
            id = PRESET_PREFIX + "rediscovery",
            name = "Rediscovery",
            nameRes = R.string.mix_preset_rediscovery,
            descriptionRes = R.string.mix_preset_rediscovery_desc,
            sources = listOf(
                source(MixSourceType.FORGOTTEN_FAVORITES, 40f),
                source(MixSourceType.NOT_RECENTLY_PLAYED, 35f),
                source(MixSourceType.LEAST_PLAYED, 25f)
            ),
            modifiers = listOf(
                modifier(MixModifierType.EXCLUDE_DISLIKED),
                modifier(MixModifierType.MAX_CONSECUTIVE_ARTIST, "max" to "1"),
                modifier(MixModifierType.FRESHNESS_PENALTY, "days" to "60", "strength" to "0.9")
            )
        ),
        Mix(
            id = DEFAULT_PRESET_ID,
            name = "Balanced",
            nameRes = R.string.mix_preset_balanced,
            descriptionRes = R.string.mix_preset_balanced_desc,
            sources = listOf(
                source(MixSourceType.MOST_PLAYED, 20f),
                source(MixSourceType.FAVORITES, 15f),
                source(MixSourceType.RECENTLY_PLAYED, 15f),
                source(MixSourceType.RECENTLY_ADDED, 15f),
                source(MixSourceType.NOT_RECENTLY_PLAYED, 15f),
                source(MixSourceType.PURE_RANDOM, 20f)
            ),
            modifiers = listOf(
                modifier(MixModifierType.EXCLUDE_DISLIKED),
                modifier(MixModifierType.NO_REPEAT, "count" to "10"),
                modifier(MixModifierType.MAX_CONSECUTIVE_ARTIST, "max" to "2")
            )
        ),
        Mix(
            id = PRESET_PREFIX + "surprise",
            name = "Surprise me",
            nameRes = R.string.mix_preset_surprise,
            descriptionRes = R.string.mix_preset_surprise_desc,
            sources = listOf(
                source(MixSourceType.PURE_RANDOM, 60f),
                source(MixSourceType.RECENTLY_ADDED, 20f),
                source(MixSourceType.TOP_GENRES, 20f)
            ),
            modifiers = listOf(
                modifier(MixModifierType.MAX_CONSECUTIVE_ARTIST, "max" to "1"),
                modifier(MixModifierType.MAX_CONSECUTIVE_GENRE, "max" to "2")
            )
        ),
        Mix(
            id = PRESET_PREFIX + "radio",
            name = "Radio",
            nameRes = R.string.mix_preset_radio,
            descriptionRes = R.string.mix_preset_radio_desc,
            sources = listOf(
                source(MixSourceType.SAME_GENRE, 40f),
                source(MixSourceType.SAME_ARTIST, 30f),
                source(MixSourceType.SAME_ALBUM, 20f),
                source(MixSourceType.PURE_RANDOM, 10f)
            ),
            modifiers = listOf(
                modifier(MixModifierType.EXCLUDE_DISLIKED),
                modifier(MixModifierType.MAX_CONSECUTIVE_ARTIST, "max" to "2")
            )
        )
    )

    fun all(): List<Mix> = presets

    fun find(id: String): Mix? = presets.firstOrNull { it.id == id }

    fun default(): Mix = find(DEFAULT_PRESET_ID) ?: presets.last()

    /** The selected preset, the selected custom mix, or the default preset. */
    fun resolve(selectedId: String, customMixes: List<Mix>): Mix =
        find(selectedId) ?: customMixes.firstOrNull { it.id == selectedId } ?: default()

    /** Copies a preset into an editable custom mix with a fresh [id] and [name]. */
    fun cloneAsCustom(preset: Mix, id: String, name: String): Mix = preset.copy(
        id = id,
        name = name,
        nameRes = null,
        descriptionRes = null
    )
}
