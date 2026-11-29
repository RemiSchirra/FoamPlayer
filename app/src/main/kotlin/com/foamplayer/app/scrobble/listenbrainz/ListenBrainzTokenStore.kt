package com.foamplayer.app.scrobble.listenbrainz

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** A connected ListenBrainz account: user token plus the resolved username. */
data class ListenBrainzAccount(
    val token: String,
    val username: String
)

/** Persists the ListenBrainz user token and account name in the app DataStore. */
@Singleton
class ListenBrainzTokenStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {

    val account: Flow<ListenBrainzAccount?> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> preferences.toAccount() }

    suspend fun save(token: String, username: String) {
        dataStore.edit { preferences ->
            preferences[KEY_TOKEN] = token.trim()
            preferences[KEY_USERNAME] = username.trim()
        }
    }

    suspend fun clear() {
        dataStore.edit { preferences ->
            preferences.remove(KEY_TOKEN)
            preferences.remove(KEY_USERNAME)
        }
    }

    private fun Preferences.toAccount(): ListenBrainzAccount? {
        val token = this[KEY_TOKEN]?.takeIf { it.isNotBlank() } ?: return null
        return ListenBrainzAccount(
            token = token,
            username = this[KEY_USERNAME].orEmpty()
        )
    }

    companion object {
        private val KEY_TOKEN = stringPreferencesKey("listenbrainz_token")
        private val KEY_USERNAME = stringPreferencesKey("listenbrainz_username")
    }
}
