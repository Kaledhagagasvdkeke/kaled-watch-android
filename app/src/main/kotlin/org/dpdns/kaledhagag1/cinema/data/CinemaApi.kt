package org.dpdns.kaledhagag1.cinema.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class CinemaApi(private val context: Context) {
  companion object {
    const val PRIMARY_ORIGIN = "https://watch.kaledhagag1.dpdns.org"
    const val FALLBACK_ORIGIN = "https://kaled-watch.pages.dev"
    private const val CACHE_FILE = "cinema_catalog_v2.json"

    fun videoUrl(id: String, origin: String = PRIMARY_ORIGIN): String = "$origin/api/video/$id"

    fun subtitleUrl(subId: String, origin: String = PRIMARY_ORIGIN): String = "$origin/api/sub/$subId.vtt"

    fun posterUrl(id: String, width: Int = 480): String =
      "https://drive.google.com/thumbnail?id=$id&sz=w$width"

    fun drivePreviewUrl(id: String): String =
      "https://drive.google.com/file/d/$id/preview"

    fun shareUrl(id: String): String = "$PRIMARY_ORIGIN/?v=$id"
  }

  val okHttp: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(35, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .retryOnConnectionFailure(true)
    .build()

  val json: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
  }

  private val cacheFile: File get() = File(context.filesDir, CACHE_FILE)

  suspend fun readCachedCatalog(): CatalogResponse? = withContext(Dispatchers.IO) {
    runCatching {
      if (!cacheFile.exists()) return@runCatching null
      val text = cacheFile.readText(Charsets.UTF_8)
      if (text.length < 100) return@runCatching null
      json.decodeFromString(CatalogResponse.serializer(), text)
    }.getOrNull()
  }

  suspend fun fetchCatalog(forceRefresh: Boolean = false): Pair<CatalogResponse, String> =
    withContext(Dispatchers.IO) {
      val suffix = if (forceRefresh) "/api/catalog?refresh=1" else "/api/catalog"
      val origins = listOf(PRIMARY_ORIGIN, FALLBACK_ORIGIN)
      var lastError: Throwable? = null

      for (origin in origins) {
        try {
          val req = Request.Builder()
            .url("$origin$suffix")
            .header("Accept", "application/json")
            .build()
          okHttp.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            val body = res.body?.string() ?: error("Empty catalog response")
            val source = res.header("X-Catalog-Source") ?: "live"
            val parsed = json.decodeFromString(CatalogResponse.serializer(), body)
            if (parsed.items.isNotEmpty()) {
              // Persist latest live catalog for instant offline-first cold start.
              runCatching { cacheFile.writeText(body, Charsets.UTF_8) }
              return@withContext parsed to source
            }
          }
        } catch (t: Throwable) {
          lastError = t
        }
      }
      throw lastError ?: IllegalStateException("Unable to load catalog")
    }
}
