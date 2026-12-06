package app.lutusplay.data.addon

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.lutusplay.data.lutusPlayDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Installed addons, persisted as JSON in DataStore. */
class AddonStore(private val context: Context, private val json: Json) {

    private val key = stringPreferencesKey("installed_addons")

    val addons: Flow<List<InstalledAddon>> = context.lutusPlayDataStore.data.map { preferences ->
        decode(preferences[key])
    }

    suspend fun snapshot(): List<InstalledAddon> = addons.first()

    suspend fun install(manifestUrl: String, manifest: AddonManifest) {
        val normalized = AddonUrls.normalize(manifestUrl)
        update { current ->
            current.filterNot { it.url == normalized } + InstalledAddon(url = normalized, manifest = manifest)
        }
    }

    suspend fun remove(url: String) = update { current -> current.filterNot { it.url == url } }

    suspend fun setEnabled(url: String, enabled: Boolean) = update { current ->
        current.map { if (it.url == url) it.copy(enabled = enabled) else it }
    }

    suspend fun move(from: Int, to: Int) = update { current ->
        if (from !in current.indices || to !in current.indices) {
            current
        } else {
            current.toMutableList().apply { add(to, removeAt(from)) }
        }
    }

    private fun decode(raw: String?): List<InstalledAddon> = raw
        ?.let { runCatching { json.decodeFromString<List<InstalledAddon>>(it) }.getOrNull() }
        ?: emptyList()

    private suspend fun update(transform: (List<InstalledAddon>) -> List<InstalledAddon>) {
        context.lutusPlayDataStore.edit { preferences ->
            val updated = transform(decode(preferences[key]))
            preferences[key] = json.encodeToString(updated)
        }
    }
}
