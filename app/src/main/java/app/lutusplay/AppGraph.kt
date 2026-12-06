package app.lutusplay

import android.content.Context
import app.lutusplay.core.HttpClient
import app.lutusplay.data.addon.AddonClient
import app.lutusplay.data.addon.AddonStore
import app.lutusplay.data.catalog.CatalogRepository
import app.lutusplay.data.extensions.CloudStreamHost
import app.lutusplay.data.extensions.ExtensionStore
import app.lutusplay.data.playback.ProgressStore
import app.lutusplay.data.simkl.SimklClient
import app.lutusplay.data.simkl.SimklCredentials
import app.lutusplay.data.simkl.SimklSession
import app.lutusplay.data.simkl.SimklTracker
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Hand-rolled dependency graph. Deliberately lazy and free of annotation
 * processing: startup cost is one Json instance, and nothing here touches
 * disk or the network until a screen asks for it.
 */
class AppGraph(context: Context) {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    val http: HttpClient = HttpClient(File(context.cacheDir, "lutusplay"))

    val addonStore = AddonStore(context, json)
    val addonClient = AddonClient(http, json)
    val catalog = CatalogRepository(addonStore, addonClient)

    val simklSession = SimklSession(context)
    val simkl = SimklClient(
        http = http,
        json = json,
        credentials = SimklCredentials(
            clientId = BuildConfig.SIMKL_CLIENT_ID,
            appName = BuildConfig.SIMKL_APP_NAME,
            appVersion = BuildConfig.SIMKL_APP_VERSION,
        ),
    )
    val tracker = SimklTracker(simkl, simklSession)

    val progressStore = ProgressStore(context, json)

    val extensionStore = ExtensionStore(context, json)
    val cloudStream = CloudStreamHost(context, extensionStore)

    /** Set when the app is opened through a stremio:// or nuvio:// install link. */
    @Volatile
    var pendingAddonUrl: String? = null
}
