package com.foamplayer.plugins

/** Where an installed plugin came from. */
enum class PluginSourceType { BUILTIN, LOCAL, LINK, GITHUB }

data class PluginSource(
    val type: PluginSourceType,
    val url: String? = null,
    val repo: String? = null
) {
    /** Human-readable origin shown on the plugin page. */
    fun label(): String = when (type) {
        PluginSourceType.BUILTIN -> "Built in"
        PluginSourceType.LOCAL -> "Local zip"
        PluginSourceType.LINK -> url ?: "Link"
        PluginSourceType.GITHUB -> repo ?: url ?: "GitHub"
    }
}
