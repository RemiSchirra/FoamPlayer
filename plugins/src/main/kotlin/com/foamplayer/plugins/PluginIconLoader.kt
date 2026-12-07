package com.foamplayer.plugins

import android.content.Context
import android.util.Xml
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import java.io.ByteArrayInputStream
import org.xmlpull.v1.XmlPullParser

/**
 * Turns plugin icon assets into Compose [ImageVector]s.
 *
 * Role icons are usually SVGs. The parser covers the subset icon packs use:
 * `path` elements (plus circles, rectangles, lines and polygons), viewBox,
 * fill/stroke flags, opacities and fill rules. Paint attributes inherit the
 * SVG way: a path without its own `fill`/`stroke` falls back to the enclosing
 * `<svg>`/`<g>` elements, so stroke-only outline icons (`<svg fill="none">`
 * with stroked paths) parse as outlines instead of filled shapes. Colors are
 * discarded because the app tints icons itself, but fill/stroke opacities are
 * kept so shapes like translucent badges still read correctly under the tint.
 * Raster role icons are not representable as an ImageVector and fall back to
 * the default pack; they still work as plugin banners/previews.
 */
object PluginIconLoader {
    fun load(context: Context, plugin: InstalledPlugin, relativePath: String): ImageVector? {
        val path = PluginPaths.normalize(relativePath) ?: return null
        return when (path.substringAfterLast('.', "").lowercase()) {
            "svg" -> PluginAssets.readBytes(context, plugin, path)?.let(::parseSvg)
            "xml" -> PluginAssets.readBytes(context, plugin, path)?.let(::parseVectorXml)
            else -> null
        }
    }

    private fun parseSvg(bytes: ByteArray): ImageVector? = rebuildSvg(bytes)

    /** Second pass so a late `viewBox` (usually on the root tag) is applied. */
    private fun rebuildSvg(bytes: ByteArray): ImageVector? {
        val parser = newParser(bytes) ?: return null
        var viewportWidth = 24f
        var viewportHeight = 24f
        var defaultWidth = 24f
        var defaultHeight = 24f
        val paths = mutableListOf<SvgPath>()
        var inherited = InheritedPaint()
        val paintStack = mutableListOf<InheritedPaint>()
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                        "svg" -> {
                            val viewBox = parser.getAttributeValue(null, "viewBox")
                                ?: parser.getAttributeValue(null, "viewbox")
                            if (viewBox != null) {
                                val parts = viewBox.split(' ', ',')
                                    .mapNotNull { it.trim().toFloatOrNull() }
                                if (parts.size == 4 && parts[2] > 0f && parts[3] > 0f) {
                                    viewportWidth = parts[2]
                                    viewportHeight = parts[3]
                                }
                            }
                            defaultWidth = length(parser.getAttributeValue(null, "width")) ?: viewportWidth
                            defaultHeight = length(parser.getAttributeValue(null, "height")) ?: viewportHeight
                            inherited = readPaintState(parser)
                        }
                        "g" -> {
                            paintStack += inherited
                            inherited = inherited.overlay(readPaintState(parser))
                        }
                        "path" -> parser.getAttributeValue(null, "d")?.let {
                            paths += svgPath(parser, it, inherited)
                        }
                        "circle" -> {
                            val cx = number(parser.getAttributeValue(null, "cx")) ?: continue
                            val cy = number(parser.getAttributeValue(null, "cy")) ?: continue
                            val r = number(parser.getAttributeValue(null, "r")) ?: continue
                            paths += svgPath(
                                parser,
                                "M${cx - r},$cy a$r,$r 0 1,0 ${r * 2},0 a$r,$r 0 1,0 ${-r * 2},0",
                                inherited
                            )
                        }
                        "rect" -> {
                            val x = number(parser.getAttributeValue(null, "x")) ?: 0f
                            val y = number(parser.getAttributeValue(null, "y")) ?: 0f
                            val w = number(parser.getAttributeValue(null, "width")) ?: continue
                            val h = number(parser.getAttributeValue(null, "height")) ?: continue
                            paths += svgPath(parser, "M$x,$y h$w v$h h${-w} z", inherited)
                        }
                        "line" -> {
                            val x1 = number(parser.getAttributeValue(null, "x1")) ?: 0f
                            val y1 = number(parser.getAttributeValue(null, "y1")) ?: 0f
                            val x2 = number(parser.getAttributeValue(null, "x2")) ?: 0f
                            val y2 = number(parser.getAttributeValue(null, "y2")) ?: 0f
                            paths += svgPath(parser, "M$x1,$y1 L$x2,$y2", inherited)
                        }
                        "polygon", "polyline" -> {
                            val points = parser.getAttributeValue(null, "points") ?: continue
                            val closed = parser.name.equals("polygon", ignoreCase = true)
                            paths += svgPath(parser, "M$points" + if (closed) " z" else "", inherited)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.lowercase() == "g") {
                            inherited = paintStack.removeLastOrNull() ?: InheritedPaint()
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Throwable) {
            return null
        }
        if (paths.isEmpty()) return null
        val builder = ImageVector.Builder(
            name = "PluginIcon",
            defaultWidth = defaultWidth.dp,
            defaultHeight = defaultHeight.dp,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight
        )
        paths.forEach { path -> path.addTo(builder) }
        return runCatching { builder.build() }.getOrNull()
    }

