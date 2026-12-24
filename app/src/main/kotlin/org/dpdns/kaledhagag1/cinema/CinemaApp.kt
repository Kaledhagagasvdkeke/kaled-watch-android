package org.dpdns.kaledhagag1.cinema

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import org.dpdns.kaledhagag1.cinema.data.CinemaApi
import org.dpdns.kaledhagag1.cinema.data.UserPrefsRepository

class CinemaApp : Application(), SingletonImageLoader.Factory {
  lateinit var api: CinemaApi
    private set
  lateinit var prefs: UserPrefsRepository
    private set

  override fun onCreate() {
    super.onCreate()
    api = CinemaApi(this)
    prefs = UserPrefsRepository(this)
  }

  override fun newImageLoader(context: PlatformContext): ImageLoader {
    return ImageLoader.Builder(context)
      .components {
        add(OkHttpNetworkFetcherFactory(callFactory = { api.okHttp }))
      }
      .memoryCache {
        MemoryCache.Builder()
          .maxSizePercent(context, 0.25)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(cacheDir.resolve("poster_cache"))
          .maxSizeBytes(128L * 1024L * 1024L)
          .build()
      }
      .crossfade(true)
      .build()
  }
}
