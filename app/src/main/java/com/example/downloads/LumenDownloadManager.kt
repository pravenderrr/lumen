package com.example.downloads

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.example.config.AppConfig
import com.example.data.local.DownloadEntity
import com.example.data.network.ConnectivityMonitor
import com.example.data.network.YouTubeExtractorService
import com.example.data.preferences.PreferencesManager
import com.example.data.repository.LumenRepository
import com.example.diagnostics.DiagnosticsLogger
import com.example.domain.AudioTrackSelector
import com.example.domain.DownloadChunkPlanner
import com.example.model.DownloadStatus
import com.example.model.FormatUtils
import com.example.model.QualityBadgeFormatter
import com.example.model.StreamOption
import com.example.model.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToLong

data class DownloadRequest(
    val video: VideoItem,
    val requestedQualityLabel: String, // "1080p", "720p", "480p", "Audio Only"
    val playlistId: String? = null,
    val playlistName: String? = null,
)

data class DownloadTransferStats(
    val videoId: String,
    val bytesPerSec: Long = 0L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val etaSeconds: Long? = null,
    val mode: String = "single", // "chunked" | "single" | "progressive" | "audio" | "muxing"
    val protocol: String = "",
)

data class AggregateDownloadProgress(
    val activeCount: Int = 0,
    val currentTitle: String = "",
    val overallProgress: Float = 0f,
    val totalBytesPerSec: Long = 0L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val etaSeconds: Long? = null,
)

object DownloadSpeedFormatter {
    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        val mbPerSec = bytesPerSec / (1024.0 * 1024.0)
        return if (mbPerSec >= 1.0) {
            String.format(Locale.US, "%.1f MB/s", mbPerSec)
        } else {
            val kbPerSec = (bytesPerSec / 1024.0).coerceAtLeast(1.0)
            String.format(Locale.US, "%.0f KB/s", kbPerSec)
        }
    }

    fun formatMb(bytes: Long): String {
        val mb = (bytes.coerceAtLeast(0L)) / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun formatEta(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        return when {
            s < 60L -> "${s}s"
            s < 3600L -> {
                val m = s / 60L
                val rem = s % 60L
                "${m}m ${rem}s"
            }
            else -> {
                val h = s / 3600L
                val m = (s % 3600L) / 60L
                "${h}h ${m}m"
            }
        }
    }
}

