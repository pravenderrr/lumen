package com.example

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.example.config.AppConfig
import com.example.di.AppContainer
import com.example.diagnostics.DiagnosticsLogger
import okio.Path.Companion.toOkioPath
import org.schabi.newpipe.extractor.NewPipe
import java.io.File

class LumenApp : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Install crash logger before anything else so startup crashes are captured too
        DiagnosticsLogger.install(this)
        container = AppContainer(this)
        runCatching {
            NewPipe.init(container.okHttpDownloader)
        }.onFailure {
            DiagnosticsLogger.recordNonFatal("NewPipeInit", "Failed to initialize NewPipe", it)
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { container.okHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "lumen_image_cache").toOkioPath())
                    .maxSizeBytes(AppConfig.IMAGE_CACHE_MAX_BYTES)
                    .build()
            }
            .crossfade(180)
            .build()
    }
}
