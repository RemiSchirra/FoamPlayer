package com.foamplayer.plugins

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * One displayable image loaded from a plugin package: a raster asset decoded
 * into a bitmap, or a vector source (svg / vector xml) parsed into an
 * [ImageVector] by [PluginIconLoader].
 */
sealed interface PluginImage {
    data class Raster(val bitmap: ImageBitmap) : PluginImage
    data class Vector(val vector: ImageVector) : PluginImage
}

/**
 * Loads a plugin asset as a displayable image. Raster assets (png, jpg, webp)
 * are decoded with BitmapFactory, downsampled so large showcase images stay
 * cheap; svg and vector-xml assets go through [PluginIconLoader]. All methods
 * may block on IO, so call them off the main thread.
 */
object PluginImageLoader {
    /** Longest side a decoded bitmap keeps at full resolution. */
    private const val MAX_DECODED_PX = 1024

    fun load(context: Context, plugin: InstalledPlugin, relativePath: String): PluginImage? {
        val path = PluginPaths.normalize(relativePath) ?: return null
        return when (path.substringAfterLast('.', "").lowercase()) {
            "png", "jpg", "jpeg", "webp" ->
                PluginAssets.readBytes(context, plugin, path)
                    ?.let(::decode)
                    ?.let(PluginImage::Raster)
            "svg", "xml" -> PluginIconLoader.load(context, plugin, path)?.let(PluginImage::Vector)
            else -> null
        }
    }

    private fun decode(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    private fun sampleSizeFor(width: Int, height: Int): Int {
        var sample = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= MAX_DECODED_PX) {
            sample *= 2
            longest /= 2
        }
        return sample
    }
}
