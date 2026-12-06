package app.lutusplay.data.simkl

import app.lutusplay.core.HttpClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.net.URLEncoder

data class SimklCredentials(
    val clientId: String,
    val appName: String = "lutusplay",
    val appVersion: String = "1.0.0",
)

@Serializable
data class SimklPin(
    val result: String? = null,
    @SerialName("user_code") val userCode: String? = null,
    @SerialName("device_code") val deviceCode: String? = null,
    @SerialName("verification_uri") val verificationUri: String? = null,
    @SerialName("expires_in") val expiresIn: Int? = null,
    val interval: Int? = null,
    @SerialName("access_token") val accessToken: String? = null,
    val message: String? = null,
)

@Serializable
data class SimklIds(
    val imdb: String? = null,
    val tmdb: Long? = null,
    val tvdb: Long? = null,
    val simkl: Long? = null,
)

@Serializable
data class SimklMovie(
    val title: String? = null,
    val year: Int? = null,
    val ids: SimklIds = SimklIds(),
)

@Serializable
data class SimklShow(
    val title: String? = null,
    val year: Int? = null,
    val ids: SimklIds = SimklIds(),
)

@Serializable
data class SimklEpisode(
    val season: Int = 1,
    val number: Int = 1,
    val title: String? = null,
)

@Serializable
data class SimklScrobbleBody(
    val movie: SimklMovie? = null,
    val show: SimklShow? = null,
    val episode: SimklEpisode? = null,
    val progress: Double? = null,
)

@Serializable
data class SimklHistoryBody(
    val movies: List<SimklHistoryMovie> = emptyList(),
    val shows: List<SimklHistoryShow> = emptyList(),
)

@Serializable
data class SimklHistoryMovie(val ids: SimklIds = SimklIds(), val title: String? = null, val year: Int? = null)

@Serializable
data class SimklHistoryShow(
    val ids: SimklIds = SimklIds(),
    val title: String? = null,
    val year: Int? = null,
    val seasons: List<SimklHistorySeason> = emptyList(),
)

@Serializable
data class SimklHistorySeason(val number: Int = 1, val episodes: List<SimklHistoryEpisode> = emptyList())

@Serializable
data class SimklHistoryEpisode(val number: Int = 1)

/**
 * Simkl API client.
 *
 * Every request carries `client_id`, `app-name` and `app-version`, as the API
 * requires. Authentication uses the PIN (device) flow so the app needs no
 * redirect URI: the user enters a short code at simkl.com/pin.
 */
class SimklClient(
    private val http: HttpClient,
    private val json: Json,
    private val credentials: SimklCredentials,
) {

    val isConfigured: Boolean get() = credentials.clientId.isNotBlank()

    private val appParams: String
        get() = "client_id=${encode(credentials.clientId)}" +
            "&app-name=${encode(credentials.appName)}" +
            "&app-version=${encode(credentials.appVersion)}"

    fun verificationUrl(pin: SimklPin): String =
        pin.verificationUri ?: "https://simkl.com/pin"

    suspend fun requestPin(): SimklPin {
        require(isConfigured) { "Simkl client id is not configured" }
        val body = http.get("$API/oauth/pin?$appParams")
        return json.decodeFromString<SimklPin>(body)
    }

    suspend fun pollPin(code: String): SimklPin {
        val body = http.get("$API/oauth/pin/${encode(code)}?$appParams")
        return json.decodeFromString<SimklPin>(body)
    }

    suspend fun scrobble(
        token: String,
        action: String,
        body: SimklScrobbleBody,
    ): String = http.postJson(
        "$API/scrobble/$action?$appParams",
        json.encodeToString(SimklScrobbleBody.serializer(), body),
        authHeader(token),
    )

    suspend fun checkin(token: String, body: SimklScrobbleBody): String = http.postJson(
        "$API/scrobble/checkin?allow_rewatch=yes&$appParams",
        json.encodeToString(SimklScrobbleBody.serializer(), body),
        authHeader(token),
    )

    suspend fun addToHistory(token: String, body: SimklHistoryBody): String = http.postJson(
        "$API/sync/history?$appParams",
        json.encodeToString(SimklHistoryBody.serializer(), body),
        authHeader(token),
    )

    /**
     * `POST /sync/add-to-list` with `to: "plantowatch"`. The body shape differs from
     * the history body, so it is built directly instead of through a model.
     */
    suspend fun addToWatchlist(
        token: String,
        ids: SimklIds,
        title: String?,
        year: Int?,
    ): String {
        val idObject = buildJsonObject {
            ids.imdb?.let { put("imdb", it) }
            ids.tmdb?.let { put("tmdb", it) }
            ids.tvdb?.let { put("tvdb", it) }
            ids.simkl?.let { put("simkl", it) }
        }
        val item = buildJsonObject {
            put("to", "plantowatch")
            title?.let { put("title", it) }
            year?.let { put("year", it) }
            put("ids", idObject)
        }
        val body = buildJsonObject { putJsonArray("movies") { add(item) } }.toString()
        return http.postJson("$API/sync/add-to-list?$appParams", body, authHeader(token))
    }

    private fun authHeader(token: String) = mapOf(
        "Authorization" to "Bearer $token",
        "Content-Type" to "application/json",
    )

    companion object {
        const val API = "https://api.simkl.com"
        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
