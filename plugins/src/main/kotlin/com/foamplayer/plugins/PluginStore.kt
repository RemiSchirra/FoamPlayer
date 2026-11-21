package com.foamplayer.plugins

import android.content.Context
import java.io.File
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Persists installed plugins as folders under `filesDir/plugins`. */
internal class PluginStore(context: Context) {
    private val appContext = context.applicationContext
    private val root = File(appContext.filesDir, "plugins")
    private val tempRoot = File(appContext.cacheDir, "plugin-staging")

    init {
        root.mkdirs()
        tempRoot.mkdirs()
    }

    fun stagingDir(prefix: String): File {
        val dir = File(tempRoot, "$prefix-${System.nanoTime()}")
        dir.mkdirs()
        return dir
    }

    fun loadInstalled(): List<InstalledPlugin> {
        val folders = root.listFiles()?.filter { it.isDirectory }.orEmpty()
        return folders.mapNotNull { folder -> load(folder) }
    }

    fun load(namespace: String): InstalledPlugin? = load(File(root, namespace))

    private fun load(folder: File): InstalledPlugin? {
        if (!folder.isDirectory) return null
        val manifestFile = File(folder, "manifest.json")
        if (!manifestFile.isFile) return null
        val manifest = runCatching { PluginParser.parse(manifestFile.readBytes()) }.getOrNull() ?: return null
        val meta = readMeta(folder)
        val source = PluginSource(
            type = meta.string("sourceType")
                ?.let { name -> runCatching { PluginSourceType.valueOf(name) }.getOrNull() }
                ?: PluginSourceType.LOCAL,
            url = meta.string("sourceUrl"),
            repo = meta.string("sourceRepo")
        )
        val parameters = (meta["parameters"] as? JsonObject)
            ?.mapNotNull { (key, value) -> PluginJson.primitiveString(value)?.let { key to it } }
            ?.toMap()
            .orEmpty()
        val update = meta.string("updateUrl")?.let { url ->
            PluginUpdate(
                version = meta.string("updateVersion"),
                downloadUrl = url,
                stamp = meta.string("updateStamp").orEmpty()
            )
        }
        return InstalledPlugin(
            manifest = manifest,
            namespace = folder.name,
            source = source,
            installedAt = meta.long("installedAt") ?: folder.lastModified(),
            fingerprint = meta.string("fingerprint").orEmpty(),
            parameters = parameters,
            assetRoot = folder,
            update = update,
            releaseStamp = meta.string("releaseStamp"),
            enabled = meta.bool("enabled") ?: true
        )
    }

    fun install(preview: PluginPreview): InstalledPlugin {
        val target = File(root, preview.namespace)
        val previousMeta = if (target.isDirectory) readMeta(target) else null
        val staging = preview.stagedDirectory
            ?: throw PluginException("The plugin package is no longer staged")

        // Keep the plugin's tuning, add date and on/off state across an update.
        val parameters = (previousMeta?.get("parameters") as? JsonObject)
            ?.mapNotNull { (key, value) -> PluginJson.primitiveString(value)?.let { key to it } }
            ?.toMap()
            .orEmpty()
        val installedAt = previousMeta?.long("installedAt") ?: System.currentTimeMillis()
        val enabled = previousMeta?.bool("enabled") ?: true

        val tempTarget = File(root, ".install-${System.nanoTime()}")
        staging.copyRecursively(tempTarget, overwrite = true)
        if (target.exists()) target.deleteRecursively()
        if (!tempTarget.renameTo(target)) {
            tempTarget.copyRecursively(target, overwrite = true)
            tempTarget.deleteRecursively()
        }
        staging.deleteRecursively()

        writeMeta(
            folder = target,
            source = preview.source,
            installedAt = installedAt,
            fingerprint = preview.fingerprint,
            parameters = parameters,
            releaseStamp = preview.releaseStamp,
            lastCheck = 0L,
            update = null,
            enabled = enabled
        )
        return load(target) ?: throw PluginException("The plugin could not be installed")
    }

    fun remove(namespace: String): Boolean {
        val folder = File(root, namespace)
        if (!folder.isDirectory) return false
        return folder.deleteRecursively()
    }

    fun setParameter(namespace: String, key: String, value: String): InstalledPlugin? {
        val folder = File(root, namespace)
        val meta = readMeta(folder)
        if (!folder.isDirectory) {
            // Built-in: the tuning lives in the bare state folder.
            writeBareState(namespace, meta.bool("enabled"), existingParameters(meta) + (key to value))
            return null
        }
        val parameters = existingParameters(meta) + (key to value)
        writeMeta(
            folder = folder,
            source = load(namespace)?.source ?: PluginSource(PluginSourceType.LOCAL),
            installedAt = meta.long("installedAt") ?: System.currentTimeMillis(),
            fingerprint = meta.string("fingerprint").orEmpty(),
            parameters = parameters,
            releaseStamp = meta.string("releaseStamp"),
            lastCheck = meta.long("lastCheck") ?: 0L,
            update = readUpdate(meta),
            enabled = meta.bool("enabled") ?: true
        )
        return load(namespace)
    }

