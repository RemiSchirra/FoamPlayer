package com.foamplayer.scrobble.listenbrainz

import com.foamplayer.scrobble.Scrobble
import com.foamplayer.scrobble.ScrobbleTrack
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenBrainzClientTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @Test
    fun `validate token returns the account name`() = runTest {
        val engine = MockEngine { request ->
            assertEquals(
                "Token secret-token",
                request.headers[HttpHeaders.Authorization]
            )
            respond(
                content = """{"code":200,"valid":true,"user_name":"alice"}""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders
            )
        }
        val client = ListenBrainzClient(httpClient = HttpClient(engine))

        val result = client.validateToken("secret-token")

        assertEquals(ListenBrainzTokenResult.Valid(ListenBrainzUser("alice")), result)
    }

    @Test
    fun `validate token reports an invalid token`() = runTest {
        val engine = MockEngine {
            respond(
                content = """{"code":200,"valid":false}""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders
            )
        }
        val client = ListenBrainzClient(httpClient = HttpClient(engine))

        assertEquals(ListenBrainzTokenResult.Invalid, client.validateToken("nope"))
    }

    @Test
    fun `submit listen sends a single listen with metadata`() = runTest {
        var body = ""
        val engine = MockEngine { request ->
            body = (request.body as TextContent).text
            respond(content = "{}", status = HttpStatusCode.OK, headers = jsonHeaders)
        }
        val client = ListenBrainzClient(httpClient = HttpClient(engine))

        val result = client.submitListen(
            "token",
            Scrobble(
                track = ScrobbleTrack(
                    artist = "Artist",
                    title = "Title",
                    album = "Album",
                    durationSeconds = 210
                ),
                timestampSeconds = 1_700_000_000L
            )
        )

        assertTrue(result.isSuccess)
        assertTrue(body.contains("\"listen_type\":\"single\""))
        assertTrue(body.contains("\"listened_at\":1700000000"))
        assertTrue(body.contains("\"artist_name\":\"Artist\""))
        assertTrue(body.contains("\"track_name\":\"Title\""))
        assertTrue(body.contains("\"release_name\":\"Album\""))
        assertTrue(body.contains("\"duration_ms\":210000"))
        assertTrue(body.contains("\"submission_client\":\"FoamPlayer\""))
    }

    @Test
    fun `playing now omits the listened timestamp`() = runTest {
        var body = ""
        val engine = MockEngine { request ->
            body = (request.body as TextContent).text
            respond(content = "{}", status = HttpStatusCode.OK, headers = jsonHeaders)
        }
        val client = ListenBrainzClient(httpClient = HttpClient(engine))

        client.updateNowPlaying("token", ScrobbleTrack(artist = "A", title = "T"))

        assertTrue(body.contains("\"listen_type\":\"playing_now\""))
        assertTrue(!body.contains("listened_at"))
    }

    @Test
    fun `unauthorized response is reported as an authentication error`() = runTest {
        val engine = MockEngine {
            respond(
                content = """{"code":401,"error":"Invalid authorization token."}""",
                status = HttpStatusCode.Unauthorized,
                headers = jsonHeaders
            )
        }
        val client = ListenBrainzClient(httpClient = HttpClient(engine))

        val error = client.submitListen(
            "token",
            Scrobble(
                track = ScrobbleTrack(artist = "A", title = "T"),
                timestampSeconds = 1_700_000_000L
            )
        ).exceptionOrNull()

        assertTrue(error is ListenBrainzApiException)
        assertTrue((error as ListenBrainzApiException).isUnauthorized)
    }
}
