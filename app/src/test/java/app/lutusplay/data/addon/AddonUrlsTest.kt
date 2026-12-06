package app.lutusplay.data.addon

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddonUrlsTest {

    @Test
    fun `normalize adds scheme and manifest suffix`() {
        assertEquals(
            "https://addon.example.com/manifest.json",
            AddonUrls.normalize("addon.example.com"),
        )
        assertEquals(
            "https://addon.example.com/manifest.json",
            AddonUrls.normalize("https://addon.example.com/"),
        )
    }

    @Test
    fun `normalize keeps an explicit manifest url untouched`() {
        val url = "https://addon.example.com/configured/manifest.json?lang=en"
        assertEquals(url, AddonUrls.normalize(url))
    }

    @Test
    fun `catalog url encodes path segments and extras`() {
        val url = AddonUrls.catalogUrl(
            manifestUrl = "https://addon.example.com/manifest.json",
            type = "movie",
            catalogId = "top rated",
            extras = mapOf("search" to "night of the living dead", "skip" to "100"),
        )
        assertEquals(
            "https://addon.example.com/catalog/movie/top%20rated/search=night%20of%20the%20living%20dead&skip=100.json",
            url,
        )
    }

    @Test
    fun `manifest query is appended to every resource request`() {
        val manifest = "https://addon.example.com/manifest.json?lang=de"
        assertEquals(
            "https://addon.example.com/meta/movie/tt0000001.json?lang=de",
            AddonUrls.metaUrl(manifest, "movie", "tt0000001"),
        )
        assertEquals(
            "https://addon.example.com/stream/series/tt0000002%3A1%3A3.json?lang=de",
            AddonUrls.streamUrl(manifest, "series", "tt0000002:1:3"),
        )
    }

    @Test
    fun `manifest parsing understands string and object resources`() {
        val json = Json { ignoreUnknownKeys = true }
        val manifest = json.decodeFromString<AddonManifest>(
            """
            {
              "id": "com.example.catalog",
              "name": "Example Catalog",
              "version": "1.0.0",
              "types": ["movie", "series"],
              "resources": ["catalog", { "name": "meta", "types": ["movie"] }, "subtitles"],
              "catalogs": [
                { "type": "movie", "id": "classics", "name": "Classics", "extra": [{ "name": "search" }, { "name": "skip" }] }
              ]
            }
            """.trimIndent(),
        )

        assertEquals("Example Catalog", manifest.name)
        assertTrue(manifest.resourceNames.containsAll(listOf("catalog", "meta", "subtitles")))
        assertFalse(manifest.resourceNames.contains("stream"))
        val catalog = manifest.catalogs.single()
        assertTrue(catalog.isSearchable)
        assertFalse(catalog.requiresExtra)
        assertTrue(catalog.extraNames.contains("skip"))
    }

    @Test
    fun `required extras hide a catalog from home`() {
        val json = Json { ignoreUnknownKeys = true }
        val manifest = json.decodeFromString<AddonManifest>(
            """
            {
              "id": "x",
              "name": "X",
              "resources": ["catalog"],
              "catalogs": [
                { "type": "movie", "id": "search-only", "name": "Search", "extra": [{ "name": "search", "isRequired": true }] }
              ]
            }
            """.trimIndent(),
        )
        assertTrue(manifest.catalogs.single().requiresExtra)
    }
}
