package com.foamplayer.plugins

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Raised when a remote plugin could not be fetched or resolved. */
class PluginNetworkException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Minimal HTTPS client for plugin packages. Uses [HttpURLConnection] so the
 * plugin module stays dependency-free; every response is capped so a hostile
 * server cannot exhaust memory before the package limits kick in.
 */
internal object PluginHttp {
    private const val MAX_PACKAGE_BYTES = 64 * 1024 * 1024
    private const val MAX_METADATA_BYTES = 2 * 1024 * 1024
    private const val USER_AGENT = "FoamPlayer-PluginInstaller/1.0"

    fun getBytes(url: String, maxBytes: Int = MAX_PACKAGE_BYTES): ByteArray {
        val connection = open(url)
        return connection.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(32 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw PluginNetworkException("The download is larger than the plugin limit")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }

    fun getText(url: String): String =
        getBytes(url, MAX_METADATA_BYTES).toString(Charsets.UTF_8)

    private fun open(url: String): HttpURLConnection {
        val parsed = runCatching { URL(url) }
            .getOrElse { throw PluginNetworkException("Invalid URL: $url", it) }
        if (parsed.protocol != "https") {
            throw PluginNetworkException("Plugins must be downloaded over HTTPS")
        }
        return (parsed.openConnection() as? HttpURLConnection)
            ?.apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
            }
            ?: throw PluginNetworkException("Could not open $url")
    }
}
