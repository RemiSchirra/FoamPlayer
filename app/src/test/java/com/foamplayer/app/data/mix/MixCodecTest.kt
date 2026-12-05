package com.foamplayer.app.data.mix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests mix persistence, sanitization and the built-in presets. */
class MixCodecTest {

    private val custom = Mix(
        id = "custom.one",
        name = "Mine",
        sources = listOf(
            MixSourceConfig(
                type = MixSourceType.PURE_RANDOM,
                weight = 70f,
                params = mapOf("days" to "14")
            )
        ),
        modifiers = listOf(
            MixModifierConfig(
                type = MixModifierType.NO_REPEAT,
                enabled = true,
                params = mapOf("count" to "5")
            )
        )
    )

    @Test
    fun `custom mixes round trip through the codec`() {
        val decoded = MixCodec.decode(MixCodec.encode(listOf(custom)))

        assertEquals(listOf(custom), decoded)
    }

    @Test
    fun `presets are never persisted as custom mixes`() {
        val decoded = MixCodec.decode(
            MixCodec.encode(listOf(MixPresets.default(), custom))
        )

        assertEquals(listOf(custom), decoded)
    }

    @Test
    fun `malformed json decodes to an empty list`() {
        assertTrue(MixCodec.decode("not json").isEmpty())
        assertTrue(MixCodec.decode(null).isEmpty())
        assertTrue(MixCodec.decode("").isEmpty())
    }

    @Test
    fun `sanitizer drops duplicate ids and clamps weights`() {
        val heavy = custom.copy(id = "custom.heavy", sources = custom.sources.map {
            it.copy(weight = 500f)
        })
        val negative = custom.copy(id = "custom.negative", sources = custom.sources.map {
            it.copy(weight = -10f)
        })

        val sanitized = MixSanitizer.sanitizeMixes(listOf(heavy, heavy, negative))

        assertEquals(2, sanitized.size)
        assertEquals(100f, sanitized[0].sources.single().weight, 0f)
        assertEquals(0f, sanitized[1].sources.single().weight, 0f)
    }

    @Test
    fun `selected mix falls back to the default preset`() {
        assertEquals(
            MixPresets.DEFAULT_PRESET_ID,
            MixSanitizer.sanitizeSelected("missing", listOf(custom))
        )
        assertEquals(
            custom.id,
            MixSanitizer.sanitizeSelected(custom.id, listOf(custom))
        )
    }

    @Test
    fun `the default preset is balanced`() {
        assertEquals(MixPresets.DEFAULT_PRESET_ID, MixPresets.default().id)
        assertTrue(MixPresets.default().isPreset)
        assertEquals(
            MixPresets.default(),
            MixPresets.resolve("missing", emptyList())
        )
    }

    @Test
    fun `every preset has a name, a description and sources`() {
        MixPresets.all().forEach { preset ->
            assertTrue(preset.isPreset)
            assertTrue(preset.name.isNotBlank())
            assertTrue(preset.nameRes != null)
            assertTrue(preset.descriptionRes != null)
            assertTrue(preset.sources.isNotEmpty())
        }
    }

    @Test
    fun `registry exposes every built-in source and modifier once`() {
        assertEquals(
            MixRegistry.sources.size,
            MixRegistry.sources.map { it.type }.toSet().size
        )
        assertEquals(
            MixRegistry.modifiers.size,
            MixRegistry.modifiers.map { it.type }.toSet().size
        )
        assertTrue(MixRegistry.sources.isNotEmpty())
        assertTrue(MixRegistry.modifiers.isNotEmpty())
    }

    @Test
    fun `every preset only references registered types`() {
        MixPresets.all().forEach { preset ->
            preset.sources.forEach { assertNotNull(MixRegistry.source(it.type)) }
            preset.modifiers.forEach { assertNotNull(MixRegistry.modifier(it.type)) }
        }
    }

    @Test
    fun `cloning a preset yields an editable custom mix`() {
        val clone = MixPresets.cloneAsCustom(
            preset = MixPresets.default(),
            id = "custom.clone",
            name = "Balanced (custom)"
        )

        assertEquals("custom.clone", clone.id)
        assertEquals("Balanced (custom)", clone.name)
        assertFalse(clone.isPreset)
        assertNull(clone.nameRes)
        assertNull(clone.descriptionRes)
        assertEquals(MixPresets.default().sources, clone.sources)
        assertEquals(MixPresets.default().modifiers, clone.modifiers)
    }
}
