package com.lagradost.cloudstream3

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.concurrent.TimeUnit

/*
 * A small, source-compatible subset of the CloudStream provider API.
 *
 * CloudStream extensions are compiled against `com.lagradost.cloudstream3`, so a
 * host that wants to run them has to provide the same fully qualified names.
 * This shim covers the surface simple providers use (MainAPI, app/Requests,
 * ExtractorLink, SubtitleFile, the Search/Load/Home responses, jsoup parsing).
 * It is NOT the real CloudStream library: extensions that reach into deeper
 * CloudStream internals (its extractor registry, Injekt, its plugin manifest,
 * TV-specific helpers) will fail to link and are reported as unsupported
 * instead of crashing the app.
 */

enum class TvType {
    Movie, TvSeries, Anime, Cartoon, Documentary, AsianDrama, Live, NSFW, Others
}

enum class Qualities(val value: Int) {
    Unknown(0), P360(360), P480(480), P720(720), P1080(1080), P1440(1440), P2160(2160)
}

enum class ExtractorLinkType { VIDEO, M3U8, DASH, MP4, TORRENT, MAGNET, OTHER }

open class SearchResponse(
    open val name: String,
    open val url: String,
    open val apiName: String? = null,
    open var type: TvType? = null,
    open var posterUrl: String? = null,
    open var year: Int? = null,
    open var id: Int? = null,
    open var rating: Int? = null,
)

open class HomeResponse(val name: String, val list: List<SearchResponse>)

open class HomePageResponse(val items: List<HomeResponse>)

open class MainPageRequest(val name: String, val data: String, val hasNext: Boolean = false)

open class Episode(
    open val name: String? = null,
    open val data: String? = null,
    open var season: Int? = null,
    open var episode: Int? = null,
    open var posterUrl: String? = null,
    open var rating: Int? = null,
    open var description: String? = null,
)

open class LoadResponse(
    open val name: String,
    open val url: String,
    open val apiName: String? = null,
    open var type: TvType? = null,
    open var posterUrl: String? = null,
    open var year: Int? = null,
    open var plot: String? = null,
    open var episodes: List<Episode>? = null,
    open var tags: List<String>? = null,
    open var duration: Int? = null,
    open var rating: Int? = null,
    open var comingSoon: Boolean? = null,
    open var recommendations: List<SearchResponse>? = null,
)

class SubtitleFile(val lang: String, val url: String)

class ExtractorLink(
    val source: String,
    val name: String,
    val url: String,
    val referer: String = "",
    val quality: Int = 0,
    val headers: Map<String, String> = emptyMap(),
    val isM3u8: Boolean = false,
    val type: ExtractorLinkType = ExtractorLinkType.VIDEO,
)

/** HTTP result with a parsed jsoup document, as CloudStream providers expect. */
class Response(
    val url: String,
    val text: String,
    val code: Int = 200,
) {
    val document: Document by lazy { Jsoup.parse(text, url) }
}

open class Requests {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        params: Map<String, String> = emptyMap(),
    ): Response = withContext(Dispatchers.IO) {
        val target = if (params.isEmpty()) url else {
            val query = params.entries.joinToString("&") { "${it.key}=${it.value}" }
            if (url.contains('?')) "$url&$query" else "$url?$query"
        }
        val builder = Request.Builder().url(target).header("User-Agent", USER_AGENT)
        if (!referer.isNullOrBlank()) builder.header("Referer", referer)
        headers.forEach { (name, value) -> builder.header(name, value) }
        client.newCall(builder.build()).execute().use { response ->
            Response(response.request.url.toString(), response.body?.string().orEmpty(), response.code)
        }
    }

    suspend fun post(
        url: String,
        data: Map<String, String> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
    ): Response = withContext(Dispatchers.IO) {
        val body = okhttp3.FormBody.Builder().apply {
            data.forEach { (name, value) -> add(name, value) }
        }.build()
        val builder = Request.Builder().url(url).header("User-Agent", USER_AGENT).post(body)
        if (!referer.isNullOrBlank()) builder.header("Referer", referer)
        headers.forEach { (name, value) -> builder.header(name, value) }
        client.newCall(builder.build()).execute().use { response ->
            Response(response.request.url.toString(), response.body?.string().orEmpty(), response.code)
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    }
}

/** Global HTTP helper, matching CloudStream's `app`. */
val app: Requests = Requests()

fun fixUrl(url: String, baseUrl: String): String {
    if (url.startsWith("http://", true) || url.startsWith("https://", true)) return url
    val base = baseUrl.trimEnd('/')
    return when {
        url.startsWith("//") -> "https:$url"
        url.startsWith("/") -> "$base$url"
        url.isBlank() -> base
        else -> "$base/$url"
    }
}

fun fixUrlNull(url: String?, baseUrl: String): String? =
    url?.takeIf { it.isNotBlank() }?.let { fixUrl(it, baseUrl) }

abstract class MainAPI {

    abstract var name: String
    abstract var mainUrl: String

    open var lang: String = "en"
    open var supportedTypes: Set<TvType> = setOf(TvType.Movie, TvType.TvSeries)

    open suspend fun getMainPage(page: Int = 1, request: MainPageRequest? = null): HomePageResponse? = null

    open suspend fun search(query: String): List<SearchResponse>? = null

    open suspend fun quickSearch(query: String): List<SearchResponse>? = null

    open suspend fun load(url: String): LoadResponse? = null

    open suspend fun loadLinks(
        data: String,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ): Boolean = false

    open suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ): Boolean = false

    fun newMovieSearchResponse(name: String, url: String, type: TvType = TvType.Movie): SearchResponse =
        SearchResponse(name = name, url = url, apiName = this.name, type = type)

    fun newTvSeriesSearchResponse(name: String, url: String, type: TvType = TvType.TvSeries): SearchResponse =
        SearchResponse(name = name, url = url, apiName = this.name, type = type)

    fun newMovieLoadResponse(
        name: String,
        url: String,
        type: TvType,
        dataUrl: String,
    ): LoadResponse = LoadResponse(name = name, url = dataUrl, apiName = this.name, type = type)

    fun newTvSeriesLoadResponse(
        name: String,
        url: String,
        type: TvType,
        episodes: List<Episode>,
    ): LoadResponse = LoadResponse(
        name = name,
        url = url,
        apiName = this.name,
        type = type,
        episodes = episodes,
    )

    fun newEpisode(
        data: String? = null,
        name: String,
        season: Int,
        episode: Int,
        posterUrl: String? = null,
    ): Episode = Episode(name = name, data = data, season = season, episode = episode, posterUrl = posterUrl)
}
