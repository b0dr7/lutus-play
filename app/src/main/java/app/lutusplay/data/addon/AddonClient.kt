package app.lutusplay.data.addon

import app.lutusplay.core.HttpClient
import app.lutusplay.data.model.Episode
import app.lutusplay.data.model.MetaItem
import app.lutusplay.data.model.MetaPreview
import app.lutusplay.data.model.StreamBundle
import app.lutusplay.data.model.StreamItem
import app.lutusplay.data.model.Subtitle
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/** Talks the Stremio/Nuvio addon protocol. Stateless: the manifest carries the base URL. */
class AddonClient(private val http: HttpClient, private val json: Json) {

    suspend fun fetchManifest(url: String): AddonManifest {
        val normalized = AddonUrls.normalize(url)
        val body = http.get(normalized, mapOf("Accept" to "application/json"))
        return json.decodeFromString<AddonManifest>(body)
    }

    suspend fun catalog(
        installed: InstalledAddon,
        catalog: AddonCatalog,
        extras: Map<String, String> = emptyMap(),
    ): List<MetaPreview> {
        if (!installed.enabled) return emptyList()
        val url = AddonUrls.catalogUrl(installed.url, catalog.type, catalog.id, extras)
        val body = http.get(url, mapOf("Accept" to "application/json"))
        val response = json.decodeFromString<CatalogResponse>(body)
        return response.metas.filter { it.id.isNotBlank() }
    }

    suspend fun meta(installed: InstalledAddon, type: String, id: String): MetaItem? {
        if (!installed.enabled) return null
        val url = AddonUrls.metaUrl(installed.url, type, id)
        return runCatching {
            val body = http.get(url, mapOf("Accept" to "application/json"))
            json.decodeFromString<MetaResponse>(body).meta
        }.getOrNull()
    }

    suspend fun streams(installed: InstalledAddon, type: String, id: String): List<StreamItem> {
        if (!installed.enabled) return emptyList()
        val url = AddonUrls.streamUrl(installed.url, type, id)
        return runCatching {
            val body = http.get(url, mapOf("Accept" to "application/json"))
            json.decodeFromString<StreamResponse>(body)
                .streams
                .filter { it.url != null || it.externalUrl != null || it.ytId != null }
        }.getOrDefault(emptyList())
    }

    suspend fun subtitles(installed: InstalledAddon, type: String, id: String): List<Subtitle> {
        if (!installed.enabled) return emptyList()
        val url = AddonUrls.subtitlesUrl(installed.url, type, id)
        return runCatching {
            val body = http.get(url, mapOf("Accept" to "application/json"))
            json.decodeFromString<SubtitleResponse>(body).subtitles.filter { it.url.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    suspend fun bundles(installed: InstalledAddon, type: String, id: String): StreamBundle =
        StreamBundle(installed.manifest.name, streams(installed, type, id))

    /** Nuvio-style rich episode metadata plus Stremio `videos`. */
    fun episodesOf(meta: MetaItem): List<Episode> = meta.videos
        .filter { it.id.isNotBlank() }
        .sortedWith(compareBy({ it.season }, { it.episode }))

    @Serializable
    internal data class CatalogResponse(val metas: List<MetaPreview> = emptyList())

    @Serializable
    internal data class MetaResponse(val meta: MetaItem? = null)

    @Serializable
    internal data class StreamResponse(
        val streams: List<StreamItem> = emptyList(),
        @SerialName("cacheMaxAge") val cacheMaxAge: Long? = null,
    )

    @Serializable
    internal data class SubtitleResponse(val subtitles: List<Subtitle> = emptyList())
}
