package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.audiofx.LoudnessEnhancer
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import com.example.BuildConfig
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.example.config.AppConfig
import com.example.data.network.ConnectivityMonitor
import com.example.data.network.PlayabilityException
import com.example.data.network.SponsorBlockClient
import com.example.data.network.YouTubeExtractorService
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.PreferencesManager
import com.example.data.repository.LumenRepository
import com.example.diagnostics.DiagnosticsLogger
import com.example.domain.AudioTrackSelector
import com.example.domain.PaletteCache
import com.example.model.AudioTrackOption
import com.example.model.CaptionTextSize
import com.example.model.ChannelItem
import com.example.model.ChapterItem
import com.example.model.CommentItem
import com.example.model.DefaultAudioMode
import com.example.model.DefaultCaptionsMode
import com.example.model.FullscreenResizeMode
import com.example.model.LumenRepeatMode
import com.example.model.PlaybackProgress
import com.example.model.PlaybackScope
import com.example.model.PlayerSheetState
import com.example.model.QualityBadgeFormatter
import com.example.model.QueueEntry
import com.example.model.ResolutionTierResolver
import com.example.model.ResolvedStreamBundle
import com.example.model.SponsorSegment
import com.example.model.StreamErrorInfo
import com.example.model.StreamOption
import com.example.model.SubtitleOption
import com.example.model.TimedCue
import com.example.model.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.Page
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

@Immutable
data class SkipUndoState(
    val segment: SponsorSegment,
    val returnToMs: Long,
)

@Immutable
data class PlaybackUiState(
    val activeVideo: VideoItem? = null,
    val queue: List<VideoItem> = emptyList(),
    val queueEntries: List<QueueEntry> = emptyList(),
    val currentIndex: Int = -1,
    val scope: PlaybackScope = PlaybackScope.GENERAL_FEED,
    val sheetState: PlayerSheetState = PlayerSheetState.HIDDEN,
    val isLoadingStream: Boolean = false,
    val isRetryingStream: Boolean = false,
    val retryStatusMessage: String? = null,
    val streamError: StreamErrorInfo? = null,
    val activeQualityBadge: String = "",
    val selectedQualityLabel: String = "Auto",
    val activeDefaultQualityLabel: String = "Auto",
    val sessionQualityOverride: String? = null,
    val actualPlayingHeight: Int = 0,
    val qualityFallbackNote: String? = null,
    val availableVideoOptions: List<StreamOption> = emptyList(),
    val availableAudioTracks: List<AudioTrackOption> = emptyList(),
    val selectedAudioTrack: AudioTrackOption? = null,
    val availableSubtitles: List<SubtitleOption> = emptyList(),
    val selectedSubtitle: SubtitleOption? = null,
    val subtitlesEnabled: Boolean = false,
    val activeCues: List<TimedCue> = emptyList(),
    val isLoadingCaptions: Boolean = false,
    val subtitleRevision: Long = 0L,
    val captionTextSize: CaptionTextSize = CaptionTextSize.NORMAL,
    val isAudioOnly: Boolean = false,
    val isBackgroundAudioMode: Boolean = false,
    val isPipEnabled: Boolean = AppConfig.DEFAULT_PIP_ENABLED,
    val videoBackgroundPlayOverride: Boolean? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val basePlaybackSpeed: Float = 1.0f,
    val activePlaybackSpeed: Float = 1.0f,
    val longPressBoostSpeed: Float = 2.0f,
    val doubleTapSeekSeconds: Int = 10,
    val isTempSpeedBoostActive: Boolean = false,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: LumenRepeatMode = LumenRepeatMode.OFF,
    val sleepTimerRemainingSec: Int? = null,
    val isSkipSilenceEnabled: Boolean = false,
    val isLoudnessNormEnabled: Boolean = false,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val skipUndo: SkipUndoState? = null,
    val dismissedHighlightUuids: Set<String> = emptySet(),
    val chapters: List<ChapterItem> = emptyList(),
    val description: String = "",
    val descriptionType: String = "PLAIN_TEXT",
    val uploadDateDetailText: String = "",
    val subscriberCount: Long = -1L,
    val likeCount: Long = -1L,
    val isActiveVideoLiked: Boolean = false,
    val isActiveVideoDisliked: Boolean = false,
    val isActiveVideoWatchLater: Boolean = false,
    val isActiveChannelSubscribed: Boolean = false,
    val comments: List<CommentItem> = emptyList(),
    val commentsTotalCount: Int = -1,
    val isLoadingComments: Boolean = false,
    val commentsError: String? = null,
    val commentsHasMore: Boolean = false,
    val ambientColor: Color = Color(0xFF28121B),
    val isZoomToFill: Boolean = false,
    val resumeBannerPositionMs: Long? = null,
    val playlistTitle: String? = null,
    val preloadedThumbnailUrls: List<String> = emptyList(),
) {
    /** Convenience aliases preserving clean call sites across UI components. */
    val userSelectedSpeed: Float get() = basePlaybackSpeed
    val playbackSpeed: Float get() = basePlaybackSpeed
    val isTempFastForward: Boolean get() = isTempSpeedBoostActive
    val effectiveSpeed: Float get() = if (isTempSpeedBoostActive) longPressBoostSpeed else basePlaybackSpeed
    val isBackgroundPlayEffective: Boolean get() = videoBackgroundPlayOverride ?: isBackgroundAudioMode
}