    private fun parseVectorXml(bytes: ByteArray): ImageVector? {
        val parser = newParser(bytes) ?: return null
        var viewportWidth = 24f
        var viewportHeight = 24f
        var defaultWidth = 24f
        var defaultHeight = 24f
        val paths = mutableListOf<SvgPath>()
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name.lowercase()) {
                        "vector" -> {
                            viewportWidth = androidAttr(parser, "viewportWidth")?.toFloatOrNull()
                                ?: viewportWidth
                            viewportHeight = androidAttr(parser, "viewportHeight")?.toFloatOrNull()
                                ?: viewportHeight
                            defaultWidth = androidAttr(parser, "width")?.let(::length)
                                ?: viewportWidth
                            defaultHeight = androidAttr(parser, "height")?.let(::length)
                                ?: viewportHeight
                        }
                        "path" -> {
                            val data = androidAttr(parser, "pathData") ?: continue
                            val fill = androidAttr(parser, "fillColor")
                            val stroke = androidAttr(parser, "strokeColor")
                            val strokeWidth = androidAttr(parser, "strokeWidth")?.toFloatOrNull() ?: 1f
                            val evenOdd = androidAttr(parser, "fillType")
                                ?.contains("evenOdd", ignoreCase = true) == true
                            paths += SvgPath(
                                data = data,
                                fill = fill == null || !fill.equals("none", ignoreCase = true),
                                stroke = stroke != null && !stroke.equals("none", ignoreCase = true),
                                strokeWidth = strokeWidth,
                                evenOdd = evenOdd,
                                fillAlpha = androidAttr(parser, "fillAlpha")?.toFloatOrNull() ?: 1f,
                                strokeAlpha = androidAttr(parser, "strokeAlpha")?.toFloatOrNull() ?: 1f
                            )
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Throwable) {
            return null
        }
        if (paths.isEmpty()) return null
        val builder = ImageVector.Builder(
            name = "PluginIcon",
            defaultWidth = defaultWidth.dp,
            defaultHeight = defaultHeight.dp,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight
        )
        paths.forEach { it.addTo(builder) }
        return runCatching { builder.build() }.getOrNull()
    }

    /**
     * Fill/stroke state declared on an enclosing `<svg>`/`<g>` element.
     * SVG paint attributes inherit, so a path that omits `fill` — the usual
     * stroke-only outline icon: `<svg fill="none">` with stroked paths —
     * must not read as filled.
     */
    private data class InheritedPaint(
        val fill: String? = null,
        val stroke: String? = null,
        val strokeWidth: Float? = null,
        val fillRule: String? = null,
        val fillAlpha: Float? = null,
        val strokeAlpha: Float? = null
    ) {
        /** [overrides] wins per attribute; the rest keeps inheriting. */
        fun overlay(overrides: InheritedPaint): InheritedPaint = InheritedPaint(
            fill = overrides.fill ?: fill,
            stroke = overrides.stroke ?: stroke,
            strokeWidth = overrides.strokeWidth ?: strokeWidth,
            fillRule = overrides.fillRule ?: fillRule,
            fillAlpha = overrides.fillAlpha ?: fillAlpha,
            strokeAlpha = overrides.strokeAlpha ?: strokeAlpha
        )
    }

