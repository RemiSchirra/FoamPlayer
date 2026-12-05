package com.foamplayer.app.data.mix

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** JSON (de)serialization of the custom mixes for the DataStore and backups. */
object MixCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val serializer = ListSerializer(Mix.serializer())

    fun decode(stored: String?): List<Mix> {
        if (stored.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(serializer, stored) }
            .getOrDefault(emptyList())
            .let(MixSanitizer::sanitizeMixes)
    }

    fun encode(mixes: List<Mix>): String {
        val sanitized = MixSanitizer.sanitizeMixes(mixes)
        return if (sanitized.isEmpty()) "" else json.encodeToString(serializer, sanitized)
    }
}

/** Defensive validation shared by the DataStore and backup paths. */
object MixSanitizer {

    private const val MAX_SOURCES = 50
    private const val MAX_MODIFIERS = 50

    fun sanitizeMixes(mixes: List<Mix>): List<Mix> = mixes
        .asSequence()
        .filter { it.id.isNotBlank() && !it.isPreset }
        .distinctBy { it.id }
        .map { mix ->
            mix.copy(
                name = mix.name.trim(),
                sources = mix.sources
                    .filter { it.type.isNotBlank() }
                    .take(MAX_SOURCES)
                    .map { source ->
                        source.copy(
                            weight = if (source.weight.isFinite()) {
                                source.weight.coerceIn(0f, 100f)
                            } else {
                                MixSourceConfig(type = source.type).weight
                            }
                        )
                    },
                modifiers = mix.modifiers
                    .filter { it.type.isNotBlank() }
                    .take(MAX_MODIFIERS)
            )
        }
        .toList()

    /** Falls back to the default preset when [selectedId] names nothing selectable. */
    fun sanitizeSelected(selectedId: String, customMixes: List<Mix>): String =
        selectedId.takeIf { id ->
            MixPresets.find(id) != null || customMixes.any { it.id == id }
        } ?: MixPresets.DEFAULT_PRESET_ID
}
