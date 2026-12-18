package com.foamplayer.scrobble.librefm

import com.foamplayer.scrobble.lastfm.LastFmSession
import com.foamplayer.scrobble.lastfm.LastFmSessionResult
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

class LibreFmClientTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @Test
    fun `authorization token is requested from libre fm`() = runTest {
        var url = ""
        var body = ""
        val engine = MockEngine { request ->
            url = request.url.toString()
            body = (request.body as TextContent).text
            respond(
                content = """{"token":"pending-token"}""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders
            )
        }
        val client = LibreFmClient(httpClient = HttpClient(engine))

        val authorization = client.createAuthorizationSession().getOrThrow()

        assertTrue(url.startsWith(LibreFmApi.BASE_URL))
        assertTrue(body.contains("method=auth.getToken"))
        assertTrue(body.contains("api_key=${LibreFmApi.API_KEY}"))
        assertEquals("pending-token", authorization.token)
        assertTrue(authorization.authorizationUrl.startsWith(LibreFmApi.AUTH_PAGE_URL))
    }

    @Test
    fun `session approval returns the libre fm account`() = runTest {
        val engine = MockEngine {
            respond(
                content = """{"session":{"name":"alice","key":"session-key","subscriber":0}}""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders
            )
        }
        val client = LibreFmClient(httpClient = HttpClient(engine))

        val result = client.fetchSession("pending-token")

        assertEquals(
            LastFmSessionResult.Authorized(
                LastFmSession(username = "alice", sessionKey = "session-key")
            ),
            result
        )
    }

    @Test
    fun `client is always configured`() {
        val client = LibreFmClient()
        try {
            assertTrue(client.isConfigured)
        } finally {
            client.close()
        }
    }
}
