package com.foamplayer.plugins

import android.content.Context
import android.graphics.Typeface
import java.io.File

/** One loadable face of a font plugin. */
data class PluginFontFace(
    val file: File,
    val weight: Int,
    val italic: Boolean
)

/** The faces that actually load, plus human-readable problems to surface. */
data class PluginFontResolution(
    val faces: List<PluginFontFace>,
    val warnings: List<String>
) {
    val isValid: Boolean get() = faces.any { it.weight == 400 && !it.italic }
}

/**
 * Resolves a font plugin's manifest entries to loadable files. Optional
 * weights that fail to load are skipped and flagged; a broken regular face
 * makes the plugin unusable (the caller falls back to the system font).
 */
object PluginFonts {
    private val StyleKeys = mapOf(
        "regular" to (400 to false),
        "bold" to (700 to false),
        "italic" to (400 to true),
        "boldItalic" to (700 to true)
    )

    fun resolve(context: Context, plugin: InstalledPlugin): PluginFontResolution {
        if (plugin.kind != PluginKind.FONT) {
            return PluginFontResolution(emptyList(), listOf("Not a font plugin"))
        }
        val warnings = mutableListOf<String>()
        val faces = mutableListOf<PluginFontFace>()
        resolveFaces(plugin.manifest.fontAssets, context, plugin, faces, warnings)

        plugin.manifest.weights.forEach { (weightText, path) ->
            val weight = weightText.toIntOrNull()?.coerceIn(1, 1000) ?: return@forEach
            if (!PluginPaths.isFont(path)) {
                warnings += "Weight $weightText is not a .ttf or .otf file"
                return@forEach
            }
            addFace(context, plugin, path, weight, italic = false, faces, warnings)
        }

        val distinct = faces.distinctBy { it.weight to it.italic }
        if (distinct.none { it.weight == 400 && !it.italic }) {
            warnings += "The regular font file could not be loaded"
        }
        return PluginFontResolution(distinct, warnings)
    }

    /** The font names a font bundle selects between, in manifest order. */
    fun bundleNames(plugin: InstalledPlugin): List<String> =
        plugin.kind.takeIf { it == PluginKind.FONT_BUNDLE }
            ?.let { plugin.manifest.bundles.keys.toList() }
            ?: emptyList()

    /**
     * Resolves one font of a font bundle to loadable files. The broken-
     * regular handling matches [resolve]: optional weights that fail to load
     * are skipped and flagged; a broken regular face makes the font unusable.
     */
    fun resolveFont(
        context: Context,
        plugin: InstalledPlugin,
        fontName: String
    ): PluginFontResolution {
        if (plugin.kind != PluginKind.FONT_BUNDLE) {
            return PluginFontResolution(emptyList(), listOf("Not a font bundle"))
        }
        val fontFaces = plugin.manifest.bundles[fontName]
            ?: return PluginFontResolution(emptyList(), listOf("Unknown font '$fontName'"))
        val warnings = mutableListOf<String>()
        val faces = mutableListOf<PluginFontFace>()
        resolveFaces(fontFaces, context, plugin, faces, warnings)

        val distinct = faces.distinctBy { it.weight to it.italic }
        if (distinct.none { it.weight == 400 && !it.italic }) {
            warnings += "The regular font file could not be loaded"
        }
        return PluginFontResolution(distinct, warnings)
    }

    /** The regular face, for callers that only need one typeface. */
    fun loadTypeface(context: Context, plugin: InstalledPlugin): Typeface? {
        val face = resolve(context, plugin).faces.firstOrNull { it.weight == 400 && !it.italic }
            ?: return null
        return runCatching { Typeface.createFromFile(face.file) }.getOrNull()
    }

    /** Resolves one font's style map: style keys first, then numeric weights. */
    private fun resolveFaces(
        fontAssets: Map<String, String>,
        context: Context,
        plugin: InstalledPlugin,
        faces: MutableList<PluginFontFace>,
        warnings: MutableList<String>
    ) {
        StyleKeys.forEach { (key, spec) ->
            val path = fontAssets[key] ?: return@forEach
            if (!PluginPaths.isFont(path)) {
                warnings += "'$key' is not a .ttf or .otf file"
                return@forEach
            }
            addFace(context, plugin, path, spec.first, spec.second, faces, warnings)
        }

        fontAssets.forEach { (key, path) ->
            val weight = key.toIntOrNull()?.coerceIn(1, 1000) ?: return@forEach
            if (!PluginPaths.isFont(path)) {
                warnings += "Weight $key is not a .ttf or .otf file"
                return@forEach
            }
            addFace(context, plugin, path, weight, italic = false, faces, warnings)
        }
    }

    private fun addFace(
        context: Context,
        plugin: InstalledPlugin,
        path: String,
        weight: Int,
        italic: Boolean,
        faces: MutableList<PluginFontFace>,
        warnings: MutableList<String>
    ) {
        val file = PluginAssets.materialize(context, plugin, path)
        if (file == null || !file.isFile || file.length() == 0L) {
            warnings += "Missing font file: $path"
            return
        }
        val loads = runCatching { Typeface.createFromFile(file) }.getOrNull() != null
        if (!loads) {
            warnings += "Unreadable font file: $path"
            return
        }
        faces += PluginFontFace(file, weight, italic)
    }
}
