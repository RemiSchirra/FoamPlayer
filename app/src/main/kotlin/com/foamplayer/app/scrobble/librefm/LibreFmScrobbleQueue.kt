package com.foamplayer.app.scrobble.librefm

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.foamplayer.app.scrobble.ScrobbleQueue
import com.foamplayer.app.scrobble.ScrobbleStore
import com.foamplayer.scrobble.Scrobble
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/** Libre.fm's own offline scrobble backlog. */
@Singleton
class LibreFmScrobbleQueue @Inject constructor(
    dataStore: DataStore<Preferences>
) : ScrobbleStore {
    private val queue = ScrobbleQueue(dataStore, STORAGE_KEY)

    override val pending: Flow<List<Scrobble>> get() = queue.pending

    override suspend fun enqueue(scrobble: Scrobble) = queue.enqueue(scrobble)

    override suspend fun enqueueAll(scrobbles: List<Scrobble>) = queue.enqueueAll(scrobbles)

    override suspend fun removeAll(scrobbles: List<Scrobble>) = queue.removeAll(scrobbles)

    companion object {
        private const val STORAGE_KEY = "librefm_pending_scrobbles"

        /** Upper bound for the offline backlog, oldest entries dropped beyond it. */
        const val MAX_PENDING_SCROBBLES = ScrobbleQueue.MAX_PENDING_SCROBBLES
    }
}
