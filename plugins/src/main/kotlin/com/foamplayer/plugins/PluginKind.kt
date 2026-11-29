package com.foamplayer.plugins

/**
 * What a look plugin changes. Only [ICONS], [FONT] and [FONT_BUNDLE] are
 * shipped; the other values are valid in manifests so a newer plugin can
 * still be parsed by an older app, but they cannot be installed or selected
 * until their renderer ships.
 */
enum class PluginKind(val wire: String, val shipped: Boolean, val label: String) {
    ICONS("icons", true, "Icons"),
    FONT("font", true, "Font"),
    FONT_BUNDLE("fontBundle", true, "Font bundle"),
    PLAYER("player", false, "Player"),
    NAVBAR("navbar", true, "Navigation bar"),
    BACKGROUND("background", false, "Background"),
    UNKNOWN("", false, "Unknown");

    companion object {
        fun fromWire(value: String?): PluginKind =
            entries.firstOrNull { it.wire == value } ?: UNKNOWN
    }
}
