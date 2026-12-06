package app.lutusplay.data.playback

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.lutusplay.data.lutusPlayDataStore
import app.lutusplay.data.model.MetaPreview
import app.lutusplay.data.model.PlaybackTarget
import app.lutusplay.data.model.Subtitle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Everything the player screen needs, handed over in-process. */
data class PlaybackRequest(
    val url: String,
    val title: String,
    val subtitle: String? = null,
    val poster: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<Subtitle> = emptyList(),
    val target: PlaybackTarget? = null,
)

object PlaybackHandoff {
    @Volatile
    var current: PlaybackRequest? = null
}

@Serializable
data class ProgressEntry(
    val id: String,
    val type: String,
    val title: String,
    val poster: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val updatedAt: Long = 0,
) {
    val fraction: Float get() = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs)
}

@Serializable
private data class ProgressList(val entries: List<ProgressEntry> = emptyList())

/** Local continue-watching shelf, newest first. */
class ProgressStore(private val context: Context, private val json: Json) {

    private val key = stringPreferencesKey("continue_watching")

    val entries: Flow<List<ProgressEntry>> = context.lutusPlayDataStore.data.map { preferences ->
        val raw = preferences[key] ?: return@map emptyList()
        runCatching { json.decodeFromString<ProgressList>(raw).entries }.getOrDefault(emptyList())
    }

    suspend fun record(entry: ProgressEntry) {
        context.lutusPlayDataStore.edit { preferences ->
            val current = preferences[key]
                ?.let { runCatching { json.decodeFromString<ProgressList>(it).entries }.getOrNull() }
                ?: emptyList()
            val updated = (listOf(entry) + current.filterNot { it.id == entry.id })
                .sortedByDescending { it.updatedAt }
                .take(MAX_ENTRIES)
            preferences[key] = json.encodeToString(ProgressList(updated))
        }
    }

    suspend fun remove(id: String) {
        context.lutusPlayDataStore.edit { preferences ->
            val current = preferences[key]
                ?.let { runCatching { json.decodeFromString<ProgressList>(it).entries }.getOrNull() }
                ?: emptyList()
            preferences[key] = json.encodeToString(ProgressList(current.filterNot { it.id == id }))
        }
    }

    private companion object {
        const val MAX_ENTRIES = 40
    }
}

fun MetaPreview.toTarget(season: Int? = null, episode: Int? = null, episodeTitle: String? = null) =
    PlaybackTarget(
        type = type,
        id = id,
        title = name,
        year = year?.toIntOrNull(),
        season = season,
        episode = episode,
        episodeTitle = episodeTitle,
    )
