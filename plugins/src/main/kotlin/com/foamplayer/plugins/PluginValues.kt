package com.foamplayer.plugins

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Parse + clamp helpers for values a plugin is allowed to write. Every typo
 * can only produce a valid value or be ignored; none of these functions throw.
 */
object PluginValues {
    fun int(raw: String?, min: Int, max: Int, default: Int): Int =
        raw?.trim()?.toIntOrNull()?.coerceIn(min, max) ?: default

    fun float(raw: String?, min: Float, max: Float, default: Float): Float =
        raw?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(min, max) ?: default

    /**
     * [raw] snapped onto the step grid of [min]..[max], returned as the wire
     * string the plugin stores. A missing or invalid [step] (non-finite, <= 0)
     * snaps to [defaultStep]. Float drift from the grid arithmetic is rounded
     * away ("0.30000001" -> "0.3") and integral values drop the trailing ".0"
     * ("14", not "14.0"), so the stored value matches the manifest style.
     */
    fun snappedStep(
        raw: Float,
        min: Float,
        max: Float,
        step: Float?,
        defaultStep: Float = 1f
    ): String {
        val grid = step?.takeIf { it.isFinite() && it > 0f } ?: defaultStep
        val hi = if (max >= min) max else min
        val clamped = if (raw.isFinite()) raw.coerceIn(min, hi) else min
        val index = ((clamped - min) / grid).roundToInt().coerceAtLeast(0)
        return (min + index * grid).coerceIn(min, hi).stepWire()
    }

    /** Wire number for a grid-snapped value: integral values lose the trailing
     *  ".0" and decimal tails lose float drift ("0.30000001" -> "0.3"). */
    private fun Float.stepWire(): String {
        val cleaned = if (abs(this) < 100_000f) {
            (this * 10_000f).roundToInt().toFloat() / 10_000f
        } else {
            this
        }
        return if (cleaned % 1f == 0f) cleaned.roundToInt().toString() else cleaned.toString()
    }

    fun bool(raw: String?, default: Boolean): Boolean =
        when (raw?.trim()?.lowercase()) {
            "true", "1", "yes", "on" -> true
            "false", "0", "no", "off" -> false
            else -> default
        }

    fun <T> oneOf(raw: String?, values: Collection<T>, default: T, wire: (T) -> String): T =
        values.firstOrNull { wire(it).equals(raw?.trim(), ignoreCase = true) } ?: default

    fun color(raw: String?, default: Int): Int {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return default
        val hex = text.removePrefix("#")
        return when (hex.length) {
            3 -> runCatching {
                val r = hex[0].digitToInt(16) * 17
                val g = hex[1].digitToInt(16) * 17
                val b = hex[2].digitToInt(16) * 17
                0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
            }.getOrDefault(default)
            6 -> runCatching { (0xFF000000L or hex.toLong(16)).toInt() }.getOrDefault(default)
            8 -> runCatching { hex.toLong(16).toInt() }.getOrDefault(default)
            else -> default
        }
    }
}

/**
 * The only secondary settings a plugin may adjust while it is selected.
 * Values are kept as strings so the app can map them onto its own enums and
 * sanitize them in one place.
 */
data class PluginSecondaryValues(
    val iconVariant: String? = null,
    val iconTint: Boolean? = null,
    val iconSize: Int? = null,
    val iconStroke: Float? = null,
    val iconCorner: String? = null,
    val fontScale: Float? = null,
    val fontWeight: String? = null
) {
    companion object {
        val AllowedKeys = setOf(
            "iconVariant", "iconTint", "iconSize", "iconStroke", "iconCorner",
            "fontScale", "fontWeight"
        )

        fun fromParameters(parameters: Map<String, String>): PluginSecondaryValues =
            PluginSecondaryValues(
                iconVariant = parameters["iconVariant"]?.trim()?.takeIf { it.isNotEmpty() },
                iconTint = parameters["iconTint"]?.let { PluginValues.bool(it, true) },
                iconSize = parameters["iconSize"]?.let { PluginValues.int(it, 16, 40, 24) },
                iconStroke = parameters["iconStroke"]?.let { PluginValues.float(it, 0.5f, 4f, 1.5f) },
                iconCorner = parameters["iconCorner"]?.trim()?.takeIf { it.isNotEmpty() },
                fontScale = parameters["fontScale"]?.let { PluginValues.float(it, 0.85f, 1.15f, 1f) },
                fontWeight = parameters["fontWeight"]?.trim()?.takeIf { it.isNotEmpty() }
            )
    }
}
