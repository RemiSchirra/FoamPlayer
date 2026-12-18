package com.foamplayer.plugins

import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Locks down the format invariants of the plugin engine: the manifest parser,
 * path handling, value clamping and the zip limits. Everything here is pure
 * JVM — no Android runtime required.
 */
class PluginFormatTest {

    // ---- PluginParser ------------------------------------------------------

    @Test
    fun `parses a valid icon manifest`() {
        val manifest = PluginParser.parse(
            """
            {
              "apiVersion": 1,
              "id": "neon-icons",
              "name": "Neon Icons",
              "version": "1.0.0",
              "author": "you",
              "description": "Sharp, glowing",
              "icon": "icon.png",
              "banner": "banner.webp",
              "kind": "icons",
              "settings": [
                { "key": "iconVariant", "label": "Variant", "type": "select",
                  "default": "outline",
                  "options": [ { "value": "solid", "label": "Solid" },
                               { "value": "outline", "label": "Outline" } ] }
              ],
              "icons": {
                "solid": { "play": "icons/solid/play.svg" },
                "outline": { "play": "icons/outline/play.svg" }
              }
            }
            """.trimIndent()
        )
        assertEquals("neon-icons", manifest.id)
        assertEquals(PluginKind.ICONS, manifest.kind)
        assertEquals(2, manifest.icons.size)
        assertEquals(listOf("solid", "outline"), manifest.variantNames)
        assertEquals("icons/outline/play.svg", manifest.icons["outline"]?.get("play"))
        assertEquals("outline", manifest.defaultParameters()["iconVariant"])
    }