    private fun readPaintState(parser: XmlPullParser): InheritedPaint = InheritedPaint(
        fill = parser.getAttributeValue(null, "fill"),
        stroke = parser.getAttributeValue(null, "stroke"),
        strokeWidth = number(parser.getAttributeValue(null, "stroke-width")),
        fillRule = parser.getAttributeValue(null, "fill-rule"),
        fillAlpha = number(parser.getAttributeValue(null, "fill-opacity")),
        strokeAlpha = number(parser.getAttributeValue(null, "stroke-opacity"))
    )

    private fun svgPath(parser: XmlPullParser, data: String, inherited: InheritedPaint): SvgPath {
        val fill = parser.getAttributeValue(null, "fill") ?: inherited.fill
        val stroke = parser.getAttributeValue(null, "stroke") ?: inherited.stroke
        val strokeWidth = number(parser.getAttributeValue(null, "stroke-width"))
            ?: inherited.strokeWidth ?: 1f
        val fillRule = parser.getAttributeValue(null, "fill-rule") ?: inherited.fillRule
        val evenOdd = fillRule?.contains("evenodd", ignoreCase = true) == true
        return SvgPath(
            data = data,
            fill = fill == null || !fill.equals("none", ignoreCase = true),
            stroke = stroke != null && !stroke.equals("none", ignoreCase = true),
            strokeWidth = strokeWidth,
            evenOdd = evenOdd,
            fillAlpha = number(parser.getAttributeValue(null, "fill-opacity")) ?: inherited.fillAlpha ?: 1f,
            strokeAlpha = number(parser.getAttributeValue(null, "stroke-opacity")) ?: inherited.strokeAlpha ?: 1f
        )
    }

    private data class SvgPath(
        val data: String,
        val fill: Boolean,
        val stroke: Boolean,
        val strokeWidth: Float,
        val evenOdd: Boolean,
        val fillAlpha: Float = 1f,
        val strokeAlpha: Float = 1f
    ) {
        fun addTo(builder: ImageVector.Builder) {
            val nodes = runCatching {
                PathParser().parsePathString(data).toNodes()
            }.getOrNull() ?: return
            if (nodes.isEmpty()) return
            builder.addPath(
                pathData = nodes,
                pathFillType = if (evenOdd) {
                    androidx.compose.ui.graphics.PathFillType.EvenOdd
                } else {
                    androidx.compose.ui.graphics.PathFillType.NonZero
                },
                fill = if (fill) {
                    SolidColor(Color.Black.copy(alpha = fillAlpha.coerceIn(0f, 1f)))
                } else {
                    null
                },
                stroke = if (stroke) {
                    SolidColor(Color.Black.copy(alpha = strokeAlpha.coerceIn(0f, 1f)))
                } else {
                    null
                },
                strokeLineWidth = strokeWidth.coerceIn(0.1f, 24f),
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
    }

    private fun newParser(bytes: ByteArray): XmlPullParser? = runCatching {
        Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(ByteArrayInputStream(bytes), null)
        }
    }.getOrNull()

    private fun androidAttr(parser: XmlPullParser, name: String): String? =
        parser.getAttributeValue("http://schemas.android.com/apk/res/android", name)
            ?: parser.getAttributeValue(null, name)

    private fun number(value: String?): Float? =
        value?.trim()?.removeSuffix("px")?.toFloatOrNull()

    private fun length(value: String?): Float? =
        value?.trim()?.removeSuffix("dp")?.removeSuffix("px")?.toFloatOrNull()
}