class LumenDownloadManager(
    private val context: Context,
    private val repository: LumenRepository,
    private val extractor: YouTubeExtractorService,
    private val preferencesManager: PreferencesManager,
    private val connectivityMonitor: ConnectivityMonitor,
    private val okHttpClient: OkHttpClient,
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            DiagnosticsLogger.recordNonFatal("DownloadManager", "Unhandled download coroutine error", throwable)
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val videoSemaphore = Semaphore(AppConfig.MAX_CONCURRENT_DOWNLOADS)
    private val jobMapLock = Any()
    private val dbStateMutex = Mutex()
    private val videoGeneration = ConcurrentHashMap<String, AtomicLong>()
    private val activeVideoJobs = ConcurrentHashMap<String, Job>()
    private val activeVideoTitles = ConcurrentHashMap<String, String>()
    private val activeVideoProgress = ConcurrentHashMap<String, Float>()
    private val activeTransfersMap = ConcurrentHashMap<String, DownloadTransferStats>()
    private val cancelledIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val lastAggregateUiEmitMs = AtomicLong(0L)

    private val _aggregateProgress = MutableStateFlow(AggregateDownloadProgress())
    val aggregateProgress: StateFlow<AggregateDownloadProgress> = _aggregateProgress.asStateFlow()

    private val _activeVideoTransfers = MutableStateFlow<Map<String, DownloadTransferStats>>(emptyMap())
    val activeVideoTransfers: StateFlow<Map<String, DownloadTransferStats>> = _activeVideoTransfers.asStateFlow()

    private val thumbDir: File by lazy {
        File(context.filesDir, AppConfig.OFFLINE_THUMBNAILS_DIR).apply { mkdirs() }
    }

    private val defaultDownloadDir: File by lazy {
        File(context.getExternalFilesDir(null) ?: context.filesDir, AppConfig.DEFAULT_DOWNLOADS_DIR)
            .apply { mkdirs() }
    }

    fun enqueueSingle(video: VideoItem, qualityLabel: String) {
        enqueueBatch(listOf(DownloadRequest(video = video, requestedQualityLabel = qualityLabel)))
    }

    fun enqueuePlaylist(
        videos: List<VideoItem>,
        playlistId: String,
        playlistName: String,
        qualityLabel: String,
    ) {
        val requests = videos.map {
            DownloadRequest(
                video = it,
                requestedQualityLabel = qualityLabel,
                playlistId = playlistId,
                playlistName = playlistName,
            )
        }
        enqueueBatch(requests)
    }

    private fun enqueueBatch(requests: List<DownloadRequest>) {
        if (requests.isEmpty()) return
        scope.launch {
            val prefs = preferencesManager.preferences.first()
            if (prefs.wifiOnlyDownloads && !connectivityMonitor.isCurrentlyWifi()) {
                requests.forEach { req ->
                    repository.upsertDownload(
                        DownloadEntity(
                            videoId = req.video.id,
                            url = req.video.url,
                            title = req.video.title,
                            channelName = req.video.channelName,
                            channelId = req.video.channelId,
                            durationSeconds = req.video.durationSeconds,
                            thumbnailUrl = req.video.thumbnailUrl,
                            playlistId = req.playlistId,
                            playlistName = req.playlistName,
                            qualityLabel = req.requestedQualityLabel.uppercase(),
                            isAudioOnly = req.requestedQualityLabel == "Audio Only",
                            status = DownloadStatus.FAILED.name,
                            errorMessage = "Waiting for Wi-Fi (Wi-Fi only downloads enabled)",
                        ),
                    )
                }
                return@launch
            }

            var startedAny = false
            requests.forEach { req ->
                val videoId = req.video.id
                val folderName = req.playlistName?.let { FormatUtils.sanitizeFileName(it, 60) }
                var launchedJob: Job? = null
                var myGeneration = 0L

                synchronized(jobMapLock) {
                    if (activeVideoJobs[videoId]?.isActive == true) {
                        return@forEach
                    }
                    cancelledIds.remove(videoId)
                    myGeneration = videoGeneration.getOrPut(videoId) { AtomicLong(0L) }.incrementAndGet()
                    activeVideoTitles[videoId] = req.video.title
                    activeVideoProgress[videoId] = 0f

                    val job = scope.launch(start = CoroutineStart.LAZY) {
                        val currentJob = coroutineContext[Job]
                        try {
                            val shouldRun = dbStateMutex.withLock {
                                val currentGen = videoGeneration[videoId]?.get() ?: 0L
                                if (currentGen != myGeneration || videoId in cancelledIds) {
                                    return@withLock false
                                }
                                repository.upsertDownload(
                                    DownloadEntity(
                                        videoId = videoId,
                                        url = req.video.url,
                                        title = req.video.title,
                                        channelName = req.video.channelName,
                                        channelId = req.video.channelId,
                                        durationSeconds = req.video.durationSeconds,
                                        thumbnailUrl = req.video.thumbnailUrl,
                                        playlistId = req.playlistId,
                                        playlistName = req.playlistName,
                                        subfolderName = folderName,
                                        qualityLabel = req.requestedQualityLabel.uppercase(),
                                        isAudioOnly = req.requestedQualityLabel == "Audio Only",
                                        status = DownloadStatus.QUEUED.name,
                                    ),
                                )
                                true
                            }
                            if (!shouldRun) return@launch

                            videoSemaphore.withPermit {
                                if (videoId in cancelledIds || videoGeneration[videoId]?.get() != myGeneration) {
                                    return@withPermit
                                }
                                processDownload(req)
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            if (videoId !in cancelledIds && videoGeneration[videoId]?.get() == myGeneration) {
                                DiagnosticsLogger.recordNonFatal("DownloadManager", "Download failed for $videoId", t)
                                withContext(NonCancellable) {
                                    dbStateMutex.withLock {
                                        if (videoId !in cancelledIds && videoGeneration[videoId]?.get() == myGeneration) {
                                            repository.updateDownloadProgress(
                                                videoId = videoId,
                                                status = DownloadStatus.FAILED.name,
                                                progress = 0f,
                                                downloaded = 0L,
                                                total = 0L,
                                                quality = req.requestedQualityLabel.uppercase(),
                                                error = t.localizedMessage ?: "Download failed",
                                            )
                                        }
                                    }
                                }
                            }
                        } finally {
                            val removedSelf = if (currentJob != null) {
                                activeVideoJobs.remove(videoId, currentJob)
                            } else {
                                false
                            }
                            if (removedSelf) {
                                activeVideoTitles.remove(videoId)
                                activeVideoProgress.remove(videoId)
                                activeTransfersMap.remove(videoId)
                            }
                            publishAggregateProgress(force = true)
                            if (activeVideoJobs.isEmpty()) {
                                stopDownloadService()
                            }
                        }
                    }
                    activeVideoJobs[videoId] = job
                    launchedJob = job
                }
                launchedJob?.start()
                if (launchedJob != null) startedAny = true
            }

            if (startedAny || activeVideoJobs.isNotEmpty()) {
                startDownloadService()
                publishAggregateProgress(force = true)
            }
        }
    }

    fun cancelDownload(videoId: String) {
        val cancelGeneration: Long
        val jobToCancel: Job?
        synchronized(jobMapLock) {
            cancelledIds.add(videoId)
            cancelGeneration = videoGeneration.getOrPut(videoId) { AtomicLong(0L) }.incrementAndGet()
            jobToCancel = activeVideoJobs.remove(videoId)
            activeVideoTitles.remove(videoId)
            activeVideoProgress.remove(videoId)
            activeTransfersMap.remove(videoId)
        }
        jobToCancel?.cancel()
        publishAggregateProgress(force = true)
        if (activeVideoJobs.isEmpty()) {
            stopDownloadService()
        }
        scope.launch {
            dbStateMutex.withLock {
                val latestGen = videoGeneration[videoId]?.get() ?: 0L
                val stillCancelled = videoId in cancelledIds &&
                    latestGen == cancelGeneration &&
                    activeVideoJobs[videoId]?.isActive != true
                if (!stillCancelled) return@withLock
                repository.updateDownloadProgress(
                    videoId = videoId,
                    status = DownloadStatus.CANCELLED.name,
                    progress = 0f,
                    downloaded = 0L,
                    total = 0L,
                    quality = "",
                    error = "Cancelled",
                )
            }
        }
    }

    /** Called by LumenDownloadService.onTimeout() on Android 15 (API 35+). */
    fun handleServiceTimeout() {
        val jobs = activeVideoJobs.values.toList()
        activeVideoJobs.clear()
        jobs.forEach { it.cancel() }
        activeVideoTitles.clear()
        activeVideoProgress.clear()
        activeTransfersMap.clear()
        _activeVideoTransfers.value = emptyMap()
        _aggregateProgress.value = AggregateDownloadProgress()
        scope.launch {
            repository.markActiveDownloadsInterrupted("Paused by system time limit — tap retry")
        }
    }

    suspend fun deleteDownload(videoId: String) = withContext(Dispatchers.IO) {
        val existing = repository.getDownload(videoId) ?: return@withContext
        deleteStoredFile(existing)
        existing.localThumbnailPath?.let { path -> runCatching { File(path).delete() } }
        repository.deleteDownload(videoId)
        maybeCleanupOldTreePermission(existing.treeUri)
    }

    suspend fun deletePlaylistDownloads(playlistId: String) = withContext(Dispatchers.IO) {
        val items = repository.getDownloadsForPlaylist(playlistId)
        val treeUris = items.mapNotNull { it.treeUri }.toSet()
        val subfolderNames = items.mapNotNull { it.subfolderName }.toSet()
        items.forEach { entry ->
            deleteStoredFile(entry)
            entry.localThumbnailPath?.let { path -> runCatching { File(path).delete() } }
        }
        repository.deleteDownloadsForPlaylist(playlistId)
        // Clean up empty playlist subfolders
        val prefs = preferencesManager.preferences.first()
        subfolderNames.forEach { subName ->
            runCatching {
                val localSub = File(defaultDownloadDir, subName)
                if (localSub.exists() && localSub.isDirectory && localSub.listFiles().isNullOrEmpty()) {
                    localSub.delete()
                }
            }
            prefs.downloadFolderUri?.let { treeStr ->
                runCatching {
                    val rootDoc = DocumentFile.fromTreeUri(context, Uri.parse(treeStr))
                    val subDoc = rootDoc?.findFile(subName)
                    if (subDoc != null && subDoc.isDirectory && subDoc.listFiles().isEmpty()) {
                        subDoc.delete()
                    }
                }
            }
        }
        treeUris.forEach { maybeCleanupOldTreePermission(it) }
    }

    private suspend fun maybeCleanupOldTreePermission(oldTreeUri: String?) {
        if (oldTreeUri.isNullOrBlank()) return
        val currentTreeUri = preferencesManager.preferences.first().downloadFolderUri
        if (oldTreeUri == currentTreeUri) return
        val remaining = repository.countDownloadsUsingTreeUri(oldTreeUri)
        if (remaining == 0) {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.releasePersistableUriPermission(Uri.parse(oldTreeUri), flags)
            }
        }
    }

    private fun deleteStoredFile(entry: DownloadEntity) {
        val uriStr = entry.fileUri ?: return
        runCatching {
            if (uriStr.startsWith("content://")) {
                DocumentFile.fromSingleUri(context, Uri.parse(uriStr))?.delete()
            } else {
                File(uriStr.removePrefix("file://")).delete()
            }
        }
    }

    private fun publishAggregateProgress(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastAggregateUiEmitMs.get() < AppConfig.DOWNLOAD_UI_THROTTLE_MS) {
            return
        }
        lastAggregateUiEmitMs.set(now)

        val count = activeVideoJobs.size
        if (count == 0) {
            _activeVideoTransfers.value = emptyMap()
            _aggregateProgress.value = AggregateDownloadProgress()
            return
        }

        val transfersSnapshot = activeTransfersMap.toMap()
        _activeVideoTransfers.value = transfersSnapshot

        val firstTitle = activeVideoTitles.values.firstOrNull().orEmpty()
        val totalSpeed = transfersSnapshot.values.sumOf { it.bytesPerSec }
        val totalDownloaded = transfersSnapshot.values.sumOf { it.downloadedBytes }
        val totalSize = transfersSnapshot.values.sumOf { it.totalBytes }
        val overallProgress = if (activeVideoProgress.isNotEmpty()) {
            (activeVideoProgress.values.sum() / activeVideoProgress.size.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val etaSeconds = if (totalSpeed > 0L && totalSize > totalDownloaded) {
            ((totalSize - totalDownloaded).toDouble() / totalSpeed.toDouble()).roundToLong()
        } else null

        _aggregateProgress.value = AggregateDownloadProgress(
            activeCount = count,
            currentTitle = firstTitle,
            overallProgress = overallProgress,
            totalBytesPerSec = totalSpeed,
            downloadedBytes = totalDownloaded,
            totalBytes = totalSize,
            etaSeconds = etaSeconds,
        )
    }

    private class StreamTransferResult(
        val mode: String,
        val protocol: String,
        val retries: Int,
        val downloadedBytes: Long,
    )

    /**
     * Thread-safe combined progress tracker across 1 (audio/progressive) or 2 (video+audio) concurrent streams.
     */
    private inner class VideoTransferCoordinator(
        private val videoId: String,
        private val qualityBadge: String,
        private val progressEnd: Float,
    ) {
        private val startMs = System.currentTimeMillis()
        private val streamDownloaded = ConcurrentHashMap<String, Long>()
        private val streamTotals = ConcurrentHashMap<String, Long>()
        private val lastUiMs = AtomicLong(0L)
        private val lastUiFraction = AtomicInteger(-1)
        private val lastDbMs = AtomicLong(0L)
        private val modeRef = AtomicReference("single")
        private val protocolRef = AtomicReference("")
        private val totalRetries = AtomicInteger(0)

        fun setMode(mode: String) {
            modeRef.set(mode)
        }

        fun setProtocol(proto: String) {
            if (proto.isNotBlank()) protocolRef.set(proto)
        }

        fun addRetry() {
            totalRetries.incrementAndGet()
        }

        fun getRetryCount(): Int = totalRetries.get()
        fun getProtocol(): String = protocolRef.get()
        fun getMode(): String = modeRef.get()

        suspend fun onStreamProgress(
            streamKey: String,
            downloaded: Long,
            total: Long,
            force: Boolean = false,
        ) {
            streamDownloaded[streamKey] = downloaded.coerceAtLeast(0L)
            if (total > 0L) streamTotals[streamKey] = total

            val sumDown = streamDownloaded.values.sum()
            val sumTotal = streamTotals.values.sum()
            val rawFrac = if (sumTotal > 0L) (sumDown.toFloat() / sumTotal.toFloat()).coerceIn(0f, 1f) else 0f
            val scaled = (rawFrac * progressEnd).coerceIn(0f, progressEnd)
            val now = System.currentTimeMillis()
            val elapsedSec = ((now - startMs).coerceAtLeast(250L)) / 1000.0
            val avgSpeed = (sumDown / elapsedSec).roundToLong()
            val eta = if (avgSpeed > 0L && sumTotal > sumDown) {
                ((sumTotal - sumDown).toDouble() / avgSpeed.toDouble()).roundToLong()
            } else null

            val pctInt = (scaled * 100f).toInt()
            val shouldEmitUi = force ||
                (now - lastUiMs.get() >= AppConfig.DOWNLOAD_UI_THROTTLE_MS) ||
                (pctInt != lastUiFraction.get())

            if (shouldEmitUi) {
                lastUiMs.set(now)
                lastUiFraction.set(pctInt)
                activeVideoProgress[videoId] = scaled
                activeTransfersMap[videoId] = DownloadTransferStats(
                    videoId = videoId,
                    bytesPerSec = avgSpeed,
                    downloadedBytes = sumDown,
                    totalBytes = sumTotal,
                    etaSeconds = eta,
                    mode = modeRef.get(),
                    protocol = protocolRef.get(),
                )
                publishAggregateProgress(force = force)
            }

            if (force || (now - lastDbMs.get() >= AppConfig.DOWNLOAD_DB_THROTTLE_MS)) {
                lastDbMs.set(now)
                repository.updateDownloadProgress(
                    videoId = videoId,
                    status = DownloadStatus.DOWNLOADING.name,
                    progress = scaled,
                    downloaded = sumDown,
                    total = sumTotal,
                    quality = qualityBadge,
                )
            }
        }
    }

    private suspend fun processDownload(req: DownloadRequest) {
        val video = req.video
        val startMs = System.currentTimeMillis()
        val prefs = preferencesManager.preferences.first()
        val isAudioOnly = req.requestedQualityLabel == "Audio Only"
        val requestedHeight = req.requestedQualityLabel.removeSuffix("p").toIntOrNull() ?: 1080

        val bundle = extractor.fetchStreamBundle(video.url).getOrThrow()

        // Cache thumbnail locally for crisp offline UI & notifications
        val localThumbPath = downloadThumbnailLocally(video.id, bundle.video.thumbnailUrl.ifBlank { video.thumbnailUrl })

        val sanitizedBase = "${FormatUtils.sanitizeFileName(video.title, 65)} - ${FormatUtils.sanitizeFileName(video.channelName, 32)}"
        val subfolderName = req.playlistName?.let { FormatUtils.sanitizeFileName(it, 60) }

        val tempDir = File(context.cacheDir, "lumen_dl_tmp").apply { mkdirs() }
        val finalTempFile = File(tempDir, "${video.id}_out.${if (isAudioOnly) "m4a" else "mp4"}")
        var resolvedBadge: String
        val extension: String
        var usedMode = "single"
        var usedProtocol = ""
        var totalRetries = 0

        try {
            if (isAudioOnly) {
                extension = "m4a"
                val audio = AudioTrackSelector.selectDefaultTrack(
                    tracks = bundle.audioTracks,
                    mode = prefs.defaultAudioMode,
                    deviceLanguageTag = Locale.getDefault().toLanguageTag(),
                    requireAacOrMp4 = true,
                ) ?: error("No audio stream available")
                resolvedBadge = QualityBadgeFormatter.format(0, 0, audio.codec, audio.bitrateKbps, true)
                val coordinator = VideoTransferCoordinator(video.id, resolvedBadge, progressEnd = 0.94f)
                coordinator.setMode("audio")
                val res = downloadStreamSmart(
                    videoId = video.id,
                    streamKey = "audio",
                    initialUrl = audio.url,
                    destination = finalTempFile,
                    coordinator = coordinator,
                    refreshUrl = {
                        val fresh = extractor.fetchStreamBundle(video.url).getOrNull() ?: return@downloadStreamSmart null
                        AudioTrackSelector.selectDefaultTrack(
                            tracks = fresh.audioTracks,
                            mode = prefs.defaultAudioMode,
                            deviceLanguageTag = Locale.getDefault().toLanguageTag(),
                            requireAacOrMp4 = true,
                        )?.url
                    },
                )
                usedMode = "audio_${res.mode}"
                usedProtocol = res.protocol
                totalRetries = res.retries
            } else {
                extension = "mp4"
                // Strictly pair avc1 (H.264) video + mp4a (AAC) audio for MP4 muxing reliability
                val avcVideo = pickBestAvcVideo(bundle.videoOptions, requestedHeight)
                val aacAudio = AudioTrackSelector.selectDefaultTrack(
                    tracks = bundle.audioTracks,
                    mode = prefs.defaultAudioMode,
                    deviceLanguageTag = Locale.getDefault().toLanguageTag(),
                    requireAacOrMp4 = true,
                )?.takeIf { AudioTrackSelector.isAacOrMp4Compatible(it) }

                if (avcVideo != null && aacAudio != null) {
                    val tmpVideo = File(tempDir, "${video.id}_v.mp4")
                    val tmpAudio = File(tempDir, "${video.id}_a.m4a")
                    resolvedBadge = avcVideo.qualityBadge
                    val coordinator = VideoTransferCoordinator(video.id, resolvedBadge, progressEnd = 0.88f)

                    try {
                        // Download video and audio concurrently
                        val (vRes, aRes) = coroutineScope {
                            val vJob = async(Dispatchers.IO) {
                                downloadStreamSmart(
                                    videoId = video.id,
                                    streamKey = "video",
                                    initialUrl = avcVideo.url,
                                    destination = tmpVideo,
                                    coordinator = coordinator,
                                    refreshUrl = {
                                        val fresh = extractor.fetchStreamBundle(video.url).getOrNull() ?: return@downloadStreamSmart null
                                        pickBestAvcVideo(fresh.videoOptions, requestedHeight)?.url
                                    },
                                )
                            }
                            val aJob = async(Dispatchers.IO) {
                                downloadStreamSmart(
                                    videoId = video.id,
                                    streamKey = "audio",
                                    initialUrl = aacAudio.url,
                                    destination = tmpAudio,
                                    coordinator = coordinator,
                                    refreshUrl = {
                                        val fresh = extractor.fetchStreamBundle(video.url).getOrNull() ?: return@downloadStreamSmart null
                                        AudioTrackSelector.selectDefaultTrack(
                                            tracks = fresh.audioTracks,
                                            mode = prefs.defaultAudioMode,
                                            deviceLanguageTag = Locale.getDefault().toLanguageTag(),
                                            requireAacOrMp4 = true,
                                        )?.takeIf { AudioTrackSelector.isAacOrMp4Compatible(it) }?.url
                                    },
                                )
                            }
                            val results = awaitAll(vJob, aJob)
                            results[0] to results[1]
                        }
                        usedMode = if (vRes.mode == "chunked" || aRes.mode == "chunked") "chunked" else "single"
                        usedProtocol = vRes.protocol.ifBlank { aRes.protocol }
                        totalRetries = vRes.retries + aRes.retries

                        if (video.id in cancelledIds) throw CancellationException("Cancelled")

                        activeVideoProgress[video.id] = 0.90f
                        val combinedSize = tmpVideo.length() + tmpAudio.length()
                        activeTransfersMap[video.id] = DownloadTransferStats(
                            videoId = video.id,
                            bytesPerSec = 0L,
                            downloadedBytes = combinedSize,
                            totalBytes = combinedSize,
                            etaSeconds = null,
                            mode = "muxing",
                            protocol = usedProtocol,
                        )
                        publishAggregateProgress(force = true)

                        repository.updateDownloadProgress(
                            videoId = video.id,
                            status = DownloadStatus.MUXING.name,
                            progress = 0.90f,
                            downloaded = combinedSize,
                            total = combinedSize,
                            quality = resolvedBadge,
                        )

                        // Always mux strictly to local cacheDir temp MP4 first (never directly to SAF descriptor)
                        val muxResult = Mp4MuxerHelper.muxAvcAndAac(tmpVideo, tmpAudio, finalTempFile)
                        if (muxResult.isFailure) {
                            DiagnosticsLogger.recordNonFatal(
                                tag = "DownloadManager",
                                message = "MediaMuxer failed for ${video.id}; trying Media3 Transformer lossless remux",
                                throwable = muxResult.exceptionOrNull(),
                            )
                            val transformerResult = Mp4MuxerHelper.remuxWithTransformer(
                                context = context,
                                videoFile = tmpVideo,
                                audioFile = tmpAudio,
                                outputFile = finalTempFile,
                            )
                            if (transformerResult.isFailure) {
                                DiagnosticsLogger.recordNonFatal(
                                    tag = "DownloadManager",
                                    message = "Transformer remux unavailable/failed for ${video.id}; falling back to progressive MP4",
                                    throwable = transformerResult.exceptionOrNull(),
                                )
                                val prog = bundle.progressiveOptions.firstOrNull {
                                    it.mimeType.contains("mp4", true) || it.codec.contains("avc", true)
                                } ?: bundle.progressiveOptions.firstOrNull()
                                    ?: error("MP4 muxing failed and no progressive stream available")
                                resolvedBadge = prog.qualityBadge
                                val pCoord = VideoTransferCoordinator(video.id, resolvedBadge, progressEnd = 0.94f)
                                val pRes = downloadStreamSmart(
                                    videoId = video.id,
                                    streamKey = "progressive",
                                    initialUrl = prog.url,
                                    destination = finalTempFile,
                                    coordinator = pCoord,
                                    refreshUrl = {
                                        val fresh = extractor.fetchStreamBundle(video.url).getOrNull() ?: return@downloadStreamSmart null
                                        (fresh.progressiveOptions.firstOrNull {
                                            it.mimeType.contains("mp4", true) || it.codec.contains("avc", true)
                                        } ?: fresh.progressiveOptions.firstOrNull())?.url
                                    },
                                )
                                usedMode = "progressive_${pRes.mode}"
                                usedProtocol = pRes.protocol
                                totalRetries += pRes.retries
                            }
                        }
                    } finally {
                        withContext(NonCancellable) {
                            runCatching { tmpVideo.delete() }
                            runCatching { tmpAudio.delete() }
                        }
                    }
                } else {
                    // Fallback to highest compatible progressive MP4 when no avc1 stream exists
                    val prog = bundle.progressiveOptions.firstOrNull {
                        it.mimeType.contains("mp4", true) || it.codec.contains("avc", true)
                    } ?: bundle.progressiveOptions.firstOrNull()
                        ?: error("No MP4-compatible stream available")
                    resolvedBadge = prog.qualityBadge
                    val pCoord = VideoTransferCoordinator(video.id, resolvedBadge, progressEnd = 0.94f)
                    val pRes = downloadStreamSmart(
                        videoId = video.id,
                        streamKey = "progressive",
                        initialUrl = prog.url,
                        destination = finalTempFile,
                        coordinator = pCoord,
                        refreshUrl = {
                            val fresh = extractor.fetchStreamBundle(video.url).getOrNull() ?: return@downloadStreamSmart null
                            (fresh.progressiveOptions.firstOrNull {
                                it.mimeType.contains("mp4", true) || it.codec.contains("avc", true)
                            } ?: fresh.progressiveOptions.firstOrNull())?.url
                        },
                    )
                    usedMode = "progressive_${pRes.mode}"
                    usedProtocol = pRes.protocol
                    totalRetries = pRes.retries
                }
            }

            if (video.id in cancelledIds) {
                throw CancellationException("Cancelled")
            }

            val targetFileName = "$sanitizedBase.$extension"
            val (savedUri, usedTreeUri) = writeOutputToDestination(
                sourceFile = finalTempFile,
                fileName = targetFileName,
                subfolderName = subfolderName,
                treeUriString = prefs.downloadFolderUri,
            )
            val finalSize = finalTempFile.length()

            repository.upsertDownload(
                DownloadEntity(
                    videoId = video.id,
                    url = video.url,
                    title = bundle.video.title.ifBlank { video.title },
                    channelName = bundle.video.channelName.ifBlank { video.channelName },
                    channelId = bundle.video.channelId.ifBlank { video.channelId },
                    durationSeconds = bundle.video.durationSeconds.takeIf { it > 0L } ?: video.durationSeconds,
                    thumbnailUrl = bundle.video.thumbnailUrl.ifBlank { video.thumbnailUrl },
                    localThumbnailPath = localThumbPath,
                    fileUri = savedUri,
                    treeUri = usedTreeUri,
                    subfolderName = subfolderName,
                    playlistId = req.playlistId,
                    playlistName = req.playlistName,
                    fileName = targetFileName,
                    qualityLabel = resolvedBadge,
                    isAudioOnly = isAudioOnly,
                    status = DownloadStatus.COMPLETED.name,
                    progress = 1f,
                    downloadedBytes = finalSize,
                    totalBytes = finalSize,
                    completedAt = System.currentTimeMillis(),
                ),
            )

            val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
            val sizeMb = finalSize / (1024.0 * 1024.0)
            val avgMbPerSec = sizeMb / elapsedSec
            DiagnosticsLogger.recordInfo(
                "DownloadBenchmark",
                String.format(
                    Locale.US,
                    "id=%s mode=%s proto=%s avg=%.2fMB/s size=%.2fMB elapsed=%.1fs retries=%d",
                    video.id,
                    usedMode,
                    usedProtocol.ifBlank { "unknown" },
                    avgMbPerSec,
                    sizeMb,
                    elapsedSec,
                    totalRetries,
                ),
            )
            activeVideoProgress[video.id] = 1f
            publishAggregateProgress(force = true)
        } finally {
            withContext(NonCancellable) {
                runCatching { finalTempFile.delete() }
            }
        }
    }

    private fun pickBestAvcVideo(videoOptions: List<StreamOption>, requestedHeight: Int): StreamOption? {
        val avcOnly = videoOptions.filter {
            val c = it.codec.lowercase()
            c.contains("avc") || c.contains("h264")
        }
        if (avcOnly.isEmpty()) return null
        val atOrBelow = avcOnly.filter { it.height in 1..requestedHeight }
        return if (atOrBelow.isNotEmpty()) {
            atOrBelow.maxWithOrNull(compareBy({ it.height }, { it.fps }, { it.bitrateKbps }))
        } else {
            avcOnly.minByOrNull { it.height }
        }
    }

    private suspend fun downloadStreamSmart(
        videoId: String,
        streamKey: String,
        initialUrl: String,
        destination: File,
        coordinator: VideoTransferCoordinator,
        refreshUrl: suspend () -> String?,
    ): StreamTransferResult {
        val currentUrl = AtomicReference(initialUrl)
        val urlRefreshed = AtomicBoolean(false)
        val retries = AtomicInteger(0)

        // Probe size & range support via lightweight HEAD request
        var contentLength = -1L
        var protocol = ""
        runCatching {
            val headReq = Request.Builder()
                .url(currentUrl.get())
                .head()
                .header("Accept-Encoding", "identity")
                .build()
            okHttpClient.newCall(headReq).execute().use { res ->
                protocol = res.protocol.toString()
                if (res.isSuccessful) {
                    val cl = res.header("Content-Length")?.toLongOrNull() ?: -1L
                    if (cl > 0L) contentLength = cl
                }
            }
        }
        coordinator.setProtocol(protocol)

        val chunks = if (contentLength > AppConfig.DOWNLOAD_MIN_CHUNKED_SIZE_BYTES) {
            DownloadChunkPlanner.planChunks(contentLength, AppConfig.DOWNLOAD_CHUNK_BYTES.toLong())
        } else {
            emptyList()
        }

        if (chunks.size >= 2) {
            coordinator.setMode("chunked")
            RandomAccessFile(destination, "rw").use { raf ->
                raf.setLength(contentLength)
            }
            val chunkBytes = AtomicLongArray(chunks.size)
            val chunkedAbortedToSingle = AtomicBoolean(false)
            val chunkSemaphore = Semaphore(AppConfig.DOWNLOAD_CHUNKS_PER_STREAM)
            val protoRef = AtomicReference(protocol)

            coroutineScope {
                chunks.map { chunk ->
                    async(Dispatchers.IO) {
                        chunkSemaphore.withPermit {
                            if (videoId in cancelledIds) throw CancellationException("Cancelled")
                            if (chunkedAbortedToSingle.get()) return@withPermit

                            var attempt = 0
                            while (true) {
                                if (videoId in cancelledIds) throw CancellationException("Cancelled")
                                if (chunkedAbortedToSingle.get()) return@withPermit

                                // Reset strictly THIS chunk's byte counter before each attempt so retries never inflate past 100%
                                chunkBytes.set(chunk.index, 0L)
                                val attemptStartMs = System.currentTimeMillis()
                                try {
                                    val req = Request.Builder()
                                        .url(currentUrl.get())
                                        .header("Range", "bytes=${chunk.start}-${chunk.end}")
                                        .header("Accept-Encoding", "identity")
                                        .build()

                                    okHttpClient.newCall(req).execute().use { response ->
                                        protoRef.set(response.protocol.toString())
                                        coordinator.setProtocol(response.protocol.toString())

                                        if (response.code == 403 || response.code == 410) {
                                            if (urlRefreshed.compareAndSet(false, true)) {
                                                val fresh = refreshUrl()
                                                if (!fresh.isNullOrBlank()) {
                                                    currentUrl.set(fresh)
                                                    retries.incrementAndGet()
                                                    coordinator.addRetry()
                                                    throw RetryableStreamException("URL refreshed after HTTP ${response.code}")
                                                }
                                            }
                                            error("HTTP ${response.code} downloading chunk ${chunk.index}")
                                        }

                                        // Safeguard: require BOTH HTTP 206 AND matching Content-Range start byte
                                        val validatedStart = if (response.code == 206) {
                                            DownloadChunkPlanner.parseAndValidateContentRangeStart(
                                                contentRangeHeader = response.header("Content-Range"),
                                                expectedStart = chunk.start,
                                            )
                                        } else null

                                        if (validatedStart == null) {
                                            chunkedAbortedToSingle.set(true)
                                            return@withPermit
                                        }

                                        val body = response.body ?: error("Empty body for chunk ${chunk.index}")
                                        var writtenInChunk = 0L
                                        val expectedLen = chunk.length
                                        val buf = ByteArray(AppConfig.DOWNLOAD_BUFFER_BYTES)

                                        // Safeguard: independent RandomAccessFile handle per chunk worker closed via .use
                                        body.byteStream().use { input ->
                                            RandomAccessFile(destination, "rw").use { raf ->
                                                raf.seek(chunk.start)
                                                while (true) {
                                                    if (videoId in cancelledIds) throw CancellationException("Cancelled")
                                                    if (chunkedAbortedToSingle.get()) return@withPermit
                                                    val read = input.read(buf)
                                                    if (read < 0) break
                                                    val remaining = expectedLen - writtenInChunk
                                                    val toWrite = read.toLong().coerceAtMost(remaining).toInt()
                                                    if (toWrite > 0) {
                                                        raf.write(buf, 0, toWrite)
                                                        writtenInChunk += toWrite
                                                        chunkBytes.set(chunk.index, writtenInChunk)
                                                        coordinator.onStreamProgress(
                                                            streamKey = streamKey,
                                                            downloaded = sumChunkArray(chunkBytes),
                                                            total = contentLength,
                                                        )
                                                    }
                                                    val elapsedMs = System.currentTimeMillis() - attemptStartMs
                                                    if (elapsedMs >= 5_000L && writtenInChunk < expectedLen) {
                                                        val bps = (writtenInChunk * 1000L) / elapsedMs.coerceAtLeast(1L)
                                                        if (bps < AppConfig.DOWNLOAD_STALL_MIN_BYTES_PER_SEC) {
                                                            throw IOException("Chunk ${chunk.index} stalled at ${bps / 1024} KB/s")
                                                        }
                                                    }
                                                    if (writtenInChunk >= expectedLen) break
                                                }
                                            }
                                        }

                                        if (writtenInChunk != expectedLen) {
                                            throw IOException("Incomplete chunk ${chunk.index}: $writtenInChunk / $expectedLen")
                                        }
                                    }
                                    return@withPermit
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (re: RetryableStreamException) {
                                    attempt++
                                    if (attempt > AppConfig.DOWNLOAD_CHUNK_MAX_RETRIES) throw re
                                    chunkBytes.set(chunk.index, 0L)
                                    delay(350L * attempt)
                                } catch (t: Throwable) {
                                    attempt++
                                    retries.incrementAndGet()
                                    coordinator.addRetry()
                                    chunkBytes.set(chunk.index, 0L)
                                    if (attempt > AppConfig.DOWNLOAD_CHUNK_MAX_RETRIES) throw t
                                    delay(500L * attempt)
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            if (!chunkedAbortedToSingle.get()) {
                coordinator.onStreamProgress(streamKey, contentLength, contentLength, force = true)
                return StreamTransferResult(
                    mode = "chunked",
                    protocol = protoRef.get(),
                    retries = retries.get(),
                    downloadedBytes = contentLength,
                )
            }
            // Fallback cleanly to single-stream GET if CDN ignored Range or returned mismatched Content-Range
            runCatching { destination.delete() }
        }

        coordinator.setMode("single")
        return downloadSingleStream(
            videoId = videoId,
            streamKey = streamKey,
            currentUrl = currentUrl,
            urlRefreshed = urlRefreshed,
            destination = destination,
            coordinator = coordinator,
            refreshUrl = refreshUrl,
            retries = retries,
        )
    }

    private suspend fun downloadSingleStream(
        videoId: String,
        streamKey: String,
        currentUrl: AtomicReference<String>,
        urlRefreshed: AtomicBoolean,
        destination: File,
        coordinator: VideoTransferCoordinator,
        refreshUrl: suspend () -> String?,
        retries: AtomicInteger,
    ): StreamTransferResult {
        var attempt = 0
        while (true) {
            if (videoId in cancelledIds) throw CancellationException("Cancelled")
            try {
                val request = Request.Builder()
                    .url(currentUrl.get())
                    .header("Accept-Encoding", "identity")
                    .build()
                var proto = ""
                var downloaded = 0L
                okHttpClient.newCall(request).execute().use { response ->
                    proto = response.protocol.toString()
                    coordinator.setProtocol(proto)
                    if (response.code == 403 || response.code == 410) {
                        if (urlRefreshed.compareAndSet(false, true)) {
                            val fresh = refreshUrl()
                            if (!fresh.isNullOrBlank()) {
                                currentUrl.set(fresh)
                                retries.incrementAndGet()
                                coordinator.addRetry()
                                throw RetryableStreamException("URL refreshed after HTTP ${response.code}")
                            }
                        }
                        error("HTTP ${response.code} downloading stream")
                    }
                    if (!response.isSuccessful) error("HTTP ${response.code} downloading stream")
                    val body = response.body ?: error("Empty download body")
                    val total = body.contentLength().coerceAtLeast(1L)
                    body.byteStream().use { input ->
                        FileOutputStream(destination).use { output ->
                            val buf = ByteArray(AppConfig.DOWNLOAD_BUFFER_BYTES)
                            while (true) {
                                if (videoId in cancelledIds) throw CancellationException("Cancelled")
                                val read = input.read(buf)
                                if (read < 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                coordinator.onStreamProgress(
                                    streamKey = streamKey,
                                    downloaded = downloaded,
                                    total = total,
                                )
                            }
                            output.flush()
                        }
                    }
                    coordinator.onStreamProgress(
                        streamKey = streamKey,
                        downloaded = downloaded,
                        total = total.coerceAtLeast(downloaded),
                        force = true,
                    )
                }
                return StreamTransferResult(
                    mode = "single",
                    protocol = proto,
                    retries = retries.get(),
                    downloadedBytes = downloaded,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (re: RetryableStreamException) {
                attempt++
                if (attempt > AppConfig.DOWNLOAD_CHUNK_MAX_RETRIES) throw re
                delay(350L * attempt)
            } catch (t: Throwable) {
                attempt++
                retries.incrementAndGet()
                coordinator.addRetry()
                if (attempt > AppConfig.DOWNLOAD_CHUNK_MAX_RETRIES) throw t
                delay(500L * attempt)
            }
        }
    }

    private fun sumChunkArray(array: AtomicLongArray): Long {
        var total = 0L
        for (i in 0 until array.length()) {
            total += array.get(i)
        }
        return total
    }

    private class RetryableStreamException(message: String) : IOException(message)

    /**
     * Writes the finished media file to either the user's SAF folder or app-private storage.
     * Uses sequential 256 KB buffered copy and verifies exact byte size.
     */
    private fun writeOutputToDestination(
        sourceFile: File,
        fileName: String,
        subfolderName: String?,
        treeUriString: String?,
    ): Pair<String, String?> {
        val expectedBytes = sourceFile.length()
        require(expectedBytes > 0L) { "Source media file is empty" }

        if (!treeUriString.isNullOrBlank()) {
            var createdSafUri: Uri? = null
            val safResult = runCatching {
                val root = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString))
                    ?: error("SAF folder unavailable")
                val targetDir = if (!subfolderName.isNullOrBlank()) {
                    root.findFile(subfolderName)?.takeIf { it.isDirectory }
                        ?: root.createDirectory(subfolderName)
                        ?: error("Could not create subfolder")
                } else {
                    root
                }
                targetDir.findFile(fileName)?.delete()
                val created = targetDir.createFile("application/octet-stream", fileName)
                    ?: error("Could not create SAF file")
                var finalUri = created.uri
                createdSafUri = finalUri
                // Capture new URI returned by DocumentsContract.renameDocument so DB never stores stale URIs
                if (created.name != fileName) {
                    runCatching {
                        DocumentsContract.renameDocument(context.contentResolver, created.uri, fileName)
                    }.getOrNull()?.let { renamed ->
                        finalUri = renamed
                        createdSafUri = renamed
                    }
                }
                context.contentResolver.openOutputStream(finalUri)?.use { out: OutputStream ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, AppConfig.SAF_COPY_BUFFER_BYTES)
                    }
                    out.flush()
                } ?: error("Failed to open SAF output stream")
                val copiedSize = DocumentFile.fromSingleUri(context, finalUri)?.length() ?: -1L
                if (copiedSize > 0L && copiedSize != expectedBytes) {
                    error("SAF copy size mismatch (expected=$expectedBytes, actual=$copiedSize)")
                }
                finalUri.toString() to treeUriString
            }
            if (safResult.isSuccess) return safResult.getOrThrow()
            createdSafUri?.let { orphanUri ->
                runCatching {
                    DocumentFile.fromSingleUri(context, orphanUri)?.delete()
                }
            }
            DiagnosticsLogger.recordNonFatal(
                tag = "DownloadManager",
                message = "SAF write failed; falling back to app storage",
                throwable = safResult.exceptionOrNull(),
            )
        }

        val targetDir = if (!subfolderName.isNullOrBlank()) {
            File(defaultDownloadDir, subfolderName).apply { mkdirs() }
        } else {
            defaultDownloadDir
        }
        val destFile = File(targetDir, fileName)
        FileInputStream(sourceFile).use { input ->
            FileOutputStream(destFile).use { out ->
                input.copyTo(out, AppConfig.SAF_COPY_BUFFER_BYTES)
                out.flush()
            }
        }
        if (!destFile.exists() || destFile.length() != expectedBytes) {
            error("Local file copy verification failed for ${destFile.name}")
        }
        return destFile.absolutePath to null
    }

    private fun downloadThumbnailLocally(videoId: String, url: String): String? {
        if (url.isBlank()) return null
        return runCatching {
            val dest = File(thumbDir, "$videoId.jpg")
            val req = Request.Builder().url(url).build()
            okHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                res.body?.byteStream()?.use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
            }
            dest.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        }.getOrNull()
    }

    private fun startDownloadService() {
        runCatching {
            val intent = Intent(context, LumenDownloadService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopDownloadService() {
        runCatching {
            context.stopService(Intent(context, LumenDownloadService::class.java))
        }
    }
}
