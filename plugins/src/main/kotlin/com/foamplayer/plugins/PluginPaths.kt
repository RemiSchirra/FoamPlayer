package com.foamplayer.plugins

/**
 * Path handling for plugin assets. Paths are relative, case-sensitive and
 * cannot escape the plugin folder: `..` segments are dropped rather than
 * resolved.
 */
object PluginPaths {
    val AllowedExtensions = setOf("svg", "xml", "png", "jpg", "jpeg", "webp", "ttf", "otf", "agsl")

    /** Normalizes a manifest path; returns null when nothing usable remains. */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains('\u0000')) return null
        val segments = trimmed
            .replace('\\', '/')
            .split('/')
            .filter { it.isNotEmpty() && it != "." && it != ".." }
        if (segments.isEmpty()) return null
        return segments.joinToString("/")
    }

    /** True when [path] ends in an extension the app is allowed to unpack. */
    fun hasAllowedExtension(path: String): Boolean {
        val name = path.substringAfterLast('/')
        val extension = name.substringAfterLast('.', "").lowercase()
        return extension in AllowedExtensions
    }

    /** True when the path looks like a font file. */
    fun isFont(path: String): Boolean {
        val extension = path.substringAfterLast('.', "").lowercase()
        return extension == "ttf" || extension == "otf"
    }
}
