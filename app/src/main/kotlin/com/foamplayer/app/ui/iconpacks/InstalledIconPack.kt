package com.foamplayer.app.ui.iconpacks

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.foamplayer.app.data.settings.FoamIconStyle
import com.foamplayer.app.ui.theme.FoamIconRole
import com.foamplayer.plugins.InstalledPlugin
import com.foamplayer.plugins.PluginIconLoader

/**
 * An installed icon plugin adapted to [FoamIconPack]. Role icons are parsed
 * from the plugin's SVG/XML assets; unknown roles and raster assets simply
 * keep the default icon for that role.
 */
class InstalledIconPack(
    private val plugin: InstalledPlugin,
    private val vectors: Map<FoamIconStyle, Map<FoamIconRole, ImageVector>>
) : FoamIconPack {
    override val id: String = plugin.namespace
    override val label: String = plugin.manifest.name
    override val previewRes: Int? = null
    override val variants: List<FoamIconStyle> = plugin.manifest.icons.keys
        .mapNotNull(::styleForVariant)
        .distinct()
        .ifEmpty { listOf(FoamIconStyle.FLAT) }

    override fun vectorFor(style: FoamIconStyle, role: FoamIconRole): ImageVector? =
        vectors[style]?.get(role)

    /** How many of the app's roles this pack draws in [style]. */
    fun coverage(style: FoamIconStyle): Int = vectors[style]?.size ?: 0

    companion object {
        fun styleForVariant(name: String): FoamIconStyle? = when (name.lowercase()) {
            "solid" -> FoamIconStyle.SOLID
            "outline" -> FoamIconStyle.OUTLINE
            "flat" -> FoamIconStyle.FLAT
            else -> FoamIconStyle.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
        }

        fun roleFor(name: String): FoamIconRole? {
            val normalized = name.replace("_", "").replace("-", "").replace(" ", "")
            return FoamIconRole.entries.firstOrNull {
                it.name.replace("_", "").equals(normalized, ignoreCase = true)
            }
        }
    }
}

/** Parses every declared icon of [plugin]; the result is remembered per install. */
@Composable
fun rememberInstalledIconPack(plugin: InstalledPlugin): FoamIconPack {
    val context = LocalContext.current
    return remember(plugin.namespace, plugin.fingerprint, context) {
        val vectors = buildMap<FoamIconStyle, MutableMap<FoamIconRole, ImageVector>> {
            plugin.manifest.icons.forEach { (variant, roles) ->
                val style = InstalledIconPack.styleForVariant(variant) ?: return@forEach
                val styleMap = getOrPut(style) { mutableMapOf() }
                roles.forEach { (roleName, path) ->
                    val role = InstalledIconPack.roleFor(roleName) ?: return@forEach
                    PluginIconLoader.load(context, plugin, path)?.let { styleMap[role] = it }
                }
            }
        }
        InstalledIconPack(plugin, vectors)
    }
}

/**
 * Adapters for every enabled installed icon plugin, in manager order. Disabled
 * plugins are unavailable: their pack disappears from every picker and the
 * theme falls back to the bundled registry.
 */
@Composable
fun rememberInstalledIconPacks(plugins: List<InstalledPlugin>): List<FoamIconPack> {
    val iconPlugins = plugins.filter {
        it.kind == com.foamplayer.plugins.PluginKind.ICONS && it.enabled
    }
    return iconPlugins.map { rememberInstalledIconPack(it) }
}
