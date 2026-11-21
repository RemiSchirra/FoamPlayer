package com.foamplayer.plugins

import java.io.File

/** An update advertised by a link or GitHub plugin. */
data class PluginUpdate(
    val version: String? = null,
    val downloadUrl: String,
    val stamp: String
)

/**
 * One plugin that is available to the app. Built-in plugins have no
 * [assetRoot] and resolve their assets from the APK through [assetPrefix].
 */
data class InstalledPlugin(
    val manifest: PluginManifest,
    val namespace: String,
    val source: PluginSource,
    val installedAt: Long,
    val fingerprint: String,
    val parameters: Map<String, String> = emptyMap(),
    val assetRoot: File? = null,
    val assetPrefix: String? = null,
    val update: PluginUpdate? = null,
    /** Release asset stamp recorded at install time (GitHub only). */
    val releaseStamp: String? = null,
    /** False when the user turned the plugin off: unavailable in its settings screen. */
    val enabled: Boolean = true
) {
    val id: String get() = manifest.id
    val kind: PluginKind get() = manifest.kind
    val isBuiltIn: Boolean
        get() = source.type == PluginSourceType.BUILTIN

    /** The effective parameter values: author defaults overlaid with the user's tuning. */
    val effectiveParameters: Map<String, String>
        get() = manifest.parametersWithDefaults(parameters)

    /** The variant declared first by an icon pack, if any. */
    val defaultVariant: String? get() = manifest.icons.keys.firstOrNull()
}