    @Test
    fun `numbers written as strings and raw both work`() {
        val asString = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"font",
                 "apiVersion":"1",
                 "assets": { "regular": "f.ttf" },
                 "settings": [ { "key": "fontScale", "type": "range",
                                  "default": "0.9", "min": "0.85", "max": 1.15 } ] }"""
        )
        val asNumber = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"font",
                 "apiVersion":1,
                 "assets": { "regular": "f.ttf" },
                 "settings": [ { "key": "fontScale", "type": "range",
                                  "default": 0.9, "min": 0.85, "max": 1.15 } ] }"""
        )
        assertEquals(asString.settings, asNumber.settings)
        assertEquals("0.9", asString.defaultParameters()["fontScale"])
    }

    @Test
    fun `refuses a PWA manifest`() {
        for (field in listOf("start_url", "display", "short_name")) {
            try {
                PluginParser.parse("""{ "id":"a", "name":"A", "version":"1", "kind":"icons", "$field":"/" }""")
                fail("$field should mark the file as a PWA manifest")
            } catch (expected: PluginException) {
                assertTrue(expected.message!!.contains("web app manifest"))
            }
        }
    }

    @Test
    fun `refuses unknown and reserved kinds`() {
        try {
            PluginParser.parse("""{ "id":"a", "name":"A", "version":"1", "kind":"themes" }""")
            fail("unknown kind must be refused")
        } catch (_: PluginException) {
        }
        for (kind in listOf("player", "background")) {
            try {
                PluginParser.parse("""{ "id":"a", "name":"A", "version":"1", "kind":"$kind" }""")
                fail("$kind is reserved and must be refused until its renderer ships")
            } catch (expected: PluginException) {
                assertTrue(expected.message!!.contains("not supported"))
            }
        }
    }

    @Test
    fun `navbar plugin needs a shader`() {
        try {
            PluginParser.parse("""{ "id":"a", "name":"A", "version":"1", "kind":"navbar" }""")
            fail("a navbar plugin without a shader must be refused")
        } catch (_: PluginException) {
        }
    }

    @Test
    fun `enforces id name version and kind invariants`() {
        val cases = listOf(
            """{ "id":"Bad Id", "name":"A", "version":"1", "kind":"icons", "icons": { "flat": { "play": "p.svg" } } }""" to "id",
            """{ "id":"a", "version":"1", "kind":"icons", "icons": { "flat": { "play": "p.svg" } } }""" to "name",
            """{ "id":"a", "name":"A", "kind":"icons", "icons": { "flat": { "play": "p.svg" } } }""" to "version"
        )
        cases.forEach { (json, part) ->
            try {
                PluginParser.parse(json)
                fail("$part must be enforced")
            } catch (_: PluginException) {
            }
        }
    }

    @Test
    fun `icon plugin needs a variant, font plugin needs a regular file`() {
        try {
            PluginParser.parse("""{ "id":"a", "name":"A", "version":"1", "kind":"icons" }""")
            fail("an icon plugin without variants must be refused")
        } catch (_: PluginException) {
        }
        try {
            PluginParser.parse(
                """{ "id":"a", "name":"A", "version":"1", "kind":"font",
                     "assets": { "bold": "b.ttf" } }"""
            )
            fail("a font plugin without a regular file must be refused")
        } catch (_: PluginException) {
        }
    }

    @Test
    fun `font bundle needs one regular face and parses its fonts`() {
        try {
            PluginParser.parse("""{ "id":"a", "name":"A", "version":"1", "kind":"fontBundle" }""")
            fail("a font bundle without fonts must be refused")
        } catch (_: PluginException) {
        }
        try {
            PluginParser.parse(
                """{ "id":"a", "name":"A", "version":"1", "kind":"fontBundle",
                     "bundles": { "Domine": { "bold": "d-bold.ttf" } } }"""
            )
            fail("a font bundle without a regular face must be refused")
        } catch (_: PluginException) {
        }
        val manifest = PluginParser.parse(
            """{ "id":"bundle", "name":"Bundle", "version":"1", "kind":"fontBundle",
                 "bundles": {
                   "Domine": { "regular": "domine.ttf" },
                   "Rubik": { "regular": "r.ttf", "bold": "r-bold.ttf" }
                 } }"""
        )
        assertEquals(PluginKind.FONT_BUNDLE, manifest.kind)
        assertEquals(listOf("Domine", "Rubik"), manifest.bundles.keys.toList())
        assertEquals("domine.ttf", manifest.bundles["Domine"]?.get("regular"))
        assertEquals("r-bold.ttf", manifest.bundles["Rubik"]?.get("bold"))
        assertEquals(setOf("domine.ttf", "r.ttf", "r-bold.ttf"), manifest.referencedAssets())
    }

    @Test
    fun `unknown settings and duplicate keys are ignored`() {
        val manifest = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"icons",
                 "icons": { "flat": { "play": "p.svg" } },
                 "settings": [
                   { "key": "x", "type": "mystery", "label": "gone" },
                   { "key": "y", "type": "toggle", "label": "First", "default": "true" },
                   { "key": "y", "type": "toggle", "label": "Second" },
                   { "key": "notASetting", "label": "no type at all" }
                 ] }"""
        )
        assertEquals(listOf("y"), manifest.settings.map { it.key })
        assertEquals("First", manifest.settings.single().label)
    }

    @Test
    fun `parent segments are dropped from asset paths`() {
        val manifest = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"icons",
                 "icons": { "flat": { "play": "../../etc/passwd.svg" } } }"""
        )
        assertEquals("etc/passwd.svg", manifest.icons["flat"]?.get("play"))
    }

    @Test
    fun `license is optional but preserved`() {
        val withLicense = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"font",
                 "assets": { "regular": "f.ttf" },
                 "license": "OFL-1.1", "licenseUrl": "https://openfontlicense.org" }"""
        )
        assertEquals("OFL-1.1", withLicense.license)
        assertEquals("https://openfontlicense.org", withLicense.licenseUrl)
        val withoutLicense = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"font",
                 "assets": { "regular": "f.ttf" }, "license": "" }"""
        )
        assertNull(withoutLicense.license)
    }

    @Test
    fun `navbar bubble shader is optional and path-normalized`() {
        val withBubble = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"navbar",
                 "shader": "frosted.agsl", "bubbleShader": ".\\bubble.agsl" }"""
        )
        assertEquals("frosted.agsl", withBubble.shader)
        assertEquals("bubble.agsl", withBubble.bubbleShader)
        assertEquals(setOf("frosted.agsl", "bubble.agsl"), withBubble.referencedAssets())
        val withoutBubble = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"navbar",
                 "shader": "frosted.agsl" }"""
        )
        assertNull(withoutBubble.bubbleShader)
    }

    @Test
    fun `parses the gallery list and counts it as referenced assets`() {
        val manifest = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"icons",
                 "icon": "icon.png",
                 "gallery": ["shots/1.png", "shots\\\\2.webp", "shots/1.png"],
                 "icons": { "flat": { "play": "p.svg" } } }"""
        )
        assertEquals(listOf("shots/1.png", "shots/2.webp"), manifest.gallery)
        assertEquals(
            setOf("icon.png", "shots/1.png", "shots/2.webp", "p.svg"),
            manifest.referencedAssets()
        )
    }

    @Test
    fun `gallery is optional and tolerant`() {
        val without = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"icons",
                 "icons": { "flat": { "play": "p.svg" } } }"""
        )
        assertTrue(without.gallery.isEmpty())
        val notAnArray = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"icons",
                 "gallery": "shots/1.png",
                 "icons": { "flat": { "play": "p.svg" } } }"""
        )
        assertTrue(notAnArray.gallery.isEmpty())
    }

    @Test
    fun `gallery parent segments are dropped and empty paths refused`() {
        val dropped = PluginParser.parse(
            """{ "id":"a", "name":"A", "version":"1", "kind":"icons",
                 "gallery": ["../secret.png"],
                 "icons": { "flat": { "play": "p.svg" } } }"""
        )
        assertEquals(listOf("secret.png"), dropped.gallery)
        try {
            PluginParser.parse(
                """{ "id":"a", "name":"A", "version":"1", "kind":"icons",
                     "gallery": [".."],
                     "icons": { "flat": { "play": "p.svg" } } }"""
            )
            fail("a gallery path that normalizes to nothing must be refused")
        } catch (_: PluginException) {
        }
    }

    // ---- PluginPaths -------------------------------------------------------

    @Test
    fun `normalizes paths`() {
        assertEquals("icons/play.svg", PluginPaths.normalize("icons//play.svg"))
        assertEquals("icons/play.svg", PluginPaths.normalize(".\\icons\\play.svg"))
        assertEquals("etc/passwd", PluginPaths.normalize("../etc/passwd"))
        assertNull(PluginPaths.normalize(".."))
        assertNull(PluginPaths.normalize(""))
        assertNull(PluginPaths.normalize("icons/play.svg\u0000"))
    }

    @Test
    fun `only allowed extensions are unpacked`() {
        assertTrue(PluginPaths.hasAllowedExtension("a/b/icon.svg"))
        assertTrue(PluginPaths.hasAllowedExtension("fonts/Sora-Bold.TTF"))
        assertTrue(PluginPaths.hasAllowedExtension("banner.webp"))
        assertFalse(PluginPaths.hasAllowedExtension("evil.sh"))
        assertFalse(PluginPaths.hasAllowedExtension("manifest.json.backup"))
        assertFalse(PluginPaths.hasAllowedExtension("noext"))
    }

    // ---- PluginValues ------------------------------------------------------

    @Test
    fun `numbers clamp into range`() {
        assertEquals(1.15f, PluginValues.float("2.0", 0.85f, 1.15f, 1f), 0.001f)
        assertEquals(1f, PluginValues.float("NaN", 0.85f, 1.15f, 1f), 0.001f)
        assertEquals(1f, PluginValues.float(null, 0.85f, 1.15f, 1f), 0.001f)
    }

    @Test
    fun `bools accept the friendly spellings`() {
        assertTrue(PluginValues.bool("on", false))
        assertTrue(PluginValues.bool("YES", false))
        assertFalse(PluginValues.bool("off", true))
        assertTrue(PluginValues.bool("garbage", true))
        assertFalse(PluginValues.bool(null, false))
    }

    @Test
    fun `oneOf is case-insensitive and falls back`() {
        assertEquals(
            FoamTestStyle.SOLID,
            PluginValues.oneOf("SOLID", FoamTestStyle.entries, FoamTestStyle.FLAT) { it.wire }
        )
        assertEquals(
            FoamTestStyle.FLAT,
            PluginValues.oneOf("shiny", FoamTestStyle.entries, FoamTestStyle.FLAT) { it.wire }
        )
    }

    @Test
    fun `colors accept the three hex shapes`() {
        assertEquals(0xFFFF0000.toInt(), PluginValues.color("#f00", 0))
        assertEquals(0xFF00FF00.toInt(), PluginValues.color("#00ff00", 0))
        assertEquals(0x800000FF.toInt(), PluginValues.color("#800000ff", 0))
        assertEquals(7, PluginValues.color("zzz", 7))
        assertEquals(7, PluginValues.color(null, 7))
    }

    @Test
    fun `range values snap onto the step grid`() {
        // The navbar blur shape: step 1 over 0..30.
        assertEquals("14", PluginValues.snappedStep(13.8456f, 0f, 30f, 1f))
        assertEquals("30", PluginValues.snappedStep(99f, 0f, 30f, 1f))
        assertEquals("0", PluginValues.snappedStep(-5f, 0f, 30f, 1f))
        // Fractional steps round onto their own grid, without float drift.
        assertEquals("0.3", PluginValues.snappedStep(0.33f, 0f, 1f, 0.1f))
        assertEquals("0.5", PluginValues.snappedStep(0.51f, 0f, 1f, 0.5f))
        // A missing or invalid step snaps to the default (1).
        assertEquals("14", PluginValues.snappedStep(13.5f, 0f, 30f, null))
        assertEquals("14", PluginValues.snappedStep(13.5f, 0f, 30f, 0f))
        assertEquals("14", PluginValues.snappedStep(13.5f, 0f, 30f, -2f))
        assertEquals("14", PluginValues.snappedStep(13.5f, 0f, 30f, Float.NaN))
    }

    // ---- Secondary values --------------------------------------------------

    @Test
    fun `secondary values clamp every writable key`() {
        val values = PluginSecondaryValues.fromParameters(
            mapOf(
                "iconVariant" to "OUTLINE",
                "fontScale" to "3",
                "fontWeight" to "bold",
                "iconPack" to "sneaky"
            )
        )
        assertEquals("OUTLINE", values.iconVariant)
        assertEquals(1.15f, values.fontScale!!, 0.001f)
        assertEquals("bold", values.fontWeight)
    }

    @Test
    fun `secondary values ignore unknown keys`() {
        val values = PluginSecondaryValues.fromParameters(mapOf("appFont" to "sneaky", "themeAccent" to "#f00"))
        assertEquals(PluginSecondaryValues(), values)
    }

    // ---- PluginZip ---------------------------------------------------------

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun manifestJson(id: String = "zippy") = """
        { "id":"$id", "name":"Zippy", "version":"1.0.0", "kind":"icons",
          "icons": { "flat": { "play": "play.svg" } } }
    """.trimIndent().toByteArray()

    @Test
    fun `reads a zip with the manifest at the root`() {
        val bytes = zipOf("manifest.json" to manifestJson(), "play.svg" to "<svg/>".toByteArray())
        val temp = Files.createTempDirectory("plugin-zip-test").toFile()
        try {
            val staged = PluginZip.read(bytes, temp)
            assertEquals("zippy", staged.manifest.id)
            assertEquals(2, staged.fileCount)
            assertTrue(staged.warnings.isEmpty())
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun `reads a zip with the manifest inside one folder`() {
        val bytes = zipOf(
            "neon-icons/manifest.json" to manifestJson(),
            "neon-icons/play.svg" to "<svg/>".toByteArray()
        )
        val temp = Files.createTempDirectory("plugin-zip-test").toFile()
        try {
            val staged = PluginZip.read(bytes, temp)
            assertEquals("zippy", staged.manifest.id)
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun `warns about missing referenced assets`() {
        val bytes = zipOf("manifest.json" to manifestJson())
        val temp = Files.createTempDirectory("plugin-zip-test").toFile()
        try {
            val staged = PluginZip.read(bytes, temp)
            assertEquals(listOf("Missing asset: play.svg"), staged.warnings)
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun `enforces the 200 file limit`() {
        val entries = Array(201) { "file$it.svg" to "<svg/>".toByteArray() }
        val bytes = zipOf("manifest.json" to manifestJson(), *entries)
        val temp = Files.createTempDirectory("plugin-zip-test").toFile()
        try {
            try {
                PluginZip.read(bytes, temp)
                fail("the zip exceeds the file limit and must be refused")
            } catch (expected: PluginException) {
                assertTrue(expected.message!!.contains("200 files"))
            }
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun `enforces the 8 MB per-file limit`() {
        val big = ByteArray(8 * 1024 * 1024 + 1)
        val bytes = zipOf("manifest.json" to manifestJson(), "big.svg" to big)
        val temp = Files.createTempDirectory("plugin-zip-test").toFile()
        try {
            try {
                PluginZip.read(bytes, temp)
                fail("a file larger than 8 MB must be refused")
            } catch (expected: PluginException) {
                assertTrue(expected.message!!.contains("8 MB"))
            }
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun `skips files with disallowed extensions`() {
        val bytes = zipOf(
            "manifest.json" to manifestJson(),
            "play.svg" to "<svg/>".toByteArray(),
            "evil.sh" to "#!/bin/sh".toByteArray()
        )
        val temp = Files.createTempDirectory("plugin-zip-test").toFile()
        try {
            val staged = PluginZip.read(bytes, temp)
            assertEquals(2, staged.fileCount)
            assertFalse(java.io.File(staged.directory, "evil.sh").exists())
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun `fingerprints the manifest`() {
        val a = PluginZip.sha256(manifestJson())
        val b = PluginZip.sha256(manifestJson(id = "other"))
        assertNotNull(a)
        assertFalse(a == b)
        assertEquals(a, PluginZip.sha256(manifestJson()))
    }
}

/** Test stand-in for the app's icon styles. */
private enum class FoamTestStyle(val wire: String) {
    SOLID("solid"),
    FLAT("flat")
}
