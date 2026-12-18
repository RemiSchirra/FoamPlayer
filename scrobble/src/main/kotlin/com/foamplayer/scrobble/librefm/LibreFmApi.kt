package com.foamplayer.scrobble.librefm

/**
 * Endpoints of Libre.fm's GNU FM API. It is wire-compatible with the Last.fm
 * 2.0 API (same methods, same MD5 request signature), so [LibreFmClient]
 * reuses the Last.fm client with these endpoints.
 *
 * GNU FM does not issue per-app API accounts: it only checks that the API key
 * and the signature are 32 characters long, which is why the constants below
 * are fixed and shared by every client.
 */
object LibreFmApi {
    const val BASE_URL = "https://libre.fm/2.0/"
    const val AUTH_PAGE_URL = "https://libre.fm/api/auth/"

    /** The user's public profile page on the Libre.fm website. */
    fun profileUrl(username: String): String = "https://libre.fm/user/$username"

    /** Fixed 32-character API key accepted by GNU FM. */
    const val API_KEY = "foamplayer0000000000000000000000"

    /** Fixed 32-character shared secret; GNU FM does not validate its value. */
    const val API_SECRET = "foamplayer0000000000000000000000"
}
