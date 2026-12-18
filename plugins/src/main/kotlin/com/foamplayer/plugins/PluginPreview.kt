package com.foamplayer.plugins

import java.io.File

/**
 * A plugin package that has been validated and unpacked, but not installed
 * yet. The add flow shows it in a preview sheet; [PluginStore.install] then
 * moves it into place.
 */
data class PluginPreview(
    val manifest: PluginManifest,
    val namespace: String,
    val source: PluginSource,
    val stagedDirectory: File?,
    val fingerprint: String,
    val warnings: List<String> = emptyList(),
    val fileCount: Int = 0,
    /** Release asset stamp for GitHub installs; compared to detect updates. */
    val releaseStamp: String? = null,
    /** True when [namespace] already holds a plugin, so installing replaces it. */
    val isUpdate: Boolean = false
) {
    val id: String get() = manifest.id
    val kind: PluginKind get() = manifest.kind
}
