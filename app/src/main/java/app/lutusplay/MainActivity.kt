package app.lutusplay

import android.app.PictureInPictureParams
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.lutusplay.ui.LutusPlayRoot

class MainActivity : ComponentActivity() {

    private val graph: AppGraph get() = (application as LutusPlayApp).graph

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleAddonIntent(intent)
        setContent { LutusPlayRoot(graph) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAddonIntent(intent)
    }

    /** stremio://host/manifest.json, nuvio://host/manifest.json, lutusplay://host/manifest.json */
    private fun handleAddonIntent(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        val scheme = data.scheme?.lowercase() ?: return
        if (scheme !in setOf("stremio", "nuvio", "lutusplay")) return
        val host = data.host ?: return
        val rest = data.path.orEmpty().trimStart('/')
        if (rest.isEmpty() || !rest.contains("manifest.json", ignoreCase = true)) return
        val query = data.query?.let { "?$it" }.orEmpty()
        graph.pendingAddonUrl = "https://$host/$rest$query"
    }

    fun enterPictureInPicture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }
}
