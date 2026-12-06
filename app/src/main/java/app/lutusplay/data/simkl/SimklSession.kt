package app.lutusplay.data.simkl

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.lutusplay.data.lutusPlayDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Stores the Simkl access token and the user's tracking preference. */
class SimklSession(private val context: Context) {

    private val tokenKey = stringPreferencesKey("simkl_token")
    private val trackingKey = booleanPreferencesKey("simkl_tracking")
    private val userKey = stringPreferencesKey("simkl_user")

    val token: Flow<String?> = context.lutusPlayDataStore.data.map { it[tokenKey] }
    val trackingEnabled: Flow<Boolean> = context.lutusPlayDataStore.data.map { it[trackingKey] ?: true }
    val userName: Flow<String?> = context.lutusPlayDataStore.data.map { it[userKey] }

    suspend fun currentToken(): String? = token.first()
    suspend fun isTrackingEnabled(): Boolean = trackingEnabled.first()

    suspend fun saveToken(token: String, user: String? = null) {
        context.lutusPlayDataStore.edit { preferences ->
            preferences[tokenKey] = token
            if (user != null) preferences[userKey] = user
        }
    }

    suspend fun setTrackingEnabled(enabled: Boolean) {
        context.lutusPlayDataStore.edit { preferences -> preferences[trackingKey] = enabled }
    }

    suspend fun clear() {
        context.lutusPlayDataStore.edit { preferences ->
            preferences.remove(tokenKey)
            preferences.remove(userKey)
        }
    }
}
