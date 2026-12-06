package app.lutusplay.data.catalog

import app.lutusplay.data.addon.AddonClient
import app.lutusplay.data.addon.AddonStore
import app.lutusplay.data.addon.InstalledAddon
import app.lutusplay.data.model.HomeRow
import app.lutusplay.data.model.MetaItem
import app.lutusplay.data.model.MetaPreview
import app.lutusplay.data.model.StreamBundle
import app.lutusplay.data.model.StreamItem
import app.lutusplay.data.model.Subtitle
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

/** Fans requests out over the installed addons and merges the results. */
class CatalogRepository(
    private val addonStore: AddonStore,
    private val addonClient: AddonClient,
) {

    suspend fun installed(): List<InstalledAddon> = addonStore.addons.first()

    suspend fun homeRows(perRow: Int = 30): List<HomeRow> = coroutineScope {
        val addons = installed().filter { it.enabled }
        val jobs = addons.flatMap { addon ->
            addon.manifest.catalogs.mapNotNull { catalog ->
                val visible = catalog.showInHome != false
                val searchableOnly = catalog.requiresExtra || catalog.isSearchable
                if (!visible || searchableOnly) return@mapNotNull null
                async {
                    runCatching {
                        HomeRow(
                            key = "${addon.url}#${catalog.type}/${catalog.id}",
                            title = catalog.name.ifBlank { catalog.id },
                            addonName = addon.manifest.name,
                            items = addonClient.catalog(addon, catalog).take(perRow),
                        )
                    }.getOrNull()
                }
            }
        }
        jobs.awaitAll()
            .filterNotNull()
            .filter { it.items.isNotEmpty() }
            .distinctBy { it.key }
    }

    suspend fun search(query: String, perAddon: Int = 30): List<MetaPreview> = coroutineScope {
        if (query.isBlank()) return@coroutineScope emptyList()
        val addons = installed().filter { it.enabled }
        val jobs = addons.flatMap { addon ->
            addon.manifest.catalogs
                .filter { it.isSearchable }
                .map { catalog ->
                    async {
                        runCatching {
                            addonClient.catalog(addon, catalog, mapOf("search" to query))
                                .take(perAddon)
                        }.getOrDefault(emptyList())
                    }
                }
        }
        jobs.awaitAll().flatten().distinctBy { it.type to it.id }
    }

    /** First addon (in user order) that returns metadata wins, as Nuvio documents. */
    suspend fun meta(type: String, id: String): Pair<InstalledAddon, MetaItem>? {
        val addons = installed().filter { it.enabled }
        for (addon in addons) {
            if (!addon.supportsResource("meta", type)) continue
            val meta = addonClient.meta(addon, type, id) ?: continue
            return addon to meta
        }
        return null
    }

    suspend fun streams(type: String, id: String): List<StreamBundle> = coroutineScope {
        val addons = installed().filter { it.enabled && it.supportsResource("stream", type) }
        val jobs = addons.map { addon ->
            async {
                runCatching { addonClient.bundles(addon, type, id) }
                    .getOrDefault(StreamBundle(addon.manifest.name, emptyList()))
            }
        }
        jobs.awaitAll().filter { it.items.isNotEmpty() }
    }

    suspend fun subtitles(type: String, id: String): List<Subtitle> = coroutineScope {
        val addons = installed().filter { it.enabled && it.supportsResource("subtitles", type) }
        val jobs = addons.map { addon ->
            async { runCatching { addonClient.subtitles(addon, type, id) }.getOrDefault(emptyList()) }
        }
        jobs.awaitAll().flatten().distinctBy { it.url }
    }

    suspend fun flatStreams(type: String, id: String): List<StreamItem> =
        streams(type, id).flatMap { it.items }
}

/**
 * A resource is served when the manifest lists it and the addon's types cover the
 * requested one. idPrefixes are applied loosely: an unparsable prefix list must not
 * hide a working addon.
 */
internal fun InstalledAddon.supportsResource(resource: String, type: String): Boolean {
    val manifest = manifest
    if (resource !in manifest.resourceNames) return false
    if (manifest.types.isNotEmpty() && type !in manifest.types) return false
    return true
}
