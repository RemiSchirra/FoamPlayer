package com.foamplayer.plugins

/** One option of a `select` parameter. */
data class PluginSettingOption(
    val value: String,
    val label: String,
    val description: String? = null
)

/** The control types a plugin may declare in its `settings` array. */
enum class PluginSettingType(val wire: String) {
    TOGGLE("toggle"),
    SELECT("select"),
    RANGE("range"),
    TEXT("text"),
    COLOR("color"),
    UNKNOWN("");

    companion object {
        fun fromWire(value: String?): PluginSettingType =
            entries.firstOrNull { it.wire == value } ?: UNKNOWN
    }
}

/**
 * A user-facing parameter owned by the plugin. Values are stored per plugin,
 * never in the app's own settings.
 */
data class PluginSetting(
    val key: String,
    val label: String,
    val type: PluginSettingType,
    val defaultValue: String? = null,
    val options: List<PluginSettingOption> = emptyList(),
    val description: String? = null,
    val min: Float? = null,
    val max: Float? = null,
    val step: Float? = null
)

/**
 * The parsed, validated `manifest.json` of a look plugin. Unknown fields are
 * intentionally ignored so a newer plugin still opens on an older app.
 */
data class PluginManifest(
    val apiVersion: Int,
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val icon: String? = null,
    val banner: String? = null,
    /** Optional showcase images, shown under the plugin page's description. */
    val gallery: List<String> = emptyList(),
    /** Relative path of a navbar plugin's AGSL shader asset. */
    val shader: String? = null,
    /** Relative path of a navbar plugin's AGSL bubble shader asset, or null to reuse [shader]. */
    val bubbleShader: String? = null,
    val kind: PluginKind = PluginKind.UNKNOWN,
    val settings: List<PluginSetting> = emptyList(),
    /** Variant wire name -> icon role name -> relative asset path. */
    val icons: Map<String, Map<String, String>> = emptyMap(),
    /** `regular`, `bold`, `italic`, `boldItalic`. */
    val fontAssets: Map<String, String> = emptyMap(),
    /** Numeric weight (for example `"300"`) -> relative asset path. */
    val weights: Map<String, String> = emptyMap(),
    /**
     * Font bundle plugin only: font name -> style key (the keys of
     * [fontAssets] plus numeric weights) -> relative asset path. Each font of
     * the bundle is selected independently by name.
     */
    val bundles: Map<String, Map<String, String>> = emptyMap(),
    val license: String? = null,
    val licenseUrl: String? = null,
    /** The raw manifest object, kept for fingerprinting and display. */
    val raw: String
) {
    val variantNames: List<String> get() = icons.keys.toList()

    /** Every relative asset path referenced by this manifest. */
    fun referencedAssets(): Set<String> = buildSet {
        icon?.let(::add)
        banner?.let(::add)
        gallery.forEach(::add)
        shader?.let(::add)
        bubbleShader?.let(::add)
        icons.values.forEach { it.values.forEach(::add) }
        fontAssets.values.forEach(::add)
        weights.values.forEach(::add)
        bundles.values.forEach { it.values.forEach(::add) }
    }

    /** The parameter values a fresh install starts with. */
    fun defaultParameters(): Map<String, String> =
        settings.mapNotNull { setting -> setting.defaultValue?.let { setting.key to it } }.toMap()

    /** Stored values merged over the manifest defaults. */
    fun parametersWithDefaults(stored: Map<String, String>): Map<String, String> =
        defaultParameters() + stored
}
