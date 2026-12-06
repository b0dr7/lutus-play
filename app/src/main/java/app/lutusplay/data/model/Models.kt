package app.lutusplay.data.model

import kotlinx.serialization.Serializable

/** A catalog entry or search hit, as sent by a Stremio/Nuvio style addon. */
@Serializable
data class MetaPreview(
    val id: String,
    val type: String = "movie",
    val name: String = "",
    val poster: String? = null,
    val landscapePoster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val genres: List<String> = emptyList(),
    val runtime: String? = null,
    val imdbRating: String? = null,
) {
    val year: String? get() = releaseInfo?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
}

@Serializable
data class MetaItem(
    val id: String,
    val type: String = "movie",
    val name: String = "",
    val poster: String? = null,
    val landscapePoster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val released: String? = null,
    val runtime: String? = null,
    val genres: List<String> = emptyList(),
    val imdbRating: String? = null,
    val videos: List<Episode> = emptyList(),
    val trailers: List<Trailer> = emptyList(),
) {
    val year: String? get() = releaseInfo?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
}

@Serializable
data class Episode(
    val id: String,
    val title: String = "",
    val season: Int = 0,
    val episode: Int = 0,
    val thumbnail: String? = null,
    val overview: String? = null,
    val released: String? = null,
    val runtime: String? = null,
    val available: Boolean = true,
)

@Serializable
data class Trailer(val source: String, val type: String = "Trailer")

@Serializable
data class Subtitle(
    val id: String? = null,
    val url: String = "",
    val lang: String = "eng",
    val label: String? = null,
)

@Serializable
data class StreamItem(
    val name: String? = null,
    val title: String? = null,
    val description: String? = null,
    val url: String? = null,
    val externalUrl: String? = null,
    val ytId: String? = null,
    val infoHash: String? = null,
    val subtitles: List<Subtitle> = emptyList(),
    val behaviorHints: StreamHints? = null,
) {
    val playableUrl: String? get() = url ?: ytId?.let { "https://www.youtube.com/watch?v=$it" }
    val displayTitle: String get() = title ?: description ?: url ?: externalUrl ?: "Stream"
}

@Serializable
data class StreamHints(
    val filename: String? = null,
    val bingeGroup: String? = null,
    val videoSize: Long? = null,
    val videoHash: String? = null,
    val proxyHeaders: ProxyHeaders? = null,
)

@Serializable
data class ProxyHeaders(val request: Map<String, String> = emptyMap())

/** A row of the home screen: one catalog from one addon. */
data class HomeRow(
    val key: String,
    val title: String,
    val addonName: String,
    val items: List<MetaPreview>,
)

/** Identifies the title being played, for the tracker. */
data class PlaybackTarget(
    val type: String,
    val id: String,
    val title: String,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
)

data class StreamBundle(
    val addonName: String,
    val items: List<StreamItem>,
)
