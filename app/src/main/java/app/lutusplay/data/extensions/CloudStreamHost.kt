package app.lutusplay.data.extensions

import android.content.Context
import android.net.Uri
import app.lutusplay.data.model.Episode
import app.lutusplay.data.model.MetaItem
import app.lutusplay.data.model.MetaPreview
import app.lutusplay.data.model.ProxyHeaders
import app.lutusplay.data.model.StreamHints
import app.lutusplay.data.model.StreamItem
import app.lutusplay.data.model.Subtitle
import com.lagradost.cloudstream3.ExtractorLink
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.plugins.CloudstreamRegistry
import com.lagradost.cloudstream3.plugins.Plugin
import dalvik.system.DexClassLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

/**
 * Loads CloudStream `.cs3` extensions and exposes their providers to the app.
 *
 * A `.cs3` file is a zip (or a bare dex) containing `classes.dex`. It is loaded
 * with a [DexClassLoader] whose parent is the app class loader, so extension
 * classes resolve against the compatibility shim in `com.lagradost.cloudstream3`.
 * Extensions that need API surface the shim does not provide fail to load; the
 * failure is recorded per extension instead of crashing the app.
 */
class CloudStreamHost(
    private val context: Context,
    private val store: ExtensionStore,
) {

    private val root: File get() = File(context.filesDir, "extensions").apply { mkdirs() }

    suspend fun install(uri: Uri, displayName: String? = null): InstalledExtension =
        withContext(Dispatchers.IO) {
            val id = "ext-" + System.currentTimeMillis().toString(36)
            val target = File(root, id).apply { mkdirs() }
            val raw = File(target, "bundle.cs3")
            context.contentResolver.openInputStream(uri)?.use { input ->
                raw.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Could not read the selected file")

            val dex = extractDex(raw, target)
            val name = displayName ?: raw.name
            val entry = InstalledExtension(
                id = id,
                name = name.removeSuffix(".cs3").removeSuffix(".apk").removeSuffix(".jar"),
                dexPath = dex.absolutePath,
                status = "",
            )

            val providers = loadProviders(entry)
            val status = if (providers.isEmpty()) {
                "No provider loaded. This extension likely needs CloudStream APIs the compatibility layer does not provide."
            } else {
                providers.joinToString(", ") { it.name }
            }
            val saved = entry.copy(status = status)
            store.upsert(saved)
            saved
        }

    /** Providers from every enabled extension, in install order. */
    suspend fun providers(): List<CloudstreamProvider> = withContext(Dispatchers.IO) {
        val extensions = store.snapshot().filter { it.enabled }
        val result = mutableListOf<CloudstreamProvider>()
        for (extension in extensions) {
            val loaded = runCatching { loadProviders(extension) }.getOrDefault(emptyList())
            result += loaded.map { CloudstreamProvider(extension.name, it) }
        }
        result
    }

    private fun loadProviders(extension: InstalledExtension): List<MainAPI> {
        val dexFile = File(extension.dexPath)
        if (!dexFile.exists()) return emptyList()

        val optimized = File(root, "oat").apply { mkdirs() }
        val loader = DexClassLoader(
            dexFile.absolutePath,
            optimized.absolutePath,
            null,
            context.classLoader,
        )

        val classNames = readClassNames(dexFile)
        val pluginClasses = mutableListOf<Class<*>>()
        val apiClasses = mutableListOf<Class<*>>()
        val alreadyRegistered = CloudstreamRegistry.snapshot()
            .map { it::class.java.name }
            .toSet()

        for (className in classNames) {
            val clazz = runCatching { Class.forName(className, false, loader) }.getOrNull() ?: continue
            when {
                Plugin::class.java.isAssignableFrom(clazz) && !clazz.isInterface -> pluginClasses += clazz
                MainAPI::class.java.isAssignableFrom(clazz) && !clazz.isInterface -> apiClasses += clazz
            }
        }

        for (clazz in pluginClasses) {
            runCatching {
                val plugin = clazz.getDeclaredConstructor().newInstance() as Plugin
                plugin.beforeLoad()
                plugin.open()
            }
        }

        val registered = CloudstreamRegistry.snapshot()
            .filterNot { it::class.java.name in alreadyRegistered }
        if (registered.isNotEmpty()) return registered

        // Some extensions ship a bare provider without a Plugin entry point.
        return apiClasses.mapNotNull { clazz ->
            runCatching { clazz.getDeclaredConstructor().newInstance() as MainAPI }.getOrNull()
        }
    }

    private fun readClassNames(dexFile: File): List<String> {
        return runCatching {
            @Suppress("DEPRECATION")
            val dex = dalvik.system.DexFile(dexFile.absolutePath)
            dex.entries().toList()
        }.getOrDefault(emptyList())
    }

    private fun extractDex(bundle: File, target: File): File {
        return runCatching {
            ZipFile(bundle).use { zip ->
                val names = listOf("classes.dex", "classes2.dex")
                val found = names.firstOrNull { zip.getEntry(it) != null }
                    ?: zip.entries().toList().firstOrNull { it.name.endsWith(".dex") }?.name
                if (found == null) {
                    val jarEntry = zip.entries().toList().firstOrNull { it.name.endsWith(".jar") }
                    if (jarEntry != null) {
                        val jar = File(target, "classes.jar")
                        zip.getInputStream(jarEntry).use { input ->
                            jar.outputStream().use { output -> input.copyTo(output) }
                        }
                        return jar
                    }
                    error("No dex in the archive")
                }
                val dex = File(target, "classes.dex")
                zip.getInputStream(zip.getEntry(found)!!).use { input ->
                    dex.outputStream().use { output -> input.copyTo(output) }
                }
                dex
            }
        }.getOrElse {
            // A bare dex file: keep the path as-is.
            val dex = File(target, "classes.dex")
            bundle.copyTo(dex, overwrite = true)
            bundle.delete()
            dex
        }
    }
}

/** Adapts one CloudStream provider to the app's own models. */
class CloudstreamProvider(
    val extensionName: String,
    val api: MainAPI,
) {
    val id: String = extensionName + "/" + (api::class.java.name)
    val name: String = runCatching { api.name }.getOrDefault(extensionName)
    val mainUrl: String = runCatching { api.mainUrl }.getOrDefault("")

    suspend fun search(query: String): List<MetaPreview> = runCatching {
        api.search(query).orEmpty().map { it.toPreview() }
    }.getOrDefault(emptyList())

    suspend fun home(): List<MetaPreview> = runCatching {
        api.getMainPage()?.items.orEmpty().flatMap { home -> home.list.map { it.toPreview() } }
    }.getOrDefault(emptyList())

    suspend fun load(url: String): MetaItem? = runCatching {
        api.load(url)?.toMeta()
    }.getOrNull()

    suspend fun links(url: String): List<StreamItem> = runCatching {
        val links = mutableListOf<StreamItem>()
        val subtitles = mutableListOf<Subtitle>()
        val onSubtitle: (SubtitleFile) -> Unit = { subtitles += Subtitle(lang = it.lang, url = it.url, label = it.lang) }
        val onLink: (ExtractorLink) -> Unit = { link ->
            links += StreamItem(
                name = link.source.ifBlank { extensionName },
                title = "${link.name} · ${link.quality}p",
                url = link.url,
                subtitles = emptyList(),
                behaviorHints = if (link.headers.isEmpty()) {
                    null
                } else {
                    StreamHints(proxyHeaders = ProxyHeaders(link.headers))
                },
            )
        }
        val handled = api.loadLinks(url, false, onSubtitle, onLink) ||
            api.loadLinks(url, onSubtitle, onLink)
        if (!handled && links.isEmpty()) emptyList() else {
            links.map { it.copy(subtitles = subtitles) }
        }
    }.getOrDefault(emptyList())

    private fun SearchResponse.toPreview(): MetaPreview {
        val series = type == TvType.TvSeries || type == TvType.Anime || type == TvType.AsianDrama
        return MetaPreview(
            id = url,
            type = if (series) "series" else "movie",
            name = name,
            poster = posterUrl,
            releaseInfo = year?.toString(),
        )
    }

    private fun LoadResponse.toMeta(): MetaItem {
        val series = type == TvType.TvSeries || type == TvType.Anime || type == TvType.AsianDrama
        return MetaItem(
            id = url,
            type = if (series) "series" else "movie",
            name = name,
            poster = posterUrl,
            description = plot,
            releaseInfo = year?.toString(),
            genres = tags.orEmpty(),
            videos = episodes.orEmpty().mapIndexed { index, episode ->
                Episode(
                    id = episode.data ?: "$url#$index",
                    title = episode.name.orEmpty(),
                    season = episode.season ?: 1,
                    episode = episode.episode ?: (index + 1),
                    thumbnail = episode.posterUrl,
                    overview = episode.description,
                )
            },
        )
    }
}
