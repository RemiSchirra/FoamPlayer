package com.foamplayer.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Locks down the uniform-name parsing the navbar shader state gates every
 * uniform set on: a uniform a shader does not declare must never be set,
 * because the platform's "unable to find uniform" error path aborts outright
 * on some Android versions (NewStringUTF on garbage bytes).
 */
class FoamNavShaderUniformTest {

    @Test
    fun `parses declared uniforms`() {
        val declared = parseDeclaredUniforms(
            """
            uniform shader chrome;
            uniform float2 size;
            uniform float radius;
            uniform float4 accentColor;
            uniform float4 surfaceColor;

            uniform float blur;
            uniform float dim;
            uniform float accentAlpha;
            """.trimIndent()
        )
        assertEquals(
            setOf(
                "chrome",
                "size",
                "radius",
                "accentColor",
                "surfaceColor",
                "blur",
                "dim",
                "accentAlpha"
            ),
            declared
        )
    }

    @Test
    fun `comments are ignored`() {
        val declared = parseDeclaredUniforms(
            """
            // uniform float fake;
            uniform float real;
            /* uniform float alsoFake; */
            uniform half used;
            """.trimIndent()
        )
        assertEquals(setOf("real", "used"), declared)
    }

    @Test
    fun `the word uniform inside identifiers does not match`() {
        val declared = parseDeclaredUniforms(
            """
            half4 xuniform(float2 p) { return half4(p, 0.0, 1.0); }
            uniform float blur;
            """.trimIndent()
        )
        assertEquals(setOf("blur"), declared)
    }
}
