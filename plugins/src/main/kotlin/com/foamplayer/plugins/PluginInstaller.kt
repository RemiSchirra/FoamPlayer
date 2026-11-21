package com.foamplayer.plugins

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * Downloads and validates plugin packages. All methods may block on IO and
 * must be called from a background dispatcher.
 */
class PluginInstaller internal constructor(
    private val store: PluginStore,
    private val builtinIds: Set<String>
) {
    /** Validates a package already in memory and stages its assets. */
    fun prepare(
        bytes: ByteArray,
        source: PluginSource,
        releaseStamp: String? = null
    ): PluginPreview {
        val staging = store.stagingDir("zip")
        val staged = try {
            PluginZip.read(bytes, staging)
        } catch (error: Throwable) {
            staging.deleteRecursively()
            throw error
        }
        val namespace = namespaceFor(source, staged.manifest.id)
        if (staged.manifest.id in builtinIds && source.type != PluginSourceType.BUILTIN) {
            staging.deleteRecursively()
            throw PluginException("'${staged.manifest.id}' is a built-in plugin and cannot be replaced")
        }
        return PluginPreview(
            manifest = staged.manifest,
            namespace = namespace,
            source = source,
            stagedDirectory = staged.directory,
            fingerprint = staged.fingerprint,
            warnings = staged.warnings,
            fileCount = staged.fileCount,
            releaseStamp = releaseStamp,
            isUpdate = store.load(namespace) != null
        )
    }

    /** Validates a local `.zip` picked by the user. */
    suspend fun prepareFromZip(file: File): PluginPreview = withContext(Dispatchers.IO) {
        if (!file.isFile) throw PluginException("The selected file no longer exists")
        if (file.length() > 64L * 1024 * 1024) {
            throw PluginException("The zip is too large to be a plugin package")
        }
        prepare(file.readBytes(), PluginSource(PluginSourceType.LOCAL))
    }

    /** Downloads a direct zip link. */
    suspend fun prepareFromLink(url: String): PluginPreview = withContext(Dispatchers.IO) {
        val normalized = url.trim()
        if (normalized.isEmpty()) throw PluginNetworkException("Enter a plugin link")
        val bytes = try {
            PluginHttp.getBytes(normalized)
        } catch (error: PluginNetworkException) {
            throw error
        } catch (error: Throwable) {
            throw PluginNetworkException("Could not download the plugin: ${error.message}", error)
        }
        prepare(bytes, PluginSource(PluginSourceType.LINK, url = normalized))
    }

    /** Resolves a GitHub repository's newest release and stages its plugin zip. */
    suspend fun prepareFromGitHub(repoInput: String): PluginPreview = withContext(Dispatchers.IO) {
        val repo = parseGitHubRepo(repoInput)
            ?: throw PluginNetworkException("Enter a GitHub repository such as owner/repo")
        val release = fetchLatestRelease(repo)
            ?: throw PluginNetworkException("This repository has no release with a plugin zip")
        val bytes = try {
            PluginHttp.getBytes(release.downloadUrl)
        } catch (error: PluginNetworkException) {
            throw error
        } catch (error: Throwable) {
            throw PluginNetworkException("Could not download the release: ${error.message}", error)
        }
        prepare(
            bytes = bytes,
            source = PluginSource(PluginSourceType.GITHUB, url = release.pageUrl, repo = repo),
            releaseStamp = release.stamp
        )
    }

    /**
     * Looks for a newer package for [plugin]. Link plugins compare their
     * manifest fingerprint; GitHub plugins compare the latest release asset
     * stamp. Built-in and local plugins never update.
     */
    suspend fun findUpdate(plugin: InstalledPlugin): PluginUpdate? = withContext(Dispatchers.IO) {
        when (plugin.source.type) {
            PluginSourceType.BUILTIN, PluginSourceType.LOCAL -> null
            PluginSourceType.GITHUB -> {
                val repo = plugin.source.repo ?: return@withContext null
                val release = fetchLatestRelease(repo) ?: return@withContext null
                if (release.stamp == plugin.releaseStamp) return@withContext null
                PluginUpdate(
                    version = release.version,
                    downloadUrl = release.downloadUrl,
                    stamp = release.stamp
                )
            }
            PluginSourceType.LINK -> {
                val url = plugin.source.url ?: return@withContext null
                val bytes = runCatching { PluginHttp.getBytes(url) }.getOrNull()
                    ?: return@withContext null
                val staged = runCatching { PluginZip.read(bytes, store.stagingDir("check")) }
                    .getOrNull() ?: return@withContext null
                val fingerprint = staged.fingerprint
                staged.directory.deleteRecursively()
                if (fingerprint == plugin.fingerprint) return@withContext null
                PluginUpdate(
                    version = staged.manifest.version,
                    downloadUrl = url,
                    stamp = fingerprint
                )
            }
        }
    }

    private data class GitHubRelease(
        val version: String,
        val pageUrl: String,
        val downloadUrl: String,
        val stamp: String
    )

    private fun fetchLatestRelease(repo: String): GitHubRelease? {
        val raw = runCatching {
            PluginHttp.getText("https://api.github.com/repos/$repo/releases/latest")
        }.getOrElse { error ->
            throw PluginNetworkException("Could not reach GitHub: ${error.message}", error)
        }
        val root = runCatching { PluginJson.parseObject(raw) }.getOrNull() ?: return null
        val version = PluginJson.string(root, "tag_name")
            ?: PluginJson.string(root, "name")
            ?: return null
        val pageUrl = PluginJson.string(root, "html_url")
            ?: "https://github.com/$repo"
        val assets = (root["assets"] as? JsonArray).orEmpty()
        val asset = assets
            .mapNotNull { it as? JsonObject }
            .firstOrNull { asset ->
                val name = PluginJson.string(asset, "name").orEmpty()
                name.endsWith(".zip", ignoreCase = true) &&
                    name.contains("foamplugin", ignoreCase = true)
            }
            ?: return null
        val downloadUrl = PluginJson.string(asset, "browser_download_url") ?: return null
        val stamp = PluginJson.string(asset, "id")
            ?: PluginJson.string(asset, "updated_at")
            ?: "$version:$downloadUrl"
        return GitHubRelease(version, pageUrl, downloadUrl, stamp)
    }

    private fun namespaceFor(source: PluginSource, id: String): String = when (source.type) {
        PluginSourceType.BUILTIN -> "builtin.$id"
        PluginSourceType.LOCAL -> "local.$id"
        PluginSourceType.LINK, PluginSourceType.GITHUB -> "remote.$id"
    }

    private fun parseGitHubRepo(input: String): String? {
        val text = input.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .removeSuffix(".git")
            .trimEnd('/')
        val parts = if (text.startsWith("github.com/")) {
            text.removePrefix("github.com/").split('/')
        } else {
            text.split('/')
        }
        if (parts.size < 2) return null
        val owner = parts[0].takeIf { it.isNotBlank() } ?: return null
        val repo = parts[1].takeIf { it.isNotBlank() } ?: return null
        return "$owner/$repo"
    }

    companion object {
        /** Minimum delay between two automatic update checks for one plugin. */
        const val UPDATE_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }
}
