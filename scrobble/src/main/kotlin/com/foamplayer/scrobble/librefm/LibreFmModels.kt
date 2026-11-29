package com.foamplayer.scrobble.librefm

import com.foamplayer.scrobble.lastfm.LastFmAuthorizationSession
import com.foamplayer.scrobble.lastfm.LastFmSession

/**
 * Libre.fm uses the same authorization/session shapes as Last.fm because both
 * speak the same 2.0 API. The aliases keep Libre.fm call sites readable.
 *
 * Session polling returns the shared `LastFmSessionResult`; Kotlin does not
 * allow reaching its nested cases through a type alias, so there is none.
 */
typealias LibreFmSession = LastFmSession
typealias LibreFmAuthorizationSession = LastFmAuthorizationSession
