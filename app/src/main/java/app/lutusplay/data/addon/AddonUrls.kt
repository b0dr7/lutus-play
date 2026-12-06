package app.lutusplay.data.addon

import java.net.URLEncoder

/**
 * URL construction for the Stremio/Nuvio addon protocol. Pure functions so the
 * behaviour can be unit tested without an emulator.
 *
 * The manifest URL is the addon's base: everything after the trailing
 * `manifest.json` is dropped, and any query string on the manifest URL is
 * appended to every resource request (how configured addons carry their options).
 */
object AddonUrls {

    private const val MANIFEST_SUFFIX = "/manifest.json"

    fun normalize(input: String): String {
        var value = input.trim()
        if (value.isEmpty()) return value
        if (!value.startsWith("http://", ignoreCase = true) &&
            !value.startsWith("https://", ignoreCase = true)
        ) {
            value = "https://$value"
        }
        val withoutFragment = value.substringBefore('#')
        return if (withoutFragment.contains("manifest.json", ignoreCase = true)) {
            withoutFragment
        } else {
            withoutFragment.trimEnd('/') + MANIFEST_SUFFIX
        }
    }

    /** Base URL (no trailing slash, no query) and the manifest query string, if any. */
    fun split(manifestUrl: String): Pair<String, String> {
        val query = manifestUrl.substringAfter('?', "")
        val path = manifestUrl.substringBefore('?')
        val base = if (path.contains("manifest.json", ignoreCase = true)) {
            path.substringBeforeLast("manifest.json").trimEnd('/')
        } else {
            path.trimEnd('/')
        }
        val normalizedBase = when {
            base.isEmpty() -> path
            !base.startsWith("http", ignoreCase = true) -> "https://$base"
            else -> base
        }
        return normalizedBase to query
    }

    fun base(manifestUrl: String): String = split(manifestUrl).first

    fun withQuery(url: String, manifestUrl: String): String {
        val query = split(manifestUrl).second
        if (query.isBlank()) return url
        return if (url.contains('?')) "$url&$query" else "$url?$query"
    }

    fun catalogUrl(
        manifestUrl: String,
        type: String,
        catalogId: String,
        extras: Map<String, String> = emptyMap(),
    ): String {
        val base = base(manifestUrl)
        val encodedType = encodePath(type)
        val encodedId = encodePath(catalogId)
        val extraSegment = encodeExtras(extras)
        val path = if (extraSegment.isEmpty()) {
            "$base/catalog/$encodedType/$encodedId.json"
        } else {
            "$base/catalog/$encodedType/$encodedId/$extraSegment.json"
        }
        return withQuery(path, manifestUrl)
    }

    fun metaUrl(manifestUrl: String, type: String, id: String): String =
        withQuery("${base(manifestUrl)}/meta/${encodePath(type)}/${encodePath(id)}.json", manifestUrl)

    fun streamUrl(manifestUrl: String, type: String, id: String): String =
        withQuery("${base(manifestUrl)}/stream/${encodePath(type)}/${encodePath(id)}.json", manifestUrl)

    fun subtitlesUrl(
        manifestUrl: String,
        type: String,
        id: String,
        extras: Map<String, String> = emptyMap(),
    ): String {
        val base = base(manifestUrl)
        val extraSegment = encodeExtras(extras)
        val path = if (extraSegment.isEmpty()) {
            "$base/subtitles/${encodePath(type)}/${encodePath(id)}.json"
        } else {
            "$base/subtitles/${encodePath(type)}/${encodePath(id)}/$extraSegment.json"
        }
        return withQuery(path, manifestUrl)
    }

    fun encodeExtras(extras: Map<String, String>): String = extras.entries
        .filter { it.value.isNotBlank() }
        .joinToString("&") { (name, value) -> "$name=${encodeValue(value)}" }

    fun encodePath(value: String): String = encodeValue(value)

    private fun encodeValue(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
