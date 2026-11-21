package com.foamplayer.app.ui.iconpacks

import com.foamplayer.app.data.settings.DEFAULT_ICON_PACK_ID
import com.foamplayer.app.data.settings.FoamIconStyle
import com.foamplayer.app.ui.theme.FoamIconRole
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * A bundled icon pack: a set of drawable resources overlaying individual
 * [FoamIconRole]s on top of the default icon set. Packs are partial by
 * design — [resFor] returning null keeps the default icon for that role,
 * so every role always resolves.
 */
interface FoamIconPack {
    /** Stable id persisted in the settings ([DEFAULT_ICON_PACK_ID] is the built-in pack). */
    val id: String

    /** Human-readable name shown in the icon settings picker. */
    val label: String

    /** Drawable res shown in the settings picker, or null to use the default set's play icon. */
    val previewRes: Int?

    /** Drawable res for a role, or null to fall back to the default icon for that role. */
    fun resFor(style: FoamIconStyle, role: FoamIconRole): Int? = null

    /**
     * Parsed vector for a role, used by installed plugins whose assets are
     * files rather than drawable resources. Takes precedence over [resFor].
     */
    fun vectorFor(style: FoamIconStyle, role: FoamIconRole): ImageVector? = null

    /** The icon styles (variants) this pack draws; shown as pills in the picker. */
    val variants: List<FoamIconStyle>

    /**
     * The style actually rendered for [preferred]: the preference when this
     * pack draws it, else the pack's first variant.
     */
    fun effectiveVariant(preferred: FoamIconStyle): FoamIconStyle =
        if (preferred in variants) preferred else variants.firstOrNull() ?: FoamIconStyle.FLAT
}

/** The built-in set: no overrides, the app's default icons render everywhere. */
object DefaultIconPack : FoamIconPack {
    override val id: String = DEFAULT_ICON_PACK_ID
    override val label: String = "Default"
    override val previewRes: Int? = null
    override val variants: List<FoamIconStyle> = FoamIconStyle.entries
    override fun resFor(style: FoamIconStyle, role: FoamIconRole): Int? = null
}

/**
 * The packs bundled with the app's code, in picker order; [byId] falls back to
 * the default pack. The Coolicons pack ships as a built-in icon plugin (see
 * the plugins module), so it reaches the pickers through the installed-plugin
 * packs instead of this registry.
 */
object FoamIconPackRegistry {
    /** The default pack's id, shared with the settings layer. */
    const val DEFAULT_ID = DEFAULT_ICON_PACK_ID

    /** Every pack bundled with the APK's code, in picker order. */
    val all: List<FoamIconPack> = listOf(DefaultIconPack)

    /** The pack of [id]; unknown ids (e.g. from older backups) resolve to the default pack. */
    fun byId(id: String): FoamIconPack = all.firstOrNull { it.id == id } ?: DefaultIconPack
}
