package com.foamplayer.scrobble.listenbrainz

import com.foamplayer.scrobble.Scrobble
import com.foamplayer.scrobble.ScrobbleTrack
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Client for the ListenBrainz core API: token validation, now-playing updates
 * and listen submission. Authentication is a user token generated on the
 * ListenBrainz website, sent as `Authorization: Token <token>`.
 */
class ListenBrainzClient(
    private val logger: ((String) -> Unit)? = null,
    httpClient: HttpClient? = null
) {
    private val ownsClient = httpClient == null
    private val http: HttpClient = httpClient ?: HttpClient(OkHttp) {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
            connectTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    /** Checks a user token and returns the account it belongs to. */
    suspend fun validateToken(token: String): ListenBrainzTokenResult =
        withContext(Dispatchers.IO) {
            try {
                require(token.isNotBlank()) { "ListenBrainz token is missing" }
                val response = http.get("${ListenBrainzApi.BASE_URL}validate-token") {
                    header(HttpHeaders.Authorization, "Token ${token.trim()}")
                    header(HttpHeaders.Accept, "application/json")
                }
                val body = response.bodyAsText()
                if (!response.isSuccessful) {
                    return@withContext ListenBrainzTokenResult.Failed(
                        errorMessage(response, body)
                    )
                }
                parseTokenResult(body)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger?.invoke("validate-token failed: ${e.message}")
                ListenBrainzTokenResult.Failed(e.message)
            }
        }

    /** Tells ListenBrainz what is playing right now. */
    suspend fun updateNowPlaying(
        token: String,
        track: ScrobbleTrack
    ): Result<Unit> {
        if (!track.isValid) {
            return Result.failure(IllegalArgumentException("Invalid ListenBrainz track"))
        }
        return submit(token, "playing_now", listOf(track.toPayload()))
    }

    /** Submits one completed listen. */
    suspend fun submitListen(
        token: String,
        scrobble: Scrobble
    ): Result<Unit> {
        if (!scrobble.track.isValid) {
            return Result.failure(IllegalArgumentException("Invalid ListenBrainz track"))
        }
        return submit(token, "single", listOf(scrobble.toPayload()))
    }

    /**
     * Submits up to [ListenBrainzApi.MAX_LISTENS_PER_REQUEST] completed listens
     * in one request. ListenBrainz calls this an import.
     */
    suspend fun submitListens(
        token: String,
        scrobbles: List<Scrobble>
    ): Result<Unit> {
        if (scrobbles.isEmpty()) return Result.success(Unit)
        val valid = scrobbles.size <= ListenBrainzApi.MAX_LISTENS_PER_REQUEST &&
                scrobbles.all { it.track.isValid }
        if (!valid) return Result.failure(IllegalArgumentException("Invalid listen batch"))
        return submit(token, "import", scrobbles.map { it.toPayload() })
    }

    private suspend fun submit(
        token: String,
        listenType: String,
        payload: List<ListenPayload>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(token.isNotBlank()) { "ListenBrainz token is missing" }
            val body = json.encodeToString(
                SubmitListensRequest.serializer(),
                SubmitListensRequest(listenType = listenType, payload = payload)
            )
            val response = http.post("${ListenBrainzApi.BASE_URL}submit-listens") {
                header(HttpHeaders.Authorization, "Token ${token.trim()}")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            val responseBody = response.bodyAsText()
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val error = ListenBrainzApiException(
                    response.status.value,
                    errorMessage(response, responseBody)
                )
                logger?.invoke("submit-listens failed: ${error.message}")
                Result.failure(error)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.invoke("submit-listens failed: ${e.message}")
            Result.failure(e)
        }
    }

    private fun parseTokenResult(body: String): ListenBrainzTokenResult = runCatching {
        val root = json.parseToJsonElement(body).jsonObject
        val valid = root["valid"]?.jsonPrimitive?.booleanOrNull == true
        if (!valid) return@runCatching ListenBrainzTokenResult.Invalid
        val username = root["user_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        ListenBrainzTokenResult.Valid(ListenBrainzUser(username))
    }.getOrElse { ListenBrainzTokenResult.Failed(it.message) }

    private fun errorMessage(response: HttpResponse, body: String): String {
        val apiMessage = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return apiMessage?.takeIf { it.isNotBlank() }
            ?: "ListenBrainz error ${response.status.value}"
    }

    fun close() {
        if (ownsClient) {
            runCatching { http.close() }
        }
    }

    companion object {
        private const val REQUEST_TIMEOUT_MS = 12_000L
    }
}

private val HttpResponse.isSuccessful: Boolean
    get() = status.value in 200..299

private fun ScrobbleTrack.toMetadata(): TrackMetadata = TrackMetadata(
    artistName = artist.trim(),
    trackName = title.trim(),
    releaseName = album?.trim()?.takeIf { it.isNotEmpty() },
    additionalInfo = AdditionalInfo(
        durationMs = durationSeconds?.takeIf { it > 0 }?.let { it * 1000L },
        trackNumber = trackNumber?.takeIf { it > 0 },
        releaseArtistName = albumArtist?.trim()?.takeIf { it.isNotEmpty() }
    )
)

private fun ScrobbleTrack.toPayload(): ListenPayload = ListenPayload(
    trackMetadata = toMetadata()
)

private fun Scrobble.toPayload(): ListenPayload = ListenPayload(
    listenedAt = timestampSeconds,
    trackMetadata = track.toMetadata()
)

@Serializable
private data class SubmitListensRequest(
    @SerialName("listen_type") val listenType: String,
    val payload: List<ListenPayload>
)

@Serializable
private data class ListenPayload(
    @SerialName("listened_at") val listenedAt: Long? = null,
    @SerialName("track_metadata") val trackMetadata: TrackMetadata
)

@Serializable
private data class TrackMetadata(
    @SerialName("artist_name") val artistName: String,
    @SerialName("track_name") val trackName: String,
    @SerialName("release_name") val releaseName: String? = null,
    @SerialName("additional_info") val additionalInfo: AdditionalInfo? = null
)

@Serializable
private data class AdditionalInfo(
    @SerialName("duration_ms") val durationMs: Long? = null,
    @SerialName("tracknumber") val trackNumber: Int? = null,
    @SerialName("release_artist_name") val releaseArtistName: String? = null,
    @SerialName("submission_client") val submissionClient: String = ListenBrainzApi.CLIENT_NAME
)
