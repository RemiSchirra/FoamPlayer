package com.foamplayer.plugins

import android.content.Context

/**
 * Plugins that ship inside the APK. They are never written to the plugin
 * folder and cannot be removed; their assets resolve from `assets/`.
 */
class BuiltinPlugins(private val context: Context) {
    /** Every built-in plugin, parsed once from the APK assets. */
    val all: List<InstalledPlugin> by lazy { loadAll() }

    val ids: Set<String> get() = all.map { it.manifest.id }.toSet()

    fun byNamespace(namespace: String): InstalledPlugin? =
        all.firstOrNull { it.namespace == namespace }

    private fun loadAll(): List<InstalledPlugin> = BuiltinFolders.mapNotNull { folder ->
        runCatching {
            val raw = context.assets.open("$folder/manifest.json").use { it.readBytes() }
            val manifest = PluginParser.parse(raw)
            InstalledPlugin(
                manifest = manifest,
                namespace = "builtin.${manifest.id}",
                source = PluginSource(PluginSourceType.BUILTIN),
                installedAt = 0L,
                fingerprint = PluginZip.sha256(raw),
                assetPrefix = "$folder/",
                releaseStamp = null
            )
        }.getOrNull()
    }

    private companion object {
        /**
         * Asset folders, each containing a `manifest.json` and its assets.
         * Add a line here to ship another built-in plugin; the manifest is the
         * source of truth for its metadata.
         */
        val BuiltinFolders = listOf(
            "builtin/font-bundle",
            "builtin/icons-coolicons",
            "builtin/navbar-frosted",
            "builtin/navbar-glass"
        )
    }
}