@OptIn(UnstableApi::class)
class PlaybackController(
    private val context: Context,
    private val repository: LumenRepository,
    private val extractor: YouTubeExtractorService,
    private val sponsorBlockClient: SponsorBlockClient,
    private val mediaSourceBuilder: MediaSourceBuilder,
    private val preferencesManager: PreferencesManager,
    private val connectivityMonitor: ConnectivityMonitor,
    private val paletteCache: PaletteCache,
    private val okHttpClient: OkHttpClient,
    private val queuePreloader: QueuePreloader = QueuePreloader(context, extractor),
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            DiagnosticsLogger.recordNonFatal("PlaybackScope", "Unhandled coroutine error", throwable)
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)

    private val sponsorBlockController = SponsorBlockController()
    private val historyTracker = WatchHistoryTracker(repository)
    private val radioCoordinator = QueueRadioCoordinator(repository)

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    /**
     * Isolated fast-updating progress flow read EXCLUSIVELY by the Canvas PlaybackScrubber
     * so 120ms ticks never recompose the video surface, controls, comments, or queue list.
     */
    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    private val _subscribeBannerEvent = MutableStateFlow<ChannelItem?>(null)
    val subscribeBannerEvent: StateFlow<ChannelItem?> = _subscribeBannerEvent.asStateFlow()

    fun clearSubscribeBannerEvent() {
        _subscribeBannerEvent.value = null
    }

    private val _playerNoticeEvent = MutableStateFlow<String?>(null)
    val playerNoticeEvent: StateFlow<String?> = _playerNoticeEvent.asStateFlow()

    fun clearPlayerNoticeEvent() {
        _playerNoticeEvent.value = null
    }

    private var lastLoggedCueKey: String? = null
    private var resumeBannerJob: Job? = null
    private var dislikeObserverJob: Job? = null

    private val subtitleCache = SidecarSubtitleCache(SidecarSubtitleCache.DEFAULT_MAX_ENTRIES)
    private val subtitleRequestToken = AtomicLong(0L)
    private var subtitleFetchJob: Job? = null
    private val queueEntryIdSeq = AtomicLong(0L)

    private fun newQueueEntry(video: VideoItem): QueueEntry =
        QueueEntry(queueEntryId = "qe_${queueEntryIdSeq.incrementAndGet()}_${video.id}", video = video)

    private fun wrapQueueEntries(videos: List<VideoItem>): List<QueueEntry> =
        videos.map { newQueueEntry(it) }

    private var player: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var bandwidthMeter: DefaultBandwidthMeter? = null
    private val adaptivePolicy = AdaptiveQualityPolicy()
    private var smoothedBandwidthBps: Long = 0L
    private var bandwidthSampleCount: Int = 0
    private var lastAdaptiveSwitchElapsedMs: Long = 0L
    private var lastAdaptiveEvalElapsedMs: Long = 0L
    private var wasPlayingBeforeBuffer: Boolean = false
    private val recentRebufferTimestamps = ArrayDeque<Long>()
    private var manualAudioTrackOverrideId: String? = null
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private val sessionToken = AtomicLong(0L)
    private var loadJob: Job? = null
    private var radioFetchJob: Job? = null
    private var retryJob: Job? = null
    private var progressTickJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var undoToastJob: Job? = null
    private var likeObserverJob: Job? = null
    private var watchLaterObserverJob: Job? = null
    private var subObserverJob: Job? = null

    private var activeBundle: ResolvedStreamBundle? = null
    private var activeVideoOption: StreamOption? = null
    private var commentsNextPage: Page? = null
    private var commentsUrl: String = ""

    // Tracks multi-tier retry pass per videoId (max 1 full 3-step ladder per video load)
    private var retryVideoId: String = ""
    private var retryStep: Int = 0
    private var healthyPlaybackStartMs: Long = 0L

    private var currentPrefs = AppPreferences()

    @Volatile
    private var isApplyingSpeedProgrammatically = false

    @Volatile
    private var activeLocalFileUri: String? = null

    fun getActiveLocalFileUri(): String? = activeLocalFileUri

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching(block).onFailure {
                DiagnosticsLogger.recordNonFatal("PlaybackMain", "Error on main player op", it)
            }
        } else {
            scope.launch(Dispatchers.Main.immediate) {
                runCatching(block).onFailure {
                    DiagnosticsLogger.recordNonFatal("PlaybackMain", "Error on dispatched player op", it)
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying && player?.playbackState == Player.STATE_READY) {
                wasPlayingBeforeBuffer = true
                if (healthyPlaybackStartMs == 0L) {
                    healthyPlaybackStartMs = SystemClock.elapsedRealtime()
                }
            } else {
                healthyPlaybackStartMs = 0L
                if (player?.playbackState == Player.STATE_READY && !isPlaying) {
                    wasPlayingBeforeBuffer = false
                }
            }
            _uiState.update { it.copy(isPlaying = isPlaying) }
            _progress.update {
                it.copy(
                    isPlaying = isPlaying,
                    positionTimestampMs = SystemClock.elapsedRealtime(),
                )
            }
            if (!isPlaying) {
                flushWatchHistory()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_READY && player?.isPlaying == true) {
                wasPlayingBeforeBuffer = true
                if (healthyPlaybackStartMs == 0L) {
                    healthyPlaybackStartMs = SystemClock.elapsedRealtime()
                }
            } else if (buffering) {
                healthyPlaybackStartMs = 0L
                if (wasPlayingBeforeBuffer) {
                    val now = SystemClock.elapsedRealtime()
                    recentRebufferTimestamps.addLast(now)
                    while (recentRebufferTimestamps.isNotEmpty() &&
                        now - recentRebufferTimestamps.first() > AdaptiveQualityPolicy.REBUFFER_WINDOW_MS
                    ) {
                        recentRebufferTimestamps.removeFirst()
                    }
                    maybeAdaptQualityForBandwidth(forceImmediate = true)
                }
            } else if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                healthyPlaybackStartMs = 0L
                wasPlayingBeforeBuffer = false
            }
            _uiState.update { it.copy(isBuffering = buffering, subtitleRevision = it.subtitleRevision + 1L) }
            _progress.update { it.copy(isBuffering = buffering) }
            if (playbackState == Player.STATE_ENDED) {
                setTempSpeedBoost(false)
                flushWatchHistory()
                handleTrackEnded()
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            // Never overwrite basePlaybackSpeed from ExoPlayer callbacks — breaks the 2x feedback loop.
            val newSpeed = playbackParameters.speed
            if (!isApplyingSpeedProgrammatically) {
                _uiState.update { it.copy(activePlaybackSpeed = newSpeed, subtitleRevision = it.subtitleRevision + 1L) }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            _uiState.update { it.copy(subtitleRevision = it.subtitleRevision + 1L) }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            setTempSpeedBoost(false)
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _uiState.update {
                    if (it.videoWidth == videoSize.width && it.videoHeight == videoSize.height) it
                    else it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height)
                }
            }
        }

        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
            // Native ExoPlayer cues are ignored; Sidecar SubtitleOverlay renders all captions.
        }

        override fun onPlayerError(error: PlaybackException) {
            healthyPlaybackStartMs = 0L
            setTempSpeedBoost(false)
            handlePlaybackError(error)
        }
    }

    init {
        scope.launch {
            preferencesManager.preferences.collect { prefs ->
                currentPrefs = prefs
                historyTracker.isPaused = prefs.pauseWatchHistory
                _uiState.update {
                    it.copy(
                        isSkipSilenceEnabled = prefs.skipSilenceEnabled,
                        isLoudnessNormEnabled = prefs.loudnessNormEnabled,
                        isBackgroundAudioMode = prefs.backgroundAudioMode,
                        isPipEnabled = prefs.pipEnabled,
                        activeDefaultQualityLabel = activeDefaultQualityLabel(),
                        captionTextSize = prefs.captionTextSize,
                        longPressBoostSpeed = prefs.longPressBoostSpeed,
                        doubleTapSeekSeconds = prefs.doubleTapSeekSeconds,
                    )
                }
                player?.let { p ->
                    runCatching { p.skipSilenceEnabled = prefs.skipSilenceEnabled }
                }
                applyTrackSelectorAudioPreference(prefs.defaultAudioMode, manualLocaleOverride = null)
                applyLoudnessNorm(prefs.loudnessNormEnabled)
            }
        }

        // Network handoff recovery (Wi-Fi <-> 5G/4G)
        var lastEpoch = connectivityMonitor.status.value.networkEpoch
        scope.launch {
            connectivityMonitor.status.collect { net ->
                if (net.networkEpoch != lastEpoch) {
                    lastEpoch = net.networkEpoch
                    // Reset EMA bandwidth estimate on network switch so Wi-Fi speed doesn't leak onto Mobile
                    smoothedBandwidthBps = 0L
                    bandwidthSampleCount = 0
                    recentRebufferTimestamps.clear()
                    _uiState.update { it.copy(activeDefaultQualityLabel = activeDefaultQualityLabel()) }
                    val p = player
                    val active = _uiState.value.activeVideo
                    if (net.isOnline && p != null && p.playerError != null && active != null) {
                        retryVideoId = ""
                        retryStep = 0
                        healthyPlaybackStartMs = 0L
                        p.prepare()
                        p.playWhenReady = true
                        _uiState.update { it.copy(streamError = null, isRetryingStream = false) }
                    }
                }
            }
        }
    }

    fun attachPlayer(
        exoPlayer: ExoPlayer,
        selector: DefaultTrackSelector? = null,
        meter: DefaultBandwidthMeter? = null,
    ) {
        runOnMain {
            if (player === exoPlayer && trackSelector === selector && bandwidthMeter === meter) return@runOnMain
            player?.removeListener(playerListener)
            player = exoPlayer
            trackSelector = selector
            bandwidthMeter = meter
            exoPlayer.addListener(playerListener)
            runCatching { exoPlayer.skipSilenceEnabled = currentPrefs.skipSilenceEnabled }
            applyTrackSelectorAudioPreference(currentPrefs.defaultAudioMode, manualLocaleOverride = null)
            val targetBase = _uiState.value.basePlaybackSpeed
            isApplyingSpeedProgrammatically = true
            try {
                runCatching { exoPlayer.setPlaybackParameters(PlaybackParameters(targetBase, 1.0f)) }
            } finally {
                isApplyingSpeedProgrammatically = false
            }
            _uiState.update { it.copy(isTempSpeedBoostActive = false, activePlaybackSpeed = targetBase) }
            applyLoudnessNorm(currentPrefs.loudnessNormEnabled)
            startProgressTicker()
        }
    }

    /** Receives live throughput samples from ExoPlayer's shared DefaultBandwidthMeter. */
    fun onBandwidthSample(elapsedMs: Long, bytesTransferred: Long, bitrateEstimate: Long) {
        val sampleBps = when {
            elapsedMs >= 50L && bytesTransferred >= 16_384L -> (bytesTransferred * 8_000L) / elapsedMs
            bitrateEstimate > 0L -> bitrateEstimate
            else -> return
        }
        val blendedSample = if (bitrateEstimate > 0L && sampleBps > 0L) {
            (sampleBps * 0.65 + bitrateEstimate * 0.35).toLong()
        } else {
            sampleBps
        }
        if (blendedSample > 0L) {
            smoothedBandwidthBps = adaptivePolicy.updateEma(smoothedBandwidthBps, blendedSample)
            bandwidthSampleCount++
        }
    }

    private fun applyTrackSelectorAudioPreference(
        mode: DefaultAudioMode,
        manualLocaleOverride: String?,
    ) {
        val sel = trackSelector ?: return
        runOnMain {
            runCatching {
                val builder = sel.buildUponParameters()
                if (!manualLocaleOverride.isNullOrBlank()) {
                    builder.setPreferredAudioLanguages(manualLocaleOverride)
                } else if (mode == DefaultAudioMode.DEVICE_LANGUAGE) {
                    builder.setPreferredAudioLanguages(Locale.getDefault().toLanguageTag())
                } else {
                    // Explicitly clear preferredAudioLanguages so ExoPlayer never auto-picks device locale
                    builder.setPreferredAudioLanguages()
                }
                sel.setParameters(builder.build())
            }
        }
    }

    private fun applyTrackSelectorTextPreference(enabled: Boolean, languageCode: String?) {
        val sel = trackSelector ?: return
        runOnMain {
            runCatching {
                val builder = sel.buildUponParameters()
                if (enabled && !languageCode.isNullOrBlank()) {
                    builder
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setPreferredTextLanguage(languageCode)
                        .setIgnoredTextSelectionFlags(0)
                } else {
                    builder
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .setPreferredTextLanguage(null)
                }
                sel.setParameters(builder.build())
            }
        }
    }

    fun detachPlayer() {
        runOnMain {
            setTempSpeedBoost(false)
            flushWatchHistory()
            progressTickJob?.cancel()
            player?.removeListener(playerListener)
            player = null
            trackSelector = null
            bandwidthMeter = null
            mediaControllerFuture?.let { MediaController.releaseFuture(it) }
            mediaControllerFuture = null
            releaseLoudnessEnhancer()
        }
    }

    fun getPlayerOrNull(): ExoPlayer? = player

    fun onAudioSessionIdChanged(audioSessionId: Int) {
        releaseLoudnessEnhancer()
        if (currentPrefs.loudnessNormEnabled && audioSessionId > 0 && audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            createLoudnessEnhancerSafely(audioSessionId)
        }
    }

    private fun createLoudnessEnhancerSafely(sessionId: Int) {
        if (sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) return
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(sessionId).apply {
                setTargetGain(250) // +2.5 dB gentle normalization to avoid clipping
                enabled = true
            }
        }.onFailure {
            DiagnosticsLogger.recordNonFatal("LoudnessEnhancer", "Unable to bind audio session $sessionId", it)
            releaseLoudnessEnhancer()
        }
    }

    private fun applyLoudnessNorm(enabled: Boolean) {
        val p = player ?: return
        if (!enabled) {
            runCatching { loudnessEnhancer?.enabled = false }
            return
        }
        val sessionId = runCatching { p.audioSessionId }.getOrDefault(C.AUDIO_SESSION_ID_UNSET)
        if (sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET) return
        if (loudnessEnhancer == null) {
            createLoudnessEnhancerSafely(sessionId)
        } else {
            runCatching { loudnessEnhancer?.enabled = true }.onFailure {
                releaseLoudnessEnhancer()
                createLoudnessEnhancerSafely(sessionId)
            }
        }
    }

    private fun releaseLoudnessEnhancer() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
    }

    /**
     * Binds to LumenPlaybackService via Media3 SessionToken + MediaController instead of calling
     * startForegroundService() prematurely before NewPipeExtractor finishes extracting streams.
     * Media3's MediaSessionService promotes itself to foreground automatically once a real
     * MediaItem begins preparing/playing.
     */
    private fun ensureServiceStarted() {
        if (player != null) return
        val existingFuture = mediaControllerFuture
        if (existingFuture != null && !existingFuture.isCancelled) return
        runOnMain {
            if (player != null) return@runOnMain
            runCatching {
                val token = SessionToken(context, ComponentName(context, LumenPlaybackService::class.java))
                val future = MediaController.Builder(context, token).buildAsync()
                mediaControllerFuture = future
                future.addListener(
                    {
                        runCatching {
                            future.get()
                        }.onFailure { err ->
                            DiagnosticsLogger.recordNonFatal("PlaybackService", "MediaController connection failed", err)
                            mediaControllerFuture = null
                        }
                    },
                    ContextCompat.getMainExecutor(context),
                )
            }.onFailure {
                DiagnosticsLogger.recordNonFatal("PlaybackService", "Failed to bind LumenPlaybackService", it)
                mediaControllerFuture = null
            }
        }
    }

    private fun resetProgressSynchronously(video: VideoItem) {
        _progress.value = PlaybackProgress(
            videoId = video.id,
            positionMs = 0L,
            bufferedPositionMs = 0L,
            durationMs = video.durationMs,
            positionTimestampMs = SystemClock.elapsedRealtime(),
            isPlaying = false,
            isBuffering = true,
        )
        sponsorBlockController.resetForVideo(video.id)
        historyTracker.reset()
        retryVideoId = video.id
        retryStep = 0
        healthyPlaybackStartMs = 0L
        wasPlayingBeforeBuffer = false
        lastAdaptiveSwitchElapsedMs = 0L
        lastAdaptiveEvalElapsedMs = 0L
        recentRebufferTimestamps.clear()
        resetTempSpeedBoost()
    }

    private fun flushWatchHistory() {
        val active = _uiState.value.activeVideo ?: return
        val pos = runCatching { player?.currentPosition }.getOrNull() ?: _progress.value.positionMs
        val dur = _progress.value.durationMs.coerceAtLeast(active.durationMs)
        historyTracker.flushNow(scope, active.id, pos.coerceAtLeast(0L), dur)
    }

    fun playSingleVideo(
        video: VideoItem,
        openExpanded: Boolean = true,
        forceAudioOnly: Boolean = false,
        startPositionMs: Long? = null,
    ) {
        flushWatchHistory()
        ensureServiceStarted()
        val token = sessionToken.incrementAndGet()
        radioFetchJob?.cancel()
        loadJob?.cancel()
        retryJob?.cancel()
        queuePreloader.cancelAll()
        activeBundle = null
        activeVideoOption = null
        commentsNextPage = null
        commentsUrl = ""
        resetProgressSynchronously(video)
        radioCoordinator.markPlayed(video.id)

        val initialEntries = listOf(newQueueEntry(video))
        val initSpeed = currentPrefs.defaultPlaybackSpeed.coerceIn(0.5f, 2.0f)
        _uiState.update {
            it.copy(
                activeVideo = video,
                queue = listOf(video),
                queueEntries = initialEntries,
                currentIndex = 0,
                scope = PlaybackScope.GENERAL_FEED,
                playlistTitle = null,
                sheetState = if (openExpanded) PlayerSheetState.EXPANDED else PlayerSheetState.MINI,
                isLoadingStream = true,
                isRetryingStream = false,
                retryStatusMessage = null,
                streamError = null,
                sessionQualityOverride = null,
                qualityFallbackNote = null,
                actualPlayingHeight = 0,
                selectedQualityLabel = if (forceAudioOnly) "Audio Only" else "Auto",
                basePlaybackSpeed = initSpeed,
                activePlaybackSpeed = initSpeed,
                isTempSpeedBoostActive = false,
                isAudioOnly = forceAudioOnly,
                videoBackgroundPlayOverride = null,
                videoWidth = 0,
                videoHeight = 0,
                sponsorSegments = emptyList(),
                skipUndo = null,
                dismissedHighlightUuids = emptySet(),
                chapters = emptyList(),
                description = "",
                descriptionType = "PLAIN_TEXT",
                uploadDateDetailText = video.uploadDateDetailText,
                comments = emptyList(),
                commentsTotalCount = -1,
                commentsHasMore = false,
                commentsError = null,
            )
        }
        observeActiveVideoFlags(video)
        extractAmbientColorAsync(video)
        launchStreamForVideo(
            video = video,
            token = token,
            fetchRelatedForUpNext = true,
            forceAudioOnly = forceAudioOnly,
            overrideResumeMs = startPositionMs,
        )
    }

    fun playPlaylist(
        videos: List<VideoItem>,
        startIndex: Int = 0,
        playlistTitle: String? = null,
        shuffle: Boolean = false,
        openExpanded: Boolean = true,
    ) {
        if (videos.isEmpty()) return
        flushWatchHistory()
        ensureServiceStarted()
        val token = sessionToken.incrementAndGet()
        radioFetchJob?.cancel()
        loadJob?.cancel()
        retryJob?.cancel()
        queuePreloader.cancelAll()
        activeBundle = null
        activeVideoOption = null

        val ordered = if (shuffle) videos.shuffled() else videos
        val safeIndex = if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex)
        val target = ordered[safeIndex]
        resetProgressSynchronously(target)
        radioCoordinator.markPlayed(target.id)

        val initSpeed = currentPrefs.defaultPlaybackSpeed.coerceIn(0.5f, 2.0f)
        _uiState.update {
            it.copy(
                activeVideo = target,
                queue = ordered,
                queueEntries = wrapQueueEntries(ordered),
                currentIndex = safeIndex,
                scope = PlaybackScope.PLAYLIST,
                playlistTitle = playlistTitle,
                isShuffleEnabled = shuffle,
                sheetState = if (openExpanded) PlayerSheetState.EXPANDED else PlayerSheetState.MINI,
                isLoadingStream = true,
                isRetryingStream = false,
                retryStatusMessage = null,
                streamError = null,
                sessionQualityOverride = null,
                qualityFallbackNote = null,
                actualPlayingHeight = 0,
                basePlaybackSpeed = initSpeed,
                activePlaybackSpeed = initSpeed,
                isTempSpeedBoostActive = false,
                videoBackgroundPlayOverride = null,
                videoWidth = 0,
                videoHeight = 0,
                sponsorSegments = emptyList(),
                skipUndo = null,
                dismissedHighlightUuids = emptySet(),
                chapters = emptyList(),
                description = "",
                descriptionType = "PLAIN_TEXT",
                uploadDateDetailText = target.uploadDateDetailText,
                comments = emptyList(),
                commentsTotalCount = -1,
                commentsHasMore = false,
                commentsError = null,
            )
        }
        observeActiveVideoFlags(target)
        extractAmbientColorAsync(target)
        // Strict PLAYLIST scope: NEVER fetch or inject related autoplay items
        launchStreamForVideo(target, token, fetchRelatedForUpNext = false, forceAudioOnly = _uiState.value.isAudioOnly)
        queuePreloader.preloadUpcoming(scope, ordered.drop(safeIndex + 1))
    }

    fun playQueueIndex(index: Int) {
        val state = _uiState.value
        if (index !in state.queue.indices) return
        flushWatchHistory()
        val target = state.queue[index]
        ensureServiceStarted()
        val token = sessionToken.incrementAndGet()
        loadJob?.cancel()
        radioFetchJob?.cancel()
        retryJob?.cancel()
        activeBundle = null
        activeVideoOption = null
        resetProgressSynchronously(target)
        radioCoordinator.markPlayed(target.id)

        _uiState.update {
            it.copy(
                activeVideo = target,
                currentIndex = index,
                isLoadingStream = true,
                isRetryingStream = false,
                retryStatusMessage = null,
                streamError = null,
                sessionQualityOverride = null,
                qualityFallbackNote = null,
                actualPlayingHeight = 0,
                selectedQualityLabel = if (state.isAudioOnly) "Audio Only" else "Auto",
                videoBackgroundPlayOverride = null,
                videoWidth = 0,
                videoHeight = 0,
                sponsorSegments = emptyList(),
                skipUndo = null,
                dismissedHighlightUuids = emptySet(),
                chapters = emptyList(),
                comments = emptyList(),
                commentsTotalCount = -1,
                commentsHasMore = false,
                commentsError = null,
            )
        }
        observeActiveVideoFlags(target)
        extractAmbientColorAsync(target)
        launchStreamForVideo(
            video = target,
            token = token,
            fetchRelatedForUpNext = state.scope == PlaybackScope.GENERAL_FEED && index >= state.queue.lastIndex,
            forceAudioOnly = state.isAudioOnly,
        )
        queuePreloader.preloadUpcoming(scope, state.queue.drop(index + 1))
    }

    fun retryActiveVideo(forceFreshExtract: Boolean = true, forceH264: Boolean = false, forceAudioOnly: Boolean = false) {
        val active = _uiState.value.activeVideo ?: return
        val token = sessionToken.incrementAndGet()
        loadJob?.cancel()
        retryJob?.cancel()
        retryVideoId = active.id
        retryStep = 0
        if (forceFreshExtract) {
            queuePreloader.invalidate(active.id)
            mediaSourceBuilder.evictVideoCache(active.id)
        }
        val resumePos = _progress.value.positionMs
        _uiState.update {
            it.copy(
                isLoadingStream = true,
                isRetryingStream = false,
                retryStatusMessage = null,
                streamError = null,
                isAudioOnly = forceAudioOnly,
            )
        }
        launchStreamForVideo(
            video = active,
            token = token,
            fetchRelatedForUpNext = false,
            forceAudioOnly = forceAudioOnly,
            overrideResumeMs = resumePos,
            forceH264 = forceH264,
            bypassCache = forceFreshExtract,
        )
    }

    fun skipToNext() {
        setTempSpeedBoost(false)
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        val nextIdx = state.currentIndex + 1
        when {
            nextIdx in state.queue.indices -> playQueueIndex(nextIdx)
            state.repeatMode == LumenRepeatMode.ALL -> playQueueIndex(0)
        }
    }

    fun skipToPrevious() {
        setTempSpeedBoost(false)
        runOnMain {
            val p = player
            if (p != null && p.currentPosition > 4_000L) {
                seekTo(0L)
                return@runOnMain
            }
            val state = _uiState.value
            val prevIdx = state.currentIndex - 1
            if (prevIdx in state.queue.indices) {
                playQueueIndex(prevIdx)
            } else {
                seekTo(0L)
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val entries = state.queueEntries.ifEmpty { wrapQueueEntries(state.queue) }
            val result = applyQueueMove(
                entries = entries,
                currentIndex = state.currentIndex,
                fromIndex = fromIndex,
                toIndex = toIndex,
            ) ?: run {
                if (BuildConfig.DEBUG) {
                    Log.d("QueueReorder", "moveQueueItem_noop from=$fromIndex to=$toIndex size=${entries.size}")
                }
                return@update state
            }
            val (movedEntries, newCurrent) = result
            if (BuildConfig.DEBUG) {
                Log.d(
                    "QueueReorder",
                    "moveQueueItem from=$fromIndex to=$toIndex current=${state.currentIndex}->$newCurrent " +
                        "ids=${movedEntries.map { it.queueEntryId }}",
                )
            }
            state.copy(
                queue = movedEntries.map { it.video },
                queueEntries = movedEntries,
                currentIndex = newCurrent,
            )
        }
    }

    companion object {
        /**
         * Canonical active-track index shift when moving a queue item from [fromIndex] to [toIndex].
         * Shared by [moveQueueItem] and the Watch Sheet's optimistic drag controller so upward and
         * downward crossings across the playing row stay strictly in lockstep.
         */
        fun shiftPlayingIndex(currentIndex: Int, fromIndex: Int, toIndex: Int): Int = when {
            currentIndex == fromIndex -> toIndex
            fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
            fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }

        /**
         * Pure queue move returning a brand-new immutable [List] of existing [QueueEntry]
         * instances (never regenerating IDs or mutating the input list) plus the shifted
         * playing index. Returns `null` when indices are out of bounds or identical.
         */
        fun applyQueueMove(
            entries: List<QueueEntry>,
            currentIndex: Int,
            fromIndex: Int,
            toIndex: Int,
        ): Pair<List<QueueEntry>, Int>? {
            if (fromIndex !in entries.indices || toIndex !in entries.indices || fromIndex == toIndex) {
                return null
            }
            val mutableEntries = ArrayList(entries)
            val moved = mutableEntries.removeAt(fromIndex)
            mutableEntries.add(toIndex, moved)
            val newCurrent = shiftPlayingIndex(currentIndex, fromIndex, toIndex)
            return mutableEntries to newCurrent
        }

        const val SUSTAINED_PLAYBACK_RESET_MS: Long = 15_000L

        /** True when a playback error indicates an expired, denied, or bad-range stream URL. */
        fun isExpiredOrRangeError(errorCode: Int, httpStatus: Int?): Boolean =
            httpStatus == 403 ||
                httpStatus == 410 ||
                httpStatus == 416 ||
                (errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS &&
                    (httpStatus == null || httpStatus in 400..499))

        /** True when a playback error likely stems from a corrupt/truncated cache entry or byte-range mismatch. */
        fun isCacheOrRangeError(errorCode: Int, httpStatus: Int?, causeMessage: String?): Boolean =
            httpStatus == 416 ||
                errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                (causeMessage?.contains("cache", ignoreCase = true) == true)

        /** True when a playback error is likely transient and benefits from short backoff before retry. */
        fun isTransientNetworkError(errorCode: Int, httpStatus: Int?): Boolean =
            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                (httpStatus != null && httpStatus >= 500)

        /** Short automatic backoff (350ms -> 750ms) for transient network failures. */
        fun transientBackoffMs(retryStep: Int): Long = when (retryStep) {
            0 -> 350L
            1 -> 750L
            else -> 800L
        }
    }

    fun removeQueueItem(index: Int) {
        val state = _uiState.value
        val entries = state.queueEntries.ifEmpty { wrapQueueEntries(state.queue) }
        if (index !in entries.indices) return
        if (entries.size == 1) {
            closePlayer()
            return
        }
        val removingActive = index == state.currentIndex
        val newEntries = entries.toMutableList().apply { removeAt(index) }
        val newIndex = when {
            index < state.currentIndex -> state.currentIndex - 1
            removingActive -> index.coerceAtMost(newEntries.lastIndex)
            else -> state.currentIndex
        }
        _uiState.update {
            it.copy(
                queue = newEntries.map { e -> e.video },
                queueEntries = newEntries,
                currentIndex = newIndex,
            )
        }
        if (removingActive) {
            playQueueIndex(newIndex)
        }
    }

    fun playNext(video: VideoItem) {
        val state = _uiState.value
        if (state.activeVideo == null || state.queue.isEmpty()) {
            playSingleVideo(video, openExpanded = false)
            return
        }
        val entries = state.queueEntries.ifEmpty { wrapQueueEntries(state.queue) }.toMutableList()
        val existingIdx = entries.indexOfFirst { it.video.id == video.id }
        var adjustedCurrent = state.currentIndex
        if (existingIdx >= 0 && existingIdx != state.currentIndex) {
            val movedEntry = entries.removeAt(existingIdx)
            if (existingIdx < adjustedCurrent) adjustedCurrent--
            val safeInsert = (adjustedCurrent + 1).coerceIn(0, entries.size)
            entries.add(safeInsert, movedEntry.copy(video = video))
        } else if (existingIdx != state.currentIndex) {
            val safeInsert = (adjustedCurrent + 1).coerceIn(0, entries.size)
            entries.add(safeInsert, newQueueEntry(video))
        }
        _uiState.update {
            it.copy(
                queue = entries.map { e -> e.video },
                queueEntries = entries,
                currentIndex = adjustedCurrent,
            )
        }
    }

    fun addToQueue(video: VideoItem) {
        val state = _uiState.value
        if (state.activeVideo == null || state.queue.isEmpty()) {
            playSingleVideo(video, openExpanded = false)
            return
        }
        if (state.queue.any { it.id == video.id }) return
        val entries = state.queueEntries.ifEmpty { wrapQueueEntries(state.queue) } + newQueueEntry(video)
        _uiState.update { it.copy(queue = entries.map { e -> e.video }, queueEntries = entries) }
    }

    private fun handleTrackEnded() {
        val state = _uiState.value
        if (state.repeatMode == LumenRepeatMode.ONE) {
            seekTo(0L)
            player?.play()
            return
        }
        if (!currentPrefs.autoplayNextVideo) {
            player?.pause()
            return
        }
        val nextIdx = state.currentIndex + 1
        if (nextIdx in state.queue.indices) {
            playQueueIndex(nextIdx)
        } else if (state.repeatMode == LumenRepeatMode.ALL && state.queue.isNotEmpty()) {
            playQueueIndex(0)
        }
    }

    /**
     * Multi-tier automatic recovery on PlaybackException (max 1 full 3-step pass per videoId):
     * - Step 1: Evict cached entries + retry WITHOUT subtitles (bypassing cache)
     * - Step 2: Fresh re-extraction via NewPipe + prefer safe avc1/mp4a codec pair
     * - Step 3: Progressive muxed MP4 fallback
     * - Final: Surface detailed StreamErrorInfo with errorCodeName, HTTP status & codec info
     */
    private fun handlePlaybackError(error: PlaybackException) {
        val active = _uiState.value.activeVideo ?: return
        val httpStatus = extractHttpStatusCode(error)
        val codecDesc = activeVideoOption?.let { "${it.height}p ${QualityBadgeFormatter.normalizeCodec(it.codec)} itag=${it.itag}" }
            ?: if (_uiState.value.isAudioOnly) "Audio-Only" else "Unknown"

        DiagnosticsLogger.recordNonFatal(
            tag = "ExoPlayer",
            message = "error=${error.errorCodeName} http=$httpStatus video=${active.id} step=$retryStep codec=$codecDesc",
            throwable = error,
        )

        if (!connectivityMonitor.isCurrentlyOnline() && !active.isOfflineAvailable) {
            _uiState.update {
                it.copy(
                    isLoadingStream = false,
                    isRetryingStream = false,
                    retryStatusMessage = null,
                    streamError = StreamErrorInfo(
                        message = "Offline — connect to resume or play Downloads",
                        errorCodeName = error.errorCodeName,
                        httpStatus = httpStatus,
                        codecInfo = codecDesc,
                        rawDetails = error.stackTraceToString().take(900),
                    ),
                )
            }
            return
        }

        if (active.isOfflineAvailable) {
            _uiState.update {
                it.copy(
                    isLoadingStream = false,
                    isRetryingStream = false,
                    retryStatusMessage = null,
                    streamError = StreamErrorInfo(
                        message = "Offline file could not be decoded or was moved",
                        errorCodeName = error.errorCodeName,
                        codecInfo = codecDesc,
                        rawDetails = error.stackTraceToString().take(900),
                    ),
                )
            }
            return
        }

        if (retryVideoId != active.id) {
            retryVideoId = active.id
            retryStep = 0
        }

        val savedPos = runCatching { player?.currentPosition?.takeIf { it > 0L } }.getOrNull() ?: _progress.value.positionMs
        val token = sessionToken.get()
        retryJob?.cancel()

        val isLikelySubtitleError = _uiState.value.subtitlesEnabled && (
            error.errorCodeName.contains("TEXT", ignoreCase = true) ||
                error.cause?.message?.contains("timedtext", ignoreCase = true) == true ||
                error.cause?.message?.contains("subtitle", ignoreCase = true) == true
            )
        if (isLikelySubtitleError) {
            DiagnosticsLogger.recordNonFatal(
                tag = "Captions",
                message = "Dropping failing caption track for ${active.id}; keeping video/audio playing",
                throwable = error,
            )
            val bundle = activeBundle
            val videoOpt = if (_uiState.value.isAudioOnly) null else activeVideoOption
            val audioOpt = _uiState.value.selectedAudioTrack ?: bundle?.let {
                AudioTrackSelector.selectDefaultTrack(
                    tracks = it.audioTracks,
                    mode = currentPrefs.defaultAudioMode,
                    deviceLanguageTag = Locale.getDefault().toLanguageTag(),
                )
            }
            if (bundle != null && (videoOpt != null || audioOpt != null)) {
                applyTrackSelectorTextPreference(enabled = false, languageCode = null)
                applyMediaSource(
                    video = active,
                    videoOpt = videoOpt,
                    audioOpt = audioOpt,
                    subtitleOpt = null,
                    seekToMs = savedPos,
                    autoPlay = player?.playWhenReady ?: true,
                )
                _uiState.update { it.copy(subtitlesEnabled = false, selectedSubtitle = null, isRetryingStream = false, retryStatusMessage = null) }
                _playerNoticeEvent.value = "Captions unavailable"
                return
            }
        }

        val expiredOrRange = isExpiredOrRangeError(error.errorCode, httpStatus)
        val cacheOrRange = isCacheOrRangeError(error.errorCode, httpStatus, error.cause?.message)
        val transientNetwork = isTransientNetworkError(error.errorCode, httpStatus)

        // Skip retrying dead cached URLs on 403/410/416/4xx bad HTTP status and go straight to fresh extraction.
        if (retryStep == 0 && expiredOrRange) {
            retryStep = 1
        }

        when (retryStep) {
            0 -> {
                retryStep = 1
                _uiState.update { it.copy(isRetryingStream = true, retryStatusMessage = "Retrying stream…", streamError = null) }
                retryJob = scope.launch {
                    withContext(Dispatchers.IO) { mediaSourceBuilder.evictVideoCache(active.id) }
                    if (transientNetwork) {
                        delay(transientBackoffMs(0))
                    }
                    if (token != sessionToken.get()) return@launch
                    val bundle = activeBundle
                    val audioOpt = _uiState.value.selectedAudioTrack ?: bundle?.let {
                        AudioTrackSelector.selectDefaultTrack(
                            tracks = it.audioTracks,
                            mode = currentPrefs.defaultAudioMode,
                            deviceLanguageTag = Locale.getDefault().toLanguageTag(),
                        )
                    }
                    val videoOpt = if (_uiState.value.isAudioOnly) null else activeVideoOption
                    if (bundle != null && (videoOpt != null || audioOpt != null)) {
                        runCatching {
                            applyTrackSelectorTextPreference(enabled = false, languageCode = null)
                            applyMediaSource(
                                video = active,
                                videoOpt = videoOpt,
                                audioOpt = audioOpt,
                                subtitleOpt = null, // Sidecar subtitles stay untouched and never force reload
                                seekToMs = savedPos,
                                autoPlay = true,
                                bypassCache = true,
                            )
                            _uiState.update { it.copy(isRetryingStream = false, retryStatusMessage = null) }
                        }.onFailure {
                            handlePlaybackError(error)
                        }
                    } else {
                        retryStep = 1
                        handlePlaybackError(error)
                    }
                }
            }
            1 -> {
                retryStep = 2
                _uiState.update { it.copy(isRetryingStream = true, retryStatusMessage = "Refreshing stream URLs…", streamError = null) }
                retryJob = scope.launch {
                    queuePreloader.invalidate(active.id)
                    if (cacheOrRange || expiredOrRange || transientNetwork) {
                        withContext(Dispatchers.IO) { mediaSourceBuilder.evictVideoCache(active.id) }
                    }
                    if (transientNetwork) {
                        delay(transientBackoffMs(1))
                    }
                    val refreshed = extractor.fetchStreamBundle(active.url)
                    if (token != sessionToken.get()) return@launch
                    refreshed.onSuccess { bundle ->
                        activeBundle = bundle
                        val lockedOverride = _uiState.value.sessionQualityOverride
                        val lockedTarget = activeTargetHeight()
                        val avcVideo = if (_uiState.value.isAudioOnly) null else {
                            pickSafeAvcVideoOption(bundle.videoOptions, bundle.progressiveOptions, lockedTarget)
                        }
                        val mp4Audio = AudioTrackSelector.selectDefaultTrack(
                            tracks = bundle.audioTracks,
                            mode = currentPrefs.defaultAudioMode,
                            deviceLanguageTag = Locale.getDefault().toLanguageTag(),
                            requireAacOrMp4 = true,
                        )
                        if (avcVideo != null || (_uiState.value.isAudioOnly && mp4Audio != null)) {
                            activeVideoOption = avcVideo
                            val fallbackNote = buildFallbackNote(lockedOverride, avcVideo)
                            runCatching {
                                applyMediaSource(
                                    video = active,
                                    videoOpt = avcVideo,
                                    audioOpt = mp4Audio,
                                    subtitleOpt = null,
                                    seekToMs = savedPos,
                                    autoPlay = true,
                                    bypassCache = true,
                                )
                                _uiState.update {
                                    it.copy(
                                        activeQualityBadge = avcVideo?.qualityBadge ?: it.activeQualityBadge,
                                        actualPlayingHeight = avcVideo?.effectiveTierHeight ?: it.actualPlayingHeight,
                                        qualityFallbackNote = fallbackNote,
                                        selectedAudioTrack = mp4Audio,
                                        isRetryingStream = false,
                                        retryStatusMessage = null,
                                        streamError = null,
                                    )
                                }
                            }.onFailure {
                                handlePlaybackError(error)
                            }
                        } else {
                            handlePlaybackError(error)
                        }
                    }.onFailure {
                        handlePlaybackError(error)
                    }
                }
            }
            2 -> {
                retryStep = 3
                val lockedOverride = _uiState.value.sessionQualityOverride
                val lockedTarget = activeTargetHeight()
                val progPool = activeBundle?.progressiveOptions.orEmpty()
                val prog = progPool.filter { it.effectiveTierHeight in 1..lockedTarget }
                    .maxByOrNull { it.effectiveTierHeight }
                    ?: progPool.firstOrNull()
                if (prog != null && !_uiState.value.isAudioOnly) {
                    _uiState.update { it.copy(isRetryingStream = true, retryStatusMessage = "Switching to compatibility MP4…", streamError = null) }
                    activeVideoOption = prog
                    val fallbackNote = buildFallbackNote(lockedOverride, prog)
                    runCatching {
                        applyMediaSource(
                            video = active,
                            videoOpt = prog,
                            audioOpt = null,
                            subtitleOpt = null,
                            seekToMs = savedPos,
                            autoPlay = true,
                            bypassCache = true,
                        )
                        _uiState.update {
                            it.copy(
                                activeQualityBadge = prog.qualityBadge,
                                actualPlayingHeight = prog.effectiveTierHeight,
                                qualityFallbackNote = fallbackNote,
                                isRetryingStream = false,
                                retryStatusMessage = null,
                                streamError = null,
                            )
                        }
                    }.onFailure {
                        showTerminalStreamError(error, httpStatus, codecDesc)
                    }
                } else {
                    showTerminalStreamError(error, httpStatus, codecDesc)
                }
            }
            else -> showTerminalStreamError(error, httpStatus, codecDesc)
        }
    }

    private fun showTerminalStreamError(
        error: PlaybackException,
        httpStatus: Int?,
        codecDesc: String,
    ) {
        val friendly = when {
            httpStatus == 403 || httpStatus == 410 -> "Stream link expired or denied (HTTP $httpStatus). Tap Retry to refresh."
            httpStatus != null && httpStatus >= 500 -> "YouTube server error (HTTP $httpStatus). Please try again."
            error.errorCodeName.contains("DECODER", true) -> "Video codec unsupported on this device — try H.264 or lower quality."
            else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Playback source error"
        }
        _uiState.update {
            it.copy(
                isLoadingStream = false,
                isRetryingStream = false,
                retryStatusMessage = null,
                streamError = StreamErrorInfo(
                    message = friendly,
                    errorCodeName = error.errorCodeName,
                    httpStatus = httpStatus,
                    codecInfo = codecDesc,
                    rawDetails = error.stackTraceToString().take(900),
                ),
            )
        }
    }

    private fun extractHttpStatusCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth < 6) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
            depth++
        }
        return null
    }

    private fun launchStreamForVideo(
        video: VideoItem,
        token: Long,
        fetchRelatedForUpNext: Boolean,
        forceAudioOnly: Boolean,
        overrideResumeMs: Long? = null,
        forceH264: Boolean = false,
        bypassCache: Boolean = false,
    ) {
        // Reset manual audio override, zoom, and cancel any in-flight sidecar caption fetch
        manualAudioTrackOverrideId = null
        lastLoggedCueKey = null
        subtitleFetchJob?.cancel()
        subtitleRequestToken.incrementAndGet()
        resumeBannerJob?.cancel()
        applyTrackSelectorAudioPreference(currentPrefs.defaultAudioMode, manualLocaleOverride = null)
        // Native ExoPlayer subtitleView is permanently disabled; sidecar SubtitleOverlay draws captions.
        applyTrackSelectorTextPreference(enabled = false, languageCode = null)
        _uiState.update {
            it.copy(
                isZoomToFill = false,
                subtitlesEnabled = false,
                selectedSubtitle = null,
                activeCues = emptyList(),
                isLoadingCaptions = false,
                resumeBannerPositionMs = null,
            )
        }
        loadJob = scope.launch {
            val localDownload = repository.getDownload(video.id)
            val localUri = video.localFileUri ?: localDownload?.takeIf { it.status == "COMPLETED" }?.fileUri
            val rememberPos = currentPrefs.rememberVideoPosition
            val resumeMs = when {
                overrideResumeMs != null -> overrideResumeMs
                !rememberPos -> 0L
                else -> {
                    val fromDb = repository.getResumePosition(video.id)
                    if (fromDb > 0L) fromDb
                    else com.example.domain.ResumePositionPolicy.eligibleResumeMs(
                        lastPositionMs = video.resumePositionMs,
                        durationMs = video.durationMs,
                    )
                }
            }

            if (!localUri.isNullOrBlank()) {
                activeLocalFileUri = localUri
                if (token != sessionToken.get()) return@launch
                waitForPlayerAttached()
                val source = mediaSourceBuilder.buildLocalMediaSource(
                    video = video,
                    uriOrPath = localUri,
                    artworkData = null,
                    localArtworkPath = localDownload?.localThumbnailPath,
                )
                player?.let { p ->
                    p.setMediaSource(source)
                    p.setPlaybackParameters(PlaybackParameters(_uiState.value.effectiveSpeed))
                    if (resumeMs > 0L) p.seekTo(resumeMs)
                    p.prepare()
                    p.playWhenReady = true
                }
                val badge = localDownload?.qualityLabel?.uppercase(Locale.US).orEmpty()
                    .ifBlank { video.resolvedQualityBadge?.uppercase(Locale.US).orEmpty() }
                    .ifBlank { "OFFLINE" }
                _uiState.update {
                    it.copy(
                        isLoadingStream = false,
                        isRetryingStream = false,
                        retryStatusMessage = null,
                        streamError = null,
                        activeQualityBadge = badge,
                        isAudioOnly = localDownload?.isAudioOnly ?: forceAudioOnly,
                    )
                }
                if (resumeMs > 0L && overrideResumeMs == null && rememberPos) {
                    showResumeBanner(resumeMs)
                }
                if (!currentPrefs.pauseWatchHistory) {
                    repository.recordHistory(video, if (rememberPos) resumeMs else 0L)
                }
                return@launch
            }
            activeLocalFileUri = null

            val bundleResult = if (bypassCache || forceH264) {
                extractor.fetchStreamBundle(video.url)
            } else {
                queuePreloader.peek(video.id)?.let { Result.success(it) }
                    ?: extractor.fetchStreamBundle(video.url)
            }

            if (token != sessionToken.get()) return@launch

            bundleResult.onSuccess { bundle ->
                activeBundle = bundle
                val enriched = bundle.video.copy(
                    channelId = bundle.video.channelId.ifBlank { video.channelId },
                    channelAvatarUrl = bundle.video.channelAvatarUrl.ifBlank { video.channelAvatarUrl },
                    thumbnailUrl = bundle.video.thumbnailUrl.ifBlank { video.thumbnailUrl },
                )

                val allVideoOptions = if (bundle.videoOptions.isNotEmpty()) bundle.videoOptions else bundle.progressiveOptions
                val defaultLabel = desiredQualityLabel()
                val overrideLabel = _uiState.value.sessionQualityOverride
                val effectiveLabel = overrideLabel ?: defaultLabel
                val effectiveAudioOnly = forceAudioOnly || effectiveLabel == "Audio Only"
                val targetHeight = activeTargetHeight()
                val chosenVideo = when {
                    effectiveAudioOnly -> null
                    forceH264 -> pickSafeAvcVideoOption(bundle.videoOptions, bundle.progressiveOptions, targetHeight.coerceAtMost(720))
                    overrideLabel == null && defaultLabel == "Auto" -> {
                        val knownBps = currentEstimatedBandwidthBps()
                        adaptivePolicy.selectTargetOption(
                            isAutoMode = true,
                            options = allVideoOptions,
                            currentOption = null,
                            estimatedBps = knownBps,
                            maxCapHeight = targetHeight,
                            prefer60fps = prefer60fpsOnCurrentNetwork(),
                            preferredCodec = currentPrefs.preferredCodec,
                            elapsedSinceLastSwitchMs = AdaptiveQualityPolicy.DEFAULT_ROUTINE_COOLDOWN_MS,
                            sampleCount = bandwidthSampleCount,
                            recentRebufferCount = 0,
                        ) ?: pickBestVideoOption(allVideoOptions, bundle.progressiveOptions, targetHeight)
                    }
                    else -> pickBestVideoOption(allVideoOptions, bundle.progressiveOptions, targetHeight)
                }
                val fallbackNote = if (!effectiveAudioOnly) buildFallbackNote(overrideLabel, chosenVideo) else null
                val chosenAudio = AudioTrackSelector.selectDefaultTrack(
                    tracks = bundle.audioTracks,
                    mode = currentPrefs.defaultAudioMode,
                    deviceLanguageTag = Locale.getDefault().toLanguageTag(),
                )
                val deduplicatedTracks = AudioTrackSelector.deduplicateTracks(bundle.audioTracks)
                activeVideoOption = chosenVideo

                if (chosenVideo == null && chosenAudio == null) {
                    _uiState.update {
                        it.copy(
                            isLoadingStream = false,
                            streamError = StreamErrorInfo(
                                message = "No playable video or audio streams available",
                                isPlayabilityRestriction = true,
                            ),
                        )
                    }
                    return@onSuccess
                }

                val activeBadge = when {
                    effectiveAudioOnly && chosenAudio != null ->
                        QualityBadgeFormatter.format(0, 0, chosenAudio.codec, chosenAudio.bitrateKbps, true)
                    chosenVideo != null -> chosenVideo.qualityBadge
                    else -> "AUTO"
                }

                waitForPlayerAttached()
                if (token != sessionToken.get()) return@launch
                runCatching {
                    applyMediaSource(
                        video = enriched,
                        videoOpt = chosenVideo,
                        audioOpt = chosenAudio,
                        subtitleOpt = null,
                        seekToMs = resumeMs,
                        autoPlay = true,
                        artworkData = null,
                        bypassCache = bypassCache,
                    )
                }.onFailure { err ->
                    DiagnosticsLogger.recordNonFatal("MediaSourceBuild", "Failed creating MediaSource for ${enriched.id}", err)
                    _uiState.update {
                        it.copy(
                            isLoadingStream = false,
                            streamError = StreamErrorInfo(
                                message = err.localizedMessage ?: "Failed to prepare media source",
                                rawDetails = err.stackTraceToString().take(900),
                            ),
                        )
                    }
                    return@onSuccess
                }

                _uiState.update { state ->
                    val updatedQueue = state.queue.mapIndexed { idx, item ->
                        if (idx == state.currentIndex && item.id == enriched.id) enriched else item
                    }
                    val updatedEntries = state.queueEntries.mapIndexed { idx, entry ->
                        if (idx == state.currentIndex && entry.video.id == enriched.id) entry.copy(video = enriched) else entry
                    }
                    state.copy(
                        activeVideo = enriched,
                        queue = updatedQueue,
                        queueEntries = updatedEntries,
                        isLoadingStream = false,
                        isRetryingStream = false,
                        retryStatusMessage = null,
                        streamError = null,
                        isAudioOnly = effectiveAudioOnly,
                        activeQualityBadge = activeBadge,
                        actualPlayingHeight = chosenVideo?.effectiveTierHeight ?: 0,
                        qualityFallbackNote = fallbackNote,
                        selectedQualityLabel = when {
                            effectiveAudioOnly -> "Audio Only"
                            overrideLabel != null -> overrideLabel
                            else -> "Auto"
                        },
                        availableVideoOptions = buildDistinctQualityOptions(allVideoOptions, bundle.progressiveOptions),
                        availableAudioTracks = deduplicatedTracks,
                        selectedAudioTrack = chosenAudio,
                        availableSubtitles = bundle.subtitles,
                        selectedSubtitle = null,
                        subtitlesEnabled = false,
                        activeCues = emptyList(),
                        isLoadingCaptions = false,
                        chapters = bundle.chapters,
                        description = bundle.description,
                        descriptionType = bundle.descriptionType,
                        uploadDateDetailText = bundle.uploadDateDetailText.ifBlank { enriched.uploadDateDetailText },
                        subscriberCount = bundle.subscriberCount,
                        likeCount = bundle.likeCount,
                    )
                }

                // Apply Default Captions preference without touching MediaSource
                applyDefaultCaptionsForVideo(enriched.id, bundle.subtitles)

                if (resumeMs > 0L && overrideResumeMs == null && rememberPos) {
                    showResumeBanner(resumeMs)
                }

                if (!currentPrefs.pauseWatchHistory) {
                    repository.recordHistory(enriched, if (rememberPos) resumeMs else 0L)
                }

                if (currentPrefs.sponsorBlockEnabled) {
                    launch {
                        val segments = sponsorBlockClient.fetchSegments(
                            videoId = enriched.id,
                            categories = currentPrefs.sponsorBlockCategories,
                        )
                        if (token == sessionToken.get()) {
                            _uiState.update { it.copy(sponsorSegments = segments) }
                        }
                    }
                }

                if (fetchRelatedForUpNext && _uiState.value.scope == PlaybackScope.GENERAL_FEED) {
                    populateUpNextFromRelated(enriched, bundle.relatedVideos, token)
                }
            }.onFailure { err ->
                if (token == sessionToken.get()) {
                    val isRestriction = err is PlayabilityException
                    if (!isRestriction) {
                        DiagnosticsLogger.recordNonFatal("StreamExtract", "Failed to extract ${video.id}", err)
                    }
                    _uiState.update {
                        it.copy(
                            isLoadingStream = false,
                            isRetryingStream = false,
                            retryStatusMessage = null,
                            streamError = StreamErrorInfo(
                                message = err.message ?: "Could not load stream",
                                errorCodeName = err.javaClass.simpleName,
                                rawDetails = err.stackTraceToString().take(900),
                                isPlayabilityRestriction = isRestriction,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun populateUpNextFromRelated(
        seedVideo: VideoItem,
        related: List<VideoItem>,
        token: Long,
    ) {
        radioFetchJob?.cancel()
        radioFetchJob = scope.launch {
            val ranked = radioCoordinator.buildRankedUpNext(
                seedVideo = seedVideo,
                related = related,
                hideShorts = currentPrefs.hideShorts,
            )
            if (token != sessionToken.get()) return@launch
            _uiState.update { state ->
                val currentEntries = state.queueEntries.ifEmpty { wrapQueueEntries(state.queue) }
                val historyEntries = currentEntries.take((state.currentIndex + 1).coerceAtLeast(1))
                val existingIds = historyEntries.map { it.video.id }.toSet()
                val freshEntries = ranked.filterNot { it.id in existingIds }.map { newQueueEntry(it) }
                val combined = historyEntries + freshEntries
                state.copy(
                    queue = combined.map { it.video },
                    queueEntries = combined,
                    preloadedThumbnailUrls = freshEntries.take(AppConfig.UPCOMING_PRELOAD_COUNT).map { it.video.thumbnailUrl },
                )
            }
            queuePreloader.preloadUpcoming(scope, ranked)
        }
    }

    private fun applyMediaSource(
        video: VideoItem,
        videoOpt: StreamOption?,
        audioOpt: AudioTrackOption?,
        subtitleOpt: SubtitleOption?,
        seekToMs: Long,
        autoPlay: Boolean,
        artworkData: ByteArray? = null,
        bypassCache: Boolean = false,
    ) {
        val p = player ?: return
        val source = mediaSourceBuilder.buildAdaptiveMediaSource(
            video = video,
            videoOption = videoOpt,
            audioTrack = audioOpt,
            enabledSubtitle = subtitleOpt,
            artworkData = artworkData,
            bypassCache = bypassCache,
        )
        p.setMediaSource(source)
        val restoreSpeed = _uiState.value.effectiveSpeed
        isApplyingSpeedProgrammatically = true
        try {
            p.setPlaybackParameters(PlaybackParameters(restoreSpeed, 1.0f))
        } finally {
            isApplyingSpeedProgrammatically = false
        }
        if (seekToMs > 0L) p.seekTo(seekToMs)
        p.prepare()
        p.playWhenReady = autoPlay
    }

    fun selectQuality(label: String, alsoSetAsDefault: Boolean = false) {
        val bundle = activeBundle ?: return
        val active = _uiState.value.activeVideo ?: return
        val currentPos = player?.currentPosition ?: _progress.value.positionMs
        val wasPlaying = player?.playWhenReady ?: true
        setTempSpeedBoost(false)

        if (alsoSetAsDefault && label != "Audio Only") {
            setQualityAsDefault(label)
        }

        if (label == "Audio Only") {
            val audio = _uiState.value.selectedAudioTrack ?: AudioTrackSelector.selectDefaultTrack(
                tracks = bundle.audioTracks,
                mode = currentPrefs.defaultAudioMode,
                deviceLanguageTag = Locale.getDefault().toLanguageTag(),
            ) ?: return
            activeVideoOption = null
            applyMediaSource(active, null, audio, null, currentPos, wasPlaying)
            _uiState.update {
                it.copy(
                    isAudioOnly = true,
                    streamError = null,
                    sessionQualityOverride = "Audio Only",
                    selectedQualityLabel = "Audio Only",
                    actualPlayingHeight = 0,
                    qualityFallbackNote = null,
                    activePlaybackSpeed = it.basePlaybackSpeed,
                    isTempSpeedBoostActive = false,
                    activeQualityBadge = QualityBadgeFormatter.format(0, 0, audio.codec, audio.bitrateKbps, true),
                )
            }
            return
        }

        val isAuto = label.equals("Auto", ignoreCase = true)
        val overrideValue = if (isAuto) null else label
        val targetHeight = if (isAuto) {
            desiredTargetHeight()
        } else {
            ResolutionTierResolver.parseTargetHeight(label) ?: 1080
        }
        val chosenVideo = pickBestVideoOption(bundle.videoOptions, bundle.progressiveOptions, targetHeight) ?: return
        val chosenAudio = _uiState.value.selectedAudioTrack ?: AudioTrackSelector.selectDefaultTrack(
            tracks = bundle.audioTracks,
            mode = currentPrefs.defaultAudioMode,
            deviceLanguageTag = Locale.getDefault().toLanguageTag(),
        )
        val fallbackNote = buildFallbackNote(overrideValue, chosenVideo)
        activeVideoOption = chosenVideo
        applyMediaSource(active, chosenVideo, chosenAudio, null, currentPos, wasPlaying)
        _uiState.update {
            it.copy(
                isAudioOnly = false,
                streamError = null,
                sessionQualityOverride = overrideValue,
                selectedQualityLabel = label,
                actualPlayingHeight = chosenVideo.effectiveTierHeight,
                qualityFallbackNote = fallbackNote,
                activePlaybackSpeed = it.basePlaybackSpeed,
                isTempSpeedBoostActive = false,
                activeQualityBadge = chosenVideo.qualityBadge,
            )
        }
    }

    fun selectAudioTrack(track: AudioTrackOption) {
        val bundle = activeBundle ?: return
        val active = _uiState.value.activeVideo ?: return
        val currentPos = player?.currentPosition ?: _progress.value.positionMs
        val wasPlaying = player?.playWhenReady ?: true
        // Reset temporary speed boost while preserving user's basePlaybackSpeed and manual quality override
        setTempSpeedBoost(false)
        manualAudioTrackOverrideId = track.id
        applyTrackSelectorAudioPreference(
            mode = currentPrefs.defaultAudioMode,
            manualLocaleOverride = track.localeCode.takeIf { it.isNotBlank() },
        )
        val videoOpt = if (_uiState.value.isAudioOnly) {
            null
        } else {
            activeVideoOption ?: pickBestVideoOption(bundle.videoOptions, bundle.progressiveOptions, activeTargetHeight())
        }
        activeVideoOption = videoOpt
        applyMediaSource(active, videoOpt, track, null, currentPos, wasPlaying)
        val badge = if (_uiState.value.isAudioOnly) {
            QualityBadgeFormatter.format(0, 0, track.codec, track.bitrateKbps, true)
        } else _uiState.value.activeQualityBadge
        _uiState.update {
            it.copy(
                selectedAudioTrack = track,
                activeQualityBadge = badge,
                actualPlayingHeight = videoOpt?.effectiveTierHeight ?: it.actualPlayingHeight,
                activePlaybackSpeed = it.basePlaybackSpeed,
                isTempSpeedBoostActive = false,
            )
        }
    }

    fun toggleSubtitles() {
        val state = _uiState.value
        val newEnabled = !state.subtitlesEnabled
        val targetSub = state.selectedSubtitle
            ?: state.availableSubtitles.firstOrNull { it.languageCode.startsWith("en", ignoreCase = true) && !it.isAutoGenerated }
            ?: state.availableSubtitles.firstOrNull { it.languageCode.startsWith("en", ignoreCase = true) }
            ?: state.availableSubtitles.firstOrNull()
        if (newEnabled && targetSub == null) {
            _playerNoticeEvent.value = "No captions available"
            return
        }
        applySubtitleChange(if (newEnabled) targetSub else null, newEnabled)
    }

    fun selectSubtitle(option: SubtitleOption?) {
        applySubtitleChange(option, option != null)
    }

    private fun applyDefaultCaptionsForVideo(videoId: String, available: List<SubtitleOption>) {
        if (available.isEmpty()) return
        val mode = currentPrefs.defaultCaptionsMode
        if (mode == DefaultCaptionsMode.OFF) return
        val deviceLang = Locale.getDefault().language.lowercase(Locale.ROOT)
        val chosen = when (mode) {
            DefaultCaptionsMode.OFF -> null
            DefaultCaptionsMode.AUTO_VIDEO_LANGUAGE -> {
                available.firstOrNull { !it.isAutoGenerated } ?: available.firstOrNull()
            }
            DefaultCaptionsMode.DEVICE_LANGUAGE -> {
                available.firstOrNull { it.languageCode.lowercase(Locale.ROOT).startsWith(deviceLang) && !it.isAutoGenerated }
                    ?: available.firstOrNull { it.languageCode.lowercase(Locale.ROOT).startsWith(deviceLang) }
                    ?: available.firstOrNull()
            }
        }
        if (chosen != null && _uiState.value.activeVideo?.id == videoId) {
            applySubtitleChange(chosen, enabled = true)
        }
    }

    /**
     * Zero-reload sidecar caption toggle & language switch.
     * NEVER calls player.setMediaSource() or player.prepare() — video/audio continue uninterrupted.
     * Cancels any in-flight HTTP fetch Job and guards writes with (videoId, requestToken).
     */
    private fun applySubtitleChange(option: SubtitleOption?, enabled: Boolean) {
        subtitleFetchJob?.cancel()
        val requestToken = subtitleRequestToken.incrementAndGet()
        lastLoggedCueKey = null

        val active = _uiState.value.activeVideo ?: return
        val targetVideoId = active.id

        // Always keep native subtitleView suppressed so sidecar overlay never double-draws.
        applyTrackSelectorTextPreference(enabled = false, languageCode = null)

        if (!enabled || option == null) {
            _uiState.update {
                it.copy(
                    subtitlesEnabled = false,
                    selectedSubtitle = null,
                    activeCues = emptyList(),
                    isLoadingCaptions = false,
                    subtitleRevision = it.subtitleRevision + 1L,
                )
            }
            return
        }

        val cacheKey = SidecarSubtitleCache.cacheKey(targetVideoId, option.languageCode, option.isAutoGenerated)
        subtitleCache.get(cacheKey)?.let { cached ->
            _uiState.update {
                it.copy(
                    subtitlesEnabled = true,
                    selectedSubtitle = option,
                    activeCues = cached.cues,
                    isLoadingCaptions = false,
                    subtitleRevision = it.subtitleRevision + 1L,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                subtitlesEnabled = true,
                selectedSubtitle = option,
                isLoadingCaptions = true,
                subtitleRevision = it.subtitleRevision + 1L,
            )
        }

        subtitleFetchJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                mediaSourceBuilder.fetchAndParseSubtitles(targetVideoId, option)
            }
            // Strict race guard: ignore late responses if user toggled CC off, changed language, or switched videos
            if (requestToken != subtitleRequestToken.get() || _uiState.value.activeVideo?.id != targetVideoId) {
                return@launch
            }
            result.onSuccess { parsed ->
                subtitleCache.put(cacheKey, parsed)
                _uiState.update {
                    it.copy(
                        subtitlesEnabled = true,
                        selectedSubtitle = option,
                        activeCues = parsed.cues,
                        isLoadingCaptions = false,
                        subtitleRevision = it.subtitleRevision + 1L,
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        subtitlesEnabled = false,
                        selectedSubtitle = null,
                        activeCues = emptyList(),
                        isLoadingCaptions = false,
                        subtitleRevision = it.subtitleRevision + 1L,
                    )
                }
                _playerNoticeEvent.value = "Captions unavailable for this track"
            }
        }
    }

    fun togglePlayPause() {
        runOnMain {
            val p = player ?: return@runOnMain
            if (p.isPlaying) {
                p.pause()
            } else {
                if (p.playbackState == Player.STATE_ENDED) p.seekTo(0L)
                p.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        runOnMain {
            val p = player ?: return@runOnMain
            val active = _uiState.value.activeVideo ?: return@runOnMain
            val dur = _progress.value.durationMs.coerceAtLeast(p.duration.coerceAtLeast(0L))
            val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
            _progress.update {
                it.copy(
                    videoId = active.id,
                    positionMs = clamped,
                    positionTimestampMs = SystemClock.elapsedRealtime(),
                )
            }
            _uiState.update { it.copy(subtitleRevision = it.subtitleRevision + 1L) }
            p.seekTo(clamped)
            historyTracker.flushNow(scope, active.id, clamped, dur)
        }
    }

    fun seekBy(deltaMs: Long) = seekTo(_progress.value.positionMs + deltaMs)

    /** Sets the persistent manual playback speed selected by the user (clears any temp speed boost). */
    fun setManualPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        runOnMain {
            _uiState.update {
                it.copy(
                    basePlaybackSpeed = clamped,
                    activePlaybackSpeed = clamped,
                    isTempSpeedBoostActive = false,
                    subtitleRevision = it.subtitleRevision + 1L,
                )
            }
            isApplyingSpeedProgrammatically = true
            try {
                player?.setPlaybackParameters(PlaybackParameters(clamped, 1.0f))
            } finally {
                isApplyingSpeedProgrammatically = false
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) = setManualPlaybackSpeed(speed)

    /**
     * Idempotent temporary long-press speed boost controller running strictly on Main.immediate.
     * Uses configured `longPressBoostSpeed` (default 2.0x).
     */
    fun setTempSpeedBoost(active: Boolean) {
        runOnMain {
            val current = _uiState.value
            val wasBoosting = current.isTempSpeedBoostActive
            val baseSpeed = current.basePlaybackSpeed
            val boostSpeed = currentPrefs.longPressBoostSpeed.coerceIn(1.5f, 3.0f)
            val targetSpeed = if (active) boostSpeed else baseSpeed

            _uiState.update {
                it.copy(
                    isTempSpeedBoostActive = active,
                    activePlaybackSpeed = targetSpeed,
                )
            }

            val p = player ?: return@runOnMain
            val actualSpeed = p.playbackParameters.speed
            val needsSync = wasBoosting != active || abs(actualSpeed - targetSpeed) > 0.001f
            if (needsSync || !active) {
                isApplyingSpeedProgrammatically = true
                try {
                    p.setPlaybackParameters(PlaybackParameters(targetSpeed, 1.0f))
                } finally {
                    isApplyingSpeedProgrammatically = false
                }
            }
        }
    }

    fun setTempFastForward(active: Boolean) = setTempSpeedBoost(active)

    fun resetTempSpeedBoost() = setTempSpeedBoost(false)

    fun toggleShuffle() {
        _uiState.update { state ->
            val next = !state.isShuffleEnabled
            val entries = state.queueEntries.ifEmpty { wrapQueueEntries(state.queue) }
            if (!next || entries.size <= 2) return@update state.copy(isShuffleEnabled = next)
            val pastAndCurrent = entries.take(state.currentIndex + 1)
            val upcoming = entries.drop(state.currentIndex + 1).shuffled()
            val combined = pastAndCurrent + upcoming
            state.copy(isShuffleEnabled = true, queue = combined.map { it.video }, queueEntries = combined)
        }
    }

    fun cycleRepeatMode() {
        _uiState.update { state ->
            val next = when (state.repeatMode) {
                LumenRepeatMode.OFF -> LumenRepeatMode.ALL
                LumenRepeatMode.ALL -> LumenRepeatMode.ONE
                LumenRepeatMode.ONE -> LumenRepeatMode.OFF
            }
            state.copy(repeatMode = next)
        }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _uiState.update { it.copy(sleepTimerRemainingSec = null) }
            return
        }
        sleepTimerJob = scope.launch {
            var remaining = minutes * 60
            while (remaining > 0 && isActive) {
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
                delay(1_000L)
                remaining--
            }
            if (remaining <= 0) {
                player?.pause()
                _uiState.update { it.copy(sleepTimerRemainingSec = null) }
            }
        }
    }

    fun toggleBackgroundAudioMode() {
        val next = !_uiState.value.isBackgroundAudioMode
        _uiState.update { it.copy(isBackgroundAudioMode = next) }
        scope.launch { preferencesManager.setBackgroundAudioMode(next) }
    }

    /** Overrides background play strictly for the currently active video without mutating global prefs. */
    fun setActiveVideoBackgroundPlay(enabled: Boolean) {
        _uiState.update { it.copy(videoBackgroundPlayOverride = enabled) }
    }

    /** Flushes watch history and pauses playback when leaving foreground with background play disabled. */
    fun pauseIfPlayingForBackground() {
        if (_uiState.value.isBackgroundPlayEffective) return
        runOnMain {
            val p = player ?: return@runOnMain
            if (p.isPlaying || p.playWhenReady) {
                flushWatchHistory()
                p.pause()
            }
        }
    }

    fun toggleZoomToFill() {
        _uiState.update { state ->
            if (state.sheetState != PlayerSheetState.FULLSCREEN) state.copy(isZoomToFill = false)
            else state.copy(isZoomToFill = !state.isZoomToFill)
        }
    }

    fun setSheetState(sheetState: PlayerSheetState) {
        _uiState.update { state ->
            val enteringFullscreen = sheetState == PlayerSheetState.FULLSCREEN && state.sheetState != PlayerSheetState.FULLSCREEN
            val nextZoom = when {
                enteringFullscreen -> currentPrefs.defaultFullscreenResizeMode == FullscreenResizeMode.ZOOM
                sheetState == PlayerSheetState.FULLSCREEN -> state.isZoomToFill
                else -> false
            }
            state.copy(sheetState = sheetState, isZoomToFill = nextZoom)
        }
    }

    private fun showResumeBanner(resumeMs: Long) {
        resumeBannerJob?.cancel()
        _uiState.update { it.copy(resumeBannerPositionMs = resumeMs) }
        resumeBannerJob = scope.launch {
            delay(5_000L)
            _uiState.update { it.copy(resumeBannerPositionMs = null) }
        }
    }

    fun dismissResumeBanner() {
        resumeBannerJob?.cancel()
        _uiState.update { it.copy(resumeBannerPositionMs = null) }
    }

    fun startOverActiveVideo() {
        dismissResumeBanner()
        seekTo(0L)
    }

    fun minimizePlayer() {
        setTempSpeedBoost(false)
        flushWatchHistory()
        _uiState.update { if (it.activeVideo != null) it.copy(sheetState = PlayerSheetState.MINI) else it }
    }

    fun expandPlayer() {
        _uiState.update { if (it.activeVideo != null) it.copy(sheetState = PlayerSheetState.EXPANDED) else it }
    }

    fun closePlayer() {
        flushWatchHistory()
        setTempSpeedBoost(false)
        subtitleFetchJob?.cancel()
        subtitleRequestToken.incrementAndGet()
        sessionToken.incrementAndGet()
        loadJob?.cancel()
        radioFetchJob?.cancel()
        retryJob?.cancel()
        queuePreloader.clear()
        runOnMain {
            player?.stop()
            player?.clearMediaItems()
        }
        activeBundle = null
        activeVideoOption = null
        _uiState.value = PlaybackUiState(
            captionTextSize = currentPrefs.captionTextSize,
            longPressBoostSpeed = currentPrefs.longPressBoostSpeed,
            doubleTapSeekSeconds = currentPrefs.doubleTapSeekSeconds,
            basePlaybackSpeed = currentPrefs.defaultPlaybackSpeed,
            activePlaybackSpeed = currentPrefs.defaultPlaybackSpeed,
            isBackgroundAudioMode = currentPrefs.backgroundAudioMode,
            isPipEnabled = currentPrefs.pipEnabled,
            activeDefaultQualityLabel = activeDefaultQualityLabel(),
        )
        _progress.value = PlaybackProgress()
    }

    fun undoLastSponsorSkip() {
        val undo = _uiState.value.skipUndo ?: return
        sponsorBlockController.markSkipped(undo.segment.uuid)
        seekTo(undo.returnToMs)
        _uiState.update { it.copy(skipUndo = null) }
    }

    fun dismissSkipUndo() {
        undoToastJob?.cancel()
        _uiState.update { it.copy(skipUndo = null) }
    }

    fun dismissHighlight(uuid: String) {
        _uiState.update { s ->
            if (uuid in s.dismissedHighlightUuids) s
            else s.copy(dismissedHighlightUuids = s.dismissedHighlightUuids + uuid)
        }
    }

    fun jumpToHighlight(segment: SponsorSegment) {
        seekTo(segment.startMs)
        dismissHighlight(segment.uuid)
    }

    fun toggleLikeActiveVideo() {
        val video = _uiState.value.activeVideo ?: return
        scope.launch {
            val liked = repository.toggleLike(video)
            _uiState.update { it.copy(isActiveVideoLiked = liked, isActiveVideoDisliked = if (liked) false else it.isActiveVideoDisliked) }
        }
    }

    fun toggleDislikeActiveVideo() {
        val video = _uiState.value.activeVideo ?: return
        scope.launch {
            val disliked = repository.toggleDislike(video.id)
            _uiState.update { it.copy(isActiveVideoDisliked = disliked, isActiveVideoLiked = if (disliked) false else it.isActiveVideoLiked) }
        }
    }

    fun toggleWatchLaterActiveVideo() {
        val video = _uiState.value.activeVideo ?: return
        val save = !_uiState.value.isActiveVideoWatchLater
        scope.launch {
            repository.setWatchLater(video, save)
            _uiState.update { it.copy(isActiveVideoWatchLater = save) }
        }
    }

    fun toggleSubscribeActiveChannel() {
        val video = _uiState.value.activeVideo ?: return
        if (video.channelId.isBlank()) return
        val channel = ChannelItem(
            id = video.channelId,
            url = video.channelUrl.ifBlank { "https://www.youtube.com/channel/${video.channelId}" },
            name = video.channelName,
            avatarUrl = video.channelAvatarUrl,
            subscriberCount = _uiState.value.subscriberCount,
        )
        scope.launch {
            val sub = repository.toggleSubscription(channel)
            _uiState.update { it.copy(isActiveChannelSubscribed = sub) }
            if (sub) {
                _subscribeBannerEvent.value = channel
            }
        }
    }

    fun loadCommentsIfNeeded() {
        val video = _uiState.value.activeVideo ?: return
        if (_uiState.value.comments.isNotEmpty() || _uiState.value.isLoadingComments) return
        val token = sessionToken.get()
        _uiState.update { it.copy(isLoadingComments = true, commentsError = null) }
        scope.launch {
            extractor.fetchComments(video.url)
                .onSuccess { page ->
                    if (token != sessionToken.get()) return@onSuccess
                    commentsNextPage = page.nextPage
                    commentsUrl = page.commentsUrl
                    _uiState.update {
                        it.copy(
                            comments = page.comments,
                            commentsTotalCount = page.totalCount,
                            commentsHasMore = page.nextPage != null,
                            isLoadingComments = false,
                        )
                    }
                }
                .onFailure { err ->
                    if (token != sessionToken.get()) return@onFailure
                    _uiState.update {
                        it.copy(
                            isLoadingComments = false,
                            commentsError = err.localizedMessage ?: "Comments unavailable",
                        )
                    }
                }
        }
    }

    fun loadMoreComments() {
        val next = commentsNextPage ?: return
        if (_uiState.value.isLoadingComments) return
        val token = sessionToken.get()
        _uiState.update { it.copy(isLoadingComments = true) }
        scope.launch {
            extractor.fetchMoreComments(commentsUrl, next)
                .onSuccess { page ->
                    if (token != sessionToken.get()) return@onSuccess
                    commentsNextPage = page.nextPage
                    _uiState.update {
                        it.copy(
                            comments = (it.comments + page.comments).distinctBy { c -> c.id },
                            commentsHasMore = page.nextPage != null,
                            isLoadingComments = false,
                        )
                    }
                }
                .onFailure {
                    if (token != sessionToken.get()) return@onFailure
                    _uiState.update { it.copy(isLoadingComments = false) }
                }
        }
    }

    private fun observeActiveVideoFlags(video: VideoItem) {
        likeObserverJob?.cancel()
        dislikeObserverJob?.cancel()
        watchLaterObserverJob?.cancel()
        subObserverJob?.cancel()
        likeObserverJob = scope.launch {
            repository.observeIsLiked(video.id).collect { liked ->
                _uiState.update { it.copy(isActiveVideoLiked = liked) }
            }
        }
        dislikeObserverJob = scope.launch {
            repository.observeIsDisliked(video.id).collect { disliked ->
                _uiState.update { it.copy(isActiveVideoDisliked = disliked) }
            }
        }
        watchLaterObserverJob = scope.launch {
            repository.observeIsWatchLater(video.id).collect { wl ->
                _uiState.update { it.copy(isActiveVideoWatchLater = wl) }
            }
        }
        if (video.channelId.isNotBlank()) {
            subObserverJob = scope.launch {
                repository.observeIsSubscribed(video.channelId).collect { sub ->
                    _uiState.update { it.copy(isActiveChannelSubscribed = sub) }
                }
            }
        }
    }

    private fun startProgressTicker() {
        progressTickJob?.cancel()
        progressTickJob = scope.launch {
            while (isActive) {
                val p = player
                val active = _uiState.value.activeVideo
                if (p != null && active != null &&
                    p.currentMediaItem?.mediaId == active.id &&
                    p.playbackState != Player.STATE_BUFFERING
                ) {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val buf = p.bufferedPosition.coerceAtLeast(0L)
                    val dur = p.duration.takeIf { it > 0L } ?: active.durationMs
                    val playing = p.isPlaying
                    _progress.value = PlaybackProgress(
                        videoId = active.id,
                        positionMs = pos,
                        bufferedPositionMs = buf,
                        durationMs = dur,
                        positionTimestampMs = SystemClock.elapsedRealtime(),
                        isPlaying = playing,
                        isBuffering = false,
                    )

                    val hit = sponsorBlockController.findSkipCandidate(
                        videoId = active.id,
                        positionMs = pos,
                        segments = _uiState.value.sponsorSegments,
                        isPlaying = playing,
                        enabled = currentPrefs.sponsorBlockEnabled,
                    )
                    if (hit != null) {
                        p.seekTo(hit.endMs)
                        _uiState.update { it.copy(skipUndo = SkipUndoState(hit, pos)) }
                        undoToastJob?.cancel()
                        undoToastJob = scope.launch {
                            delay(AppConfig.SKIP_TOAST_DURATION_MS)
                            _uiState.update { s -> if (s.skipUndo?.segment?.uuid == hit.uuid) s.copy(skipUndo = null) else s }
                        }
                    }

                    if (playing && p.playbackState == Player.STATE_READY &&
                        healthyPlaybackStartMs > 0L &&
                        retryStep > 0 &&
                        SystemClock.elapsedRealtime() - healthyPlaybackStartMs >= SUSTAINED_PLAYBACK_RESET_MS
                    ) {
                        retryVideoId = active.id
                        retryStep = 0
                    }

                    maybeAdaptQualityForBandwidth(forceImmediate = false)

                    historyTracker.maybeSaveThrottled(scope, active.id, pos, dur, playing)
                }
                delay(AppConfig.PROGRESS_TICK_MS)
            }
        }
    }

    private fun currentEstimatedBandwidthBps(): Long {
        if (smoothedBandwidthBps > 0L) return smoothedBandwidthBps
        return runCatching { bandwidthMeter?.bitrateEstimate ?: 0L }.getOrDefault(0L)
            .takeIf { it > 0L } ?: 0L
    }

    private fun maybeAdaptQualityForBandwidth(forceImmediate: Boolean) {
        val state = _uiState.value
        val active = state.activeVideo ?: return
        val bundle = activeBundle ?: return
        val p = player ?: return

        // Strictly Auto mode only — NEVER override manual choice, Audio Only, or offline files.
        val isAutoMode = state.selectedQualityLabel == "Auto" &&
            state.sessionQualityOverride == null &&
            !state.isAudioOnly &&
            !active.isOfflineAvailable &&
            activeLocalFileUri == null
        if (!isAutoMode) return

        val now = SystemClock.elapsedRealtime()
        if (!forceImmediate && now - lastAdaptiveEvalElapsedMs < 2_000L) return
        lastAdaptiveEvalElapsedMs = now

        while (recentRebufferTimestamps.isNotEmpty() &&
            now - recentRebufferTimestamps.first() > AdaptiveQualityPolicy.REBUFFER_WINDOW_MS
        ) {
            recentRebufferTimestamps.removeFirst()
        }

        val currentVideoOpt = activeVideoOption ?: return
        val pool = if (bundle.videoOptions.isNotEmpty()) bundle.videoOptions else bundle.progressiveOptions
        val maxCapHeight = desiredTargetHeight()
        val elapsedSinceSwitch = if (lastAdaptiveSwitchElapsedMs == 0L) {
            AdaptiveQualityPolicy.DEFAULT_ROUTINE_COOLDOWN_MS
        } else {
            (now - lastAdaptiveSwitchElapsedMs).coerceAtLeast(0L)
        }

        val nextOpt = adaptivePolicy.selectTargetOption(
            isAutoMode = true,
            options = pool,
            currentOption = currentVideoOpt,
            estimatedBps = currentEstimatedBandwidthBps(),
            maxCapHeight = maxCapHeight,
            prefer60fps = prefer60fpsOnCurrentNetwork(),
            preferredCodec = currentPrefs.preferredCodec,
            elapsedSinceLastSwitchMs = elapsedSinceSwitch,
            sampleCount = bandwidthSampleCount,
            recentRebufferCount = recentRebufferTimestamps.size,
        ) ?: return

        val chosenAudio = state.selectedAudioTrack ?: AudioTrackSelector.selectDefaultTrack(
            tracks = bundle.audioTracks,
            mode = currentPrefs.defaultAudioMode,
            deviceLanguageTag = Locale.getDefault().toLanguageTag(),
        )
        val currentPos = runCatching { p.currentPosition }.getOrDefault(_progress.value.positionMs).coerceAtLeast(0L)
        val wasPlaying = runCatching { p.playWhenReady }.getOrDefault(true)

        lastAdaptiveSwitchElapsedMs = now
        recentRebufferTimestamps.clear()
        activeVideoOption = nextOpt
        runCatching {
            applyMediaSource(
                video = active,
                videoOpt = nextOpt,
                audioOpt = chosenAudio,
                subtitleOpt = null,
                seekToMs = currentPos,
                autoPlay = wasPlaying,
            )
            _uiState.update {
                it.copy(
                    actualPlayingHeight = nextOpt.effectiveTierHeight,
                    activeQualityBadge = nextOpt.qualityBadge,
                    streamError = null,
                )
            }
        }.onFailure { err ->
            DiagnosticsLogger.recordNonFatal("AdaptiveQuality", "Failed seamless switch to ${nextOpt.effectiveTierHeight}p", err)
            activeVideoOption = currentVideoOpt
        }
    }

    private suspend fun waitForPlayerAttached() {
        var attempts = 0
        while (player == null && attempts < 30) {
            delay(50L)
            attempts++
        }
    }

    fun isCurrentNetworkWifi(): Boolean = connectivityMonitor.isCurrentlyWifi()

    fun activeDefaultNetworkLabel(): String {
        return if (connectivityMonitor.isCurrentlyWifi() || currentPrefs.mobileQualityLabel == "Same as Wi-Fi") {
            "Wi-Fi"
        } else {
            "Mobile Data"
        }
    }

    /** Saved default video quality label for the currently active network. */
    fun activeDefaultQualityLabel(): String {
        return if (connectivityMonitor.isCurrentlyWifi() || currentPrefs.mobileQualityLabel == "Same as Wi-Fi") {
            currentPrefs.wifiQualityLabel
        } else {
            currentPrefs.mobileQualityLabel
        }
    }

    /** Persists [label] immediately as the default quality for the active network (ignores "Audio Only"). */
    fun setQualityAsDefault(label: String) {
        if (label.isBlank() || label == "Audio Only") return
        val onWifi = connectivityMonitor.isCurrentlyWifi()
        val saveToWifi = onWifi || currentPrefs.mobileQualityLabel == "Same as Wi-Fi"
        currentPrefs = if (saveToWifi) {
            currentPrefs.copy(wifiQualityLabel = label)
        } else {
            currentPrefs.copy(mobileQualityLabel = label)
        }
        _uiState.update { it.copy(activeDefaultQualityLabel = label) }
        scope.launch {
            if (saveToWifi) {
                preferencesManager.setWifiQuality(label)
            } else {
                preferencesManager.setMobileQuality(label)
            }
        }
    }

    private fun desiredQualityLabel(): String {
        return if (connectivityMonitor.isCurrentlyWifi()) {
            currentPrefs.wifiQualityLabel
        } else {
            if (currentPrefs.mobileQualityLabel == "Same as Wi-Fi") currentPrefs.wifiQualityLabel
            else currentPrefs.mobileQualityLabel
        }
    }

    private fun desiredTargetHeight(): Int {
        val label = desiredQualityLabel()
        return when (label) {
            "Auto" -> if (connectivityMonitor.isCurrentlyWifi()) 1080 else 720
            "Audio Only" -> 0
            else -> ResolutionTierResolver.parseTargetHeight(label) ?: 1080
        }
    }

    private fun activeTargetHeight(): Int {
        val overrideLabel = _uiState.value.sessionQualityOverride
        if (!overrideLabel.isNullOrBlank() && !overrideLabel.equals("Auto", ignoreCase = true)) {
            if (overrideLabel == "Audio Only") return 0
            return ResolutionTierResolver.parseTargetHeight(overrideLabel) ?: desiredTargetHeight()
        }
        return desiredTargetHeight()
    }

    private fun buildFallbackNote(requestedOverride: String?, chosen: StreamOption?): String? {
        if (requestedOverride.isNullOrBlank() || requestedOverride.equals("Auto", ignoreCase = true) || requestedOverride == "Audio Only") {
            return null
        }
        val reqHeight = ResolutionTierResolver.parseTargetHeight(requestedOverride) ?: return null
        val actualHeight = chosen?.effectiveTierHeight ?: return null
        return if (actualHeight != reqHeight) {
            "Requested ${reqHeight}p unavailable · playing ${actualHeight}p"
        } else {
            null
        }
    }

    private fun prefer60fpsOnCurrentNetwork(): Boolean {
        return if (connectivityMonitor.isCurrentlyWifi()) {
            currentPrefs.prefer60fpsWifi
        } else {
            currentPrefs.prefer60fpsMobile
        }
    }

    private fun codecMatchesPreference(codec: String, pref: String): Boolean {
        val norm = QualityBadgeFormatter.normalizeCodec(codec)
        return when (pref) {
            "H.264 (AVC)" -> norm == "AVC"
            "VP9" -> norm == "VP9"
            "AV1" -> norm == "AV1"
            else -> true
        }
    }

    private fun pickBestVideoOption(
        videoOnly: List<StreamOption>,
        progressive: List<StreamOption>,
        targetHeight: Int,
    ): StreamOption? {
        val prefer60 = prefer60fpsOnCurrentNetwork()
        val codecPref = currentPrefs.preferredCodec
        val pool = if (videoOnly.isNotEmpty()) videoOnly else progressive
        if (pool.isEmpty()) return null

        val capped = pool.filter { it.effectiveTierHeight in 1..targetHeight }.ifEmpty {
            listOfNotNull(pool.minByOrNull { it.effectiveTierHeight })
        }
        val codecFiltered = if (codecPref != "Auto") {
            capped.filter { codecMatchesPreference(it.codec, codecPref) }.ifEmpty { capped }
        } else capped

        val fpsComparator = if (prefer60) {
            compareBy<StreamOption>({ it.effectiveTierHeight }, { it.fps }, { it.bitrateKbps })
        } else {
            compareBy<StreamOption>({ it.effectiveTierHeight }, { if (it.fps <= 30) 1 else 0 }, { it.bitrateKbps })
        }
        return codecFiltered.maxWithOrNull(fpsComparator) ?: pool.firstOrNull()
    }

    private fun pickSafeAvcVideoOption(
        videoOnly: List<StreamOption>,
        progressive: List<StreamOption>,
        targetHeight: Int,
    ): StreamOption? {
        val avcOnly = videoOnly.filter { it.codec.contains("avc", true) || it.codec.contains("h264", true) }
        val atOrBelow = avcOnly.filter { it.effectiveTierHeight in 1..targetHeight }
        if (atOrBelow.isNotEmpty()) {
            return atOrBelow.maxWithOrNull(compareBy({ it.effectiveTierHeight }, { it.bitrateKbps }))
        }
        if (avcOnly.isNotEmpty()) return avcOnly.minByOrNull { it.effectiveTierHeight }
        val progAtOrBelow = progressive.filter { it.effectiveTierHeight in 1..targetHeight }
        return progAtOrBelow.maxByOrNull { it.effectiveTierHeight } ?: progressive.firstOrNull()
    }

    private fun buildDistinctQualityOptions(
        videoOnly: List<StreamOption>,
        progressive: List<StreamOption>,
    ): List<StreamOption> {
        return (videoOnly + progressive)
            .filter { it.effectiveTierHeight > 0 }
            .groupBy { it.effectiveTierHeight }
            .mapNotNull { (_, group) ->
                group.maxWithOrNull(compareBy({ it.fps }, { it.bitrateKbps }))
            }
            .sortedByDescending { it.effectiveTierHeight }
    }

    private fun extractAmbientColorAsync(video: VideoItem) {
        paletteCache.get(video.id)?.let { cached ->
            _uiState.update { it.copy(ambientColor = cached) }
            return
        }
        scope.launch {
            val bmp = loadSmallBitmapForPalette(video, video.localThumbnailPath) ?: return@launch
            val color = paletteCache.extractAmbientColor(video.id, bmp)
            runCatching { bmp.recycle() }
            if (_uiState.value.activeVideo?.id == video.id) {
                _uiState.update { it.copy(ambientColor = color) }
            }
        }
    }

    private suspend fun loadSmallBitmapForPalette(video: VideoItem, localPath: String?): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = when {
                    !localPath.isNullOrBlank() && File(localPath).exists() -> File(localPath).readBytes()
                    video.thumbnailUrl.isNotBlank() -> {
                        val req = Request.Builder().url(video.thumbnailUrl).build()
                        okHttpClient.newCall(req).execute().use { res ->
                            if (res.isSuccessful) res.body?.bytes() else null
                        }
                    }
                    else -> null
                } ?: return@runCatching null

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > AppConfig.PALETTE_MAX_DIMENSION ||
                    bounds.outHeight / sample > AppConfig.PALETTE_MAX_DIMENSION
                ) {
                    sample *= 2
                }
                BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
}
