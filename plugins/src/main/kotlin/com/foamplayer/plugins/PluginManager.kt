package com.foamplayer.plugins

import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The app-facing plugin API: installed plugins, package preparation, installs,
 * removals, parameters and update checks. Built-in plugins are always part of
 * [plugins] and cannot be removed.
 *
 * All suspending functions are safe to call from the main thread; file and
 * network work happens on IO.
 */
class PluginManager(context: Context) {
    private val appContext = context.applicationContext
    private val store = PluginStore(appContext)
    private val builtins = BuiltinPlugins(appContext)
    private val installer = PluginInstaller(store, builtins.ids)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _plugins = MutableStateFlow<List<InstalledPlugin>>(emptyList())
    val plugins: StateFlow<List<InstalledPlugin>> = _plugins.asStateFlow()

    init {
        scope.launch { refresh() }
    }

    /** Re-reads the installed plugins from disk. */
    suspend fun refresh() {
        _plugins.value = load()
    }

    fun snapshot(): List<InstalledPlugin> = _plugins.value

    fun byNamespace(namespace: String?): InstalledPlugin? {
        if (namespace == null) return null
        return _plugins.value.firstOrNull { it.namespace == namespace }
    }

    fun fonts(): List<InstalledPlugin> =
        _plugins.value.filter { it.kind == PluginKind.FONT }

    fun iconPacks(): List<InstalledPlugin> =
        _plugins.value.filter { it.kind == PluginKind.ICONS }

    suspend fun prepareFromLink(url: String): PluginPreview =
        installer.prepareFromLink(url)

    suspend fun prepareFromGitHub(repo: String): PluginPreview =
        installer.prepareFromGitHub(repo)

    suspend fun prepareFromZip(file: File): PluginPreview =
        installer.prepareFromZip(file)

    suspend fun install(preview: PluginPreview): InstalledPlugin {
        val installed = store.install(preview)
        refresh()
        return installed
    }

    suspend fun remove(plugin: InstalledPlugin): Boolean {
        if (plugin.isBuiltIn) return false
        val removed = store.remove(plugin.namespace)
        refresh()
        return removed
    }

    suspend fun setParameter(plugin: InstalledPlugin, key: String, value: String) {
        store.setParameter(plugin.namespace, key, value)
        refresh()
    }

    /** Turns a plugin available or unavailable; it does not change the selection. */
    suspend fun setEnabled(plugin: InstalledPlugin, enabled: Boolean) {
        if (enabled == plugin.enabled) return
        store.setEnabled(plugin.namespace, enabled)
        refresh()
    }

    /** Checks for an update, honoring the six-hour automatic-check interval. */
    suspend fun checkForUpdate(plugin: InstalledPlugin, force: Boolean = false): PluginUpdate? {
        if (plugin.isBuiltIn || plugin.source.type == PluginSourceType.LOCAL) return null
        val lastCheck = store.lastCheck(plugin.namespace)
        val now = System.currentTimeMillis()
        if (!force && now - lastCheck < PluginInstaller.UPDATE_CHECK_INTERVAL_MS) {
            return plugin.update
        }
        val update = installer.findUpdate(plugin)
        store.recordUpdateCheck(
            namespace = plugin.namespace,
            lastCheck = now,
            releaseStamp = null,
            update = update
        )
        refresh()
        return update
    }

    /** Downloads and stages the pending update of [plugin], ready to install. */
    suspend fun prepareUpdate(plugin: InstalledPlugin): PluginPreview {
        val update = plugin.update
            ?: throw PluginNetworkException("No update is available")
        return when (plugin.source.type) {
            PluginSourceType.GITHUB -> installer.prepareFromGitHub(plugin.source.repo ?: "")
            PluginSourceType.LINK -> installer.prepareFromLink(update.downloadUrl)
            else -> throw PluginNetworkException("This plugin does not support updates")
        }
    }

    private fun load(): List<InstalledPlugin> {
        val installed = store.loadInstalled()
        val builtinList = builtins.all
        // Built-ins first, then by kind, then by name; a plugin installed under
        // a namespace that happens to collide with a built-in is ignored.
        return (builtinList + installed.filterNot { candidate ->
            builtinList.any { it.namespace == candidate.namespace }
        }).sortedWith(
            compareBy<InstalledPlugin> { if (it.isBuiltIn) 0 else 1 }
                .thenBy { it.kind.ordinal }
                .thenBy { it.manifest.name.lowercase() }
        ).map { plugin ->
            // Built-ins have no plugin folder: their on/off state and tuning
            // live in a bare meta folder that overlays the APK-parsed plugin.
            // Full plugin folders already carry the same values in their meta,
            // so the overlay is a no-op for them.
            val stored = store.storedState(plugin.namespace) ?: return@map plugin
            plugin.copy(
                enabled = stored.enabled ?: plugin.enabled,
                parameters = stored.parameters.ifEmpty { plugin.parameters }
            )
        }
    }
}
