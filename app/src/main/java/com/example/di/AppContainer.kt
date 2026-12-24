package com.example.di

import android.content.Context
import com.example.data.local.LumenDatabase
import com.example.data.network.ConnectivityMonitor
import com.example.data.network.OkHttpDownloader
import com.example.data.network.SponsorBlockClient
import com.example.data.network.YouTubeExtractorService
import com.example.data.preferences.PreferencesManager
import com.example.data.repository.LumenRepository
import com.example.domain.PaletteCache
import com.example.downloads.DownloadsOrganizer
import com.example.downloads.LumenDownloadManager
import com.example.playback.MediaSourceBuilder
import com.example.playback.PlaybackController
import com.example.playback.QueuePreloader
import okhttp3.OkHttpClient

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val okHttpClient: OkHttpClient = OkHttpDownloader.buildDefaultClient()
    val streamingOkHttpClient: OkHttpClient = OkHttpDownloader.buildStreamingClient()
    val downloadOkHttpClient: OkHttpClient = OkHttpDownloader.buildDownloadClient()
    val okHttpDownloader: OkHttpDownloader = OkHttpDownloader(okHttpClient)

    val database: LumenDatabase = LumenDatabase.getInstance(appContext)
    val repository: LumenRepository = LumenRepository(database.dao())
    val preferencesManager: PreferencesManager = PreferencesManager(appContext)
    val connectivityMonitor: ConnectivityMonitor = ConnectivityMonitor(appContext)

    val extractor: YouTubeExtractorService = YouTubeExtractorService()
    val sponsorBlockClient: SponsorBlockClient = SponsorBlockClient(okHttpClient)
    val paletteCache: PaletteCache = PaletteCache()
    val queuePreloader: QueuePreloader = QueuePreloader(appContext, extractor)

    val mediaSourceBuilder: MediaSourceBuilder = MediaSourceBuilder(appContext, streamingOkHttpClient)
    val playbackController: PlaybackController = PlaybackController(
        context = appContext,
        repository = repository,
        extractor = extractor,
        sponsorBlockClient = sponsorBlockClient,
        mediaSourceBuilder = mediaSourceBuilder,
        preferencesManager = preferencesManager,
        connectivityMonitor = connectivityMonitor,
        paletteCache = paletteCache,
        okHttpClient = okHttpClient,
        queuePreloader = queuePreloader,
    )

    val downloadManager: LumenDownloadManager = LumenDownloadManager(
        context = appContext,
        repository = repository,
        extractor = extractor,
        preferencesManager = preferencesManager,
        connectivityMonitor = connectivityMonitor,
        okHttpClient = downloadOkHttpClient,
    )

    val downloadsOrganizer: DownloadsOrganizer = DownloadsOrganizer(
        context = appContext,
        repository = repository,
        preferencesManager = preferencesManager,
    )
}
