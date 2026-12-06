package app.lutusplay.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Thin OkHttp wrapper. One client for the whole process so that connections and the
 * HTTP cache are shared between catalogs, artwork and addon resources.
 */
class HttpClient(cacheDir: File) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(cacheDir, "http-cache"), HTTP_CACHE_BYTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .apply { headers.forEach { (name, value) -> header(name, value) } }
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw HttpException(response.code, url, body.take(300))
                }
                body
            }
        }

    suspend fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
    ): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Content-Type", "application/json")
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw HttpException(response.code, url, text.take(300))
            }
            text
        }
    }

    suspend fun download(url: String, destination: File) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw HttpException(response.code, url, "")
            val body = response.body ?: throw HttpException(0, url, "empty body")
            destination.parentFile?.mkdirs()
            destination.outputStream().use { output -> body.byteStream().copyTo(output) }
        }
        Unit
    }

    companion object {
        const val USER_AGENT = "LutusPlay/1.0.0 (Android)"
        private const val HTTP_CACHE_BYTES = 64L * 1024L * 1024L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

private fun String.toMediaType() = okhttp3.MediaType.Companion.parse(this)

class HttpException(
    val code: Int,
    val url: String,
    val snippet: String,
) : Exception("HTTP $code for $url${if (snippet.isBlank()) "" else ": $snippet"}")