    /**
     * Marks a plugin available or unavailable; its files and tuning stay.
     * Built-in plugins have no folder under the plugin root: their state is
     * written as a bare meta folder that [storedState] overlays onto the
     * APK-parsed plugin (see [PluginManager]).
     */
    fun setEnabled(namespace: String, enabled: Boolean): InstalledPlugin? {
        val folder = File(root, namespace)
        val meta = readMeta(folder)
        if (!folder.isDirectory) {
            writeBareState(namespace, enabled, existingParameters(meta))
            return null
        }
        writeMeta(
            folder = folder,
            source = load(namespace)?.source ?: PluginSource(PluginSourceType.LOCAL),
            installedAt = meta.long("installedAt") ?: System.currentTimeMillis(),
            fingerprint = meta.string("fingerprint").orEmpty(),
            parameters = existingParameters(meta),
            releaseStamp = meta.string("releaseStamp"),
            lastCheck = meta.long("lastCheck") ?: 0L,
            update = readUpdate(meta),
            enabled = enabled
        )
        return load(namespace)
    }

    fun recordUpdateCheck(
        namespace: String,
        lastCheck: Long,
        releaseStamp: String?,
        update: PluginUpdate?
    ): InstalledPlugin? {
        val folder = File(root, namespace)
        if (!folder.isDirectory) return null
        val meta = readMeta(folder)
        val plugin = load(namespace) ?: return null
        writeMeta(
            folder = folder,
            source = plugin.source,
            installedAt = meta.long("installedAt") ?: System.currentTimeMillis(),
            fingerprint = meta.string("fingerprint").orEmpty(),
            parameters = plugin.parameters,
            releaseStamp = releaseStamp ?: meta.string("releaseStamp"),
            lastCheck = lastCheck,
            update = update,
            enabled = plugin.enabled
        )
        return load(namespace)
    }

    fun lastCheck(namespace: String): Long =
        readMeta(File(root, namespace)).long("lastCheck") ?: 0L

    /**
     * The user's on-disk state for [namespace]: the enabled flag and stored
     * parameters. Bare built-in state folders carry only these; full plugin
     * folders already carry the same values in their meta.
     */
    fun storedState(namespace: String): StoredState? {
        val meta = readMeta(File(root, namespace))
        if (meta.isEmpty()) return null
        val enabled = meta.bool("enabled")
        val parameters = existingParameters(meta)
        if (enabled == null && parameters.isEmpty()) return null
        return StoredState(enabled, parameters)
    }

    /** The user's choices persisted next to (or without) a plugin folder. */
    data class StoredState(val enabled: Boolean?, val parameters: Map<String, String>)

    private fun existingParameters(meta: JsonObject): Map<String, String> =
        (meta["parameters"] as? JsonObject)
            ?.mapNotNull { (k, v) -> PluginJson.primitiveString(v)?.let { k to it } }
            ?.toMap()
            .orEmpty()

    /** Bare state folder for built-ins: no manifest, only the user's choices. */
    private fun writeBareState(
        namespace: String,
        enabled: Boolean?,
        parameters: Map<String, String>?
    ) {
        val folder = File(root, namespace)
        folder.mkdirs()
        val meta = buildJsonObject {
            enabled?.let { put("enabled", it) }
            if (!parameters.isNullOrEmpty()) {
                putJsonObject("parameters") {
                    parameters.forEach { (key, value) -> put(key, value) }
                }
            }
        }
        File(folder, "meta.json").writeText(meta.toString())
    }

    fun releaseStamp(namespace: String): String? =
        readMeta(File(root, namespace)).string("releaseStamp")

    private fun readUpdate(meta: JsonObject): PluginUpdate? =
        meta.string("updateUrl")?.let { url ->
            PluginUpdate(
                version = meta.string("updateVersion"),
                downloadUrl = url,
                stamp = meta.string("updateStamp").orEmpty()
            )
        }

    private fun readMeta(folder: File): JsonObject {
        val file = File(folder, "meta.json")
        if (!file.isFile) return JsonObject(emptyMap())
        return runCatching { PluginJson.parseObject(file.readText()) }.getOrDefault(JsonObject(emptyMap()))
    }

    private fun writeMeta(
        folder: File,
        source: PluginSource,
        installedAt: Long,
        fingerprint: String,
        parameters: Map<String, String>,
        releaseStamp: String?,
        lastCheck: Long,
        update: PluginUpdate?,
        enabled: Boolean
    ) {
        val meta = buildJsonObject {
            put("sourceType", source.type.name)
            source.url?.let { put("sourceUrl", it) }
            source.repo?.let { put("sourceRepo", it) }
            put("installedAt", installedAt)
            put("fingerprint", fingerprint)
            put("lastCheck", lastCheck)
            releaseStamp?.let { put("releaseStamp", it) }
            update?.let {
                put("updateVersion", it.version)
                put("updateUrl", it.downloadUrl)
                put("updateStamp", it.stamp)
            }
            put("enabled", enabled)
            putJsonObject("parameters") {
                parameters.forEach { (key, value) -> put(key, value) }
            }
        }
        File(folder, "meta.json").writeText(meta.toString())
    }

    private fun JsonObject.string(name: String): String? = PluginJson.string(this, name)
    private fun JsonObject.long(name: String): Long? = PluginJson.long(this, name)
    private fun JsonObject.bool(name: String): Boolean? = PluginJson.bool(this, name)
}
