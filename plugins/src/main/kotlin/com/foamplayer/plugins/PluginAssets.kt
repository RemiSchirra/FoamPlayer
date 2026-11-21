package com.foamplayer.plugins

import android.content.Context
import java.io.File
import java.io.InputStream

/**
 * Reads a plugin asset by its manifest-relative path. Installed plugins read
 * from their folder; built-in plugins read from the APK assets. Paths are
 * re-normalized so a manifest can never escape its plugin folder.
 */
object PluginAssets {
    fun openStream(context: Context, plugin: InstalledPlugin, relativePath: String): InputStream? {
        val normalized = PluginPaths.normalize(relativePath) ?: return null
        val root = plugin.assetRoot
        if (root != null) {
            val file = File(root, normalized).canonicalFile
            val rootPath = root.canonicalPath + File.separator
            if (!file.path.startsWith(rootPath) || !file.isFile) return null
            return file.inputStream()
        }
        val prefix = plugin.assetPrefix ?: return null
        return runCatching { context.assets.open(prefix + normalized) }.getOrNull()
    }

    fun readBytes(context: Context, plugin: InstalledPlugin, relativePath: String): ByteArray? =
        openStream(context, plugin, relativePath)?.use { it.readBytes() }

    /** Resolves an asset to a real file, extracting built-in assets to the cache. */
    fun materialize(context: Context, plugin: InstalledPlugin, relativePath: String): File? {
        val normalized = PluginPaths.normalize(relativePath) ?: return null
        val root = plugin.assetRoot
        if (root != null) {
            val file = File(root, normalized).canonicalFile
            val rootPath = root.canonicalPath + File.separator
            return file.takeIf { it.path.startsWith(rootPath) && it.isFile }
        }
        val prefix = plugin.assetPrefix ?: return null
        val target = File(
            File(context.cacheDir, "plugin-assets"),
            plugin.namespace.replace('/', '_') + "/" + normalized
        )
        if (target.isFile && target.length() > 0) return target
        target.parentFile?.mkdirs()
        val stream = runCatching { context.assets.open(prefix + normalized) }.getOrNull() ?: return null
        stream.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
        return target
    }
}
