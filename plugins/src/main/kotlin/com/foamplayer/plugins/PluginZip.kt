package com.foamplayer.plugins

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** A package that has been unpacked into a temporary folder but not installed. */
internal data class StagedPlugin(
    val directory: File,
    val manifest: PluginManifest,
    val fingerprint: String,
    val fileCount: Int,
    val warnings: List<String>
)

/**
 * Reads a `.foamplugin.zip` with the package limits from the format:
 * 200 files, 8 MB per file, 30 MB total. Only known asset extensions are
 * unpacked; `..` segments are dropped. The manifest may sit at the archive
 * root or inside exactly one folder.
 */
internal object PluginZip {
    const val MAX_FILES = 200
    const val MAX_FILE_BYTES = 8L * 1024 * 1024
    const val MAX_TOTAL_BYTES = 30L * 1024 * 1024

    fun read(bytes: ByteArray, tempRoot: File): StagedPlugin {
        if (bytes.isEmpty()) throw PluginException("The zip is empty")
        val extractDir = File(tempRoot, "extract-${System.nanoTime()}")
        extractDir.mkdirs()
        var fileCount = 0
        var totalBytes = 0L

        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalized = PluginPaths.normalize(entry.name)
                    // The manifest is the package's identity: it is always
                    // unpacked, regardless of the asset extension whitelist.
                    if (normalized != null &&
                        (isManifestPath(normalized) || PluginPaths.hasAllowedExtension(normalized))
                    ) {
                        fileCount++
                        if (fileCount > MAX_FILES) {
                            extractDir.deleteRecursively()
                            throw PluginException("The zip contains more than $MAX_FILES files")
                        }
                        val target = safeChild(extractDir, normalized)
                        target.parentFile?.mkdirs()
                        val data = readLimited(zip, MAX_FILE_BYTES)
                        totalBytes += data.size
                        if (totalBytes > MAX_TOTAL_BYTES) {
                            extractDir.deleteRecursively()
                            throw PluginException("The zip is larger than 30 MB once unpacked")
                        }
                        target.writeBytes(data)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        if (fileCount == 0) {
            extractDir.deleteRecursively()
            throw PluginException("The zip contains no plugin files")
        }

        val manifestFile = findManifest(extractDir)
        if (manifestFile == null) {
            extractDir.deleteRecursively()
            throw PluginException("The zip has no manifest.json at its root or in one folder")
        }

        val manifestBytes = manifestFile.readBytes()
        val manifest = runCatching { PluginParser.parse(manifestBytes) }
            .getOrElse {
                extractDir.deleteRecursively()
                throw it
            }

        val base = manifestFile.parentFile ?: extractDir
        val pluginDir = File(tempRoot, "plugin-${System.nanoTime()}")
        pluginDir.mkdirs()
        base.copyRecursively(pluginDir, overwrite = true)
        extractDir.deleteRecursively()

        // Drop the nested manifest folder copy: the plugin folder's root is the manifest root.
        val warnings = mutableListOf<String>()
        manifest.referencedAssets().forEach { path ->
            val file = File(pluginDir, path)
            if (!file.isFile) warnings += "Missing asset: $path"
        }

        return StagedPlugin(
            directory = pluginDir,
            manifest = manifest,
            fingerprint = sha256(manifestBytes),
            fileCount = fileCount,
            warnings = warnings
        )
    }

    /** True when the path is the package manifest, which is always unpacked. */
    private fun isManifestPath(normalized: String): Boolean =
        normalized == "manifest.json" || normalized.endsWith("/manifest.json")

    private fun findManifest(root: File): File? {
        val rootManifest = File(root, "manifest.json")
        if (rootManifest.isFile) return rootManifest
        val nested = root.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { folder -> File(folder, "manifest.json").takeIf { it.isFile } }
            .orEmpty()
        return nested.singleOrNull()
    }

    private fun safeChild(root: File, relative: String): File {
        val child = File(root, relative).canonicalFile
        val rootPath = root.canonicalPath + File.separator
        if (!child.path.startsWith(rootPath)) {
            throw PluginException("Unsafe path in zip: $relative")
        }
        return child
    }

    private fun readLimited(input: ZipInputStream, limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > limit) throw PluginException("A file in the zip is larger than 8 MB")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
}
