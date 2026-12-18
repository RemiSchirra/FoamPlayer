package com.foamplayer.app.ui.components

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.foamplayer.app.ui.theme.FoamDimens
import com.foamplayer.app.ui.theme.FoamTheme
import com.foamplayer.plugins.InstalledPlugin
import com.foamplayer.plugins.PluginImage
import com.foamplayer.plugins.PluginImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Process-wide cache of decoded plugin images, keyed by plugin version and
 * asset path. A hit lets [rememberPluginImage] return the image on the very
 * first composition, so screens opened after the list (which already loaded
 * the icon) never flash the fallback while an async load is in flight.
 */
private object PluginImageCache {
    private val cache = LruCache<String, PluginImage>(48)

    fun key(plugin: InstalledPlugin, relativePath: String) =
        "${plugin.namespace}|${plugin.fingerprint}|$relativePath"

    fun get(key: String): PluginImage? = cache.get(key)

    fun put(key: String, image: PluginImage) {
        cache.put(key, image)
    }
}

/**
 * Loads a plugin asset image off the main thread and remembers it for the
 * plugin's current version. Returns null while loading and when the plugin
 * declares no image or a broken one — the caller owns the fallback chain
 * (banner, then icon, then the kind's own mark, then the first letter).
 */
@Composable
fun rememberPluginImage(
    plugin: InstalledPlugin,
    relativePath: String?,
): PluginImage? {
    if (relativePath == null) return null
    val cacheKey = PluginImageCache.key(plugin, relativePath)
    var image by remember(cacheKey) {
        mutableStateOf(PluginImageCache.get(cacheKey))
    }
    val context = LocalContext.current
    LaunchedEffect(context, cacheKey) {
        if (image != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            PluginImageLoader.load(context, plugin, relativePath)
        }
        if (loaded != null) PluginImageCache.put(cacheKey, loaded)
        image = loaded
    }
    return image
}

/**
 * Renders a plugin image into the slot described by [modifier]: rasters fill
 * and crop, vectors are tinted like every other icon the app draws. Callers
 * clip to their own shape.
 */
@Composable
fun PluginImageContent(
    image: PluginImage,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    tint: Color = FoamTheme.colors.textPrimary
) {
    when (image) {
        is PluginImage.Raster -> Image(
            bitmap = image.bitmap,
            contentDescription = null,
            contentScale = contentScale,
            modifier = modifier
        )
        is PluginImage.Vector -> Icon(
            imageVector = image.vector,
            contentDescription = null,
            tint = tint,
            modifier = modifier
        )
    }
}

/**
 * The plugin's declared image inside the tinted mark box its fallback marks
 * draw into: rasters fill and crop the box, vectors sit centered at the
 * standard icon size so icons like an icon pack's play mark keep padding
 * inside the box instead of touching its edges.
 */
@Composable
fun PluginImageAvatar(
    image: PluginImage,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(FoamDimens.buttonRounding))
            .background(FoamTheme.tintedSurfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        PluginImageContent(
            image = image,
            modifier = if (image is PluginImage.Vector) {
                Modifier.size(FoamDimens.iconMedium)
            } else {
                Modifier.fillMaxSize()
            }
        )
    }
}

/** The letter fallback used when a plugin declares no image asset. */
@Composable
fun PluginLetterAvatar(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(FoamDimens.buttonRounding))
            .background(FoamTheme.tintedSurfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text = text, style = FoamTheme.typography.titleMedium)
    }
}

/** Standard avatar slot size for a plugin image in a list row. */
val PluginImageSlot = 40.dp