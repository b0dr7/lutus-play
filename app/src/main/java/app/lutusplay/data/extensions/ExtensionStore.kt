package app.lutusplay.data.extensions

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.lutusplay.data.lutusPlayDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class InstalledExtension(
    val id: String,
    val name: String,
    val version: String = "",
    val dexPath: String,
    val enabled: Boolean = true,
    val status: String = "",
)

class ExtensionStore(private val context: Context, private val json: Json) {

    private val key = stringPreferencesKey("cloudstream_extensions")

    val extensions: Flow<List<InstalledExtension>> = context.lutusPlayDataStore.data.map { preferences ->
        preferences[key]
            ?.let { runCatching { json.decodeFromString<List<InstalledExtension>>(it) }.getOrNull() }
            ?: emptyList()
    }

    suspend fun snapshot(): List<InstalledExtension> = extensions.first()

    suspend fun upsert(extension: InstalledExtension) = update { current ->
        current.filterNot { it.id == extension.id } + extension
    }

    suspend fun remove(id: String) = update { current -> current.filterNot { it.id == id } }

    suspend fun setEnabled(id: String, enabled: Boolean) = update { current ->
        current.map { if (it.id == id) it.copy(enabled = enabled) else it }
    }

    suspend fun setStatus(id: String, status: String) = update { current ->
        current.map { if (it.id == id) it.copy(status = status) else it }
    }

    private suspend fun update(transform: (List<InstalledExtension>) -> List<InstalledExtension>) {
        context.lutusPlayDataStore.edit { preferences ->
            val current = preferences[key]
                ?.let { runCatching { json.decodeFromString<List<InstalledExtension>>(it) }.getOrNull() }
                ?: emptyList()
            preferences[key] = json.encodeToString(transform(current))
        }
    }
}
