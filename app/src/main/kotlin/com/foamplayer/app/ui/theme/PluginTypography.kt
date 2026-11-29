package com.foamplayer.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.foamplayer.plugins.InstalledPlugin
import com.foamplayer.plugins.PluginFonts

/**
 * Builds a Compose [FontFamily] from a font plugin's validated faces. Returns
 * null when the plugin has no loadable regular face, in which case the system
 * font stays in use.
 */
@Composable
fun rememberPluginFontFamily(plugin: InstalledPlugin?): FontFamily? {
    val context = LocalContext.current
    return remember(plugin?.namespace, plugin?.fingerprint, context) {
        if (plugin == null) return@remember null
        val resolution = PluginFonts.resolve(context, plugin)
        if (resolution.faces.isEmpty()) return@remember null
        FontFamily(
            resolution.faces.map { face ->
                Font(
                    file = face.file,
                    weight = FontWeight(face.weight),
                    style = if (face.italic) FontStyle.Italic else FontStyle.Normal
                )
            }
        )
    }
}

/**
 * Builds a Compose [FontFamily] from one font of a font bundle by name.
 * Returns null when the font has no loadable regular face, in which case the
 * system font stays in use.
 */
@Composable
fun rememberBundleFontFamily(plugin: InstalledPlugin?, fontName: String?): FontFamily? {
    val context = LocalContext.current
    return remember(plugin?.namespace, plugin?.fingerprint, fontName, context) {
        if (plugin == null || fontName == null) return@remember null
        val resolution = PluginFonts.resolveFont(context, plugin, fontName)
        if (resolution.faces.isEmpty()) return@remember null
        FontFamily(
            resolution.faces.map { face ->
                Font(
                    file = face.file,
                    weight = FontWeight(face.weight),
                    style = if (face.italic) FontStyle.Italic else FontStyle.Normal
                )
            }
        )
    }
}