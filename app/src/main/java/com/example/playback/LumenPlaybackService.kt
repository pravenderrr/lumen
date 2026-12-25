package com.example.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.LumenApp
import com.example.MainActivity
import com.example.R
import com.example.config.AppConfig
import com.example.diagnostics.DiagnosticsLogger
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class LumenPlaybackService : MediaSessionService() {

    companion object {
        const val COMMAND_TOGGLE_FAVORITE = "com.example.lumen.TOGGLE_FAVORITE"
        const val COMMAND_PREVIOUS = "com.example.lumen.PREVIOUS"
        const val COMMAND_NEXT = "com.example.lumen.NEXT"
        // Reuses Media3 DefaultMediaNotificationProvider's notification ID so real playback
        // notifications replace the placeholder cleanly without duplicate notifications.
        private const val PLACEHOLDER_NOTIFICATION_ID = DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            DiagnosticsLogger.recordNonFatal("PlaybackService", "Unhandled service coroutine error", throwable)
        }
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)
    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private var bandwidthMeter: DefaultBandwidthMeter? = null
    private val bandwidthListener = BandwidthMeter.EventListener { elapsedMs, bytesTransferred, bitrateEstimate ->
        appContainer.playbackController.onBandwidthSample(elapsedMs.toLong(), bytesTransferred, bitrateEstimate)
    }

    @Volatile
    private var isPlaceholderForegroundActive = false

    private val appContainer get() = (application as LumenApp).container

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val trackSelector = DefaultTrackSelector(this).apply {
            parameters = buildUponParameters()
                .setPreferredAudioLanguages()
                .build()
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs
                45_000, // maxBufferMs
                1_000,  // bufferForPlaybackMs
                2_000,  // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val meter = DefaultBandwidthMeter.Builder(this).build().also {
            it.addEventListener(Handler(Looper.getMainLooper()), bandwidthListener)
            bandwidthMeter = it
        }
        appContainer.mediaSourceBuilder.setBandwidthMeter(meter)

        player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .setBandwidthMeter(meter)
            .setTrackSelector(trackSelector)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val base = super.onConnect(session, controller)
                val sessionCommands = base.availableSessionCommands.buildUpon()
                    .add(SessionCommand(COMMAND_TOGGLE_FAVORITE, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_PREVIOUS, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_NEXT, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(base.availablePlayerCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    COMMAND_TOGGLE_FAVORITE -> {
                        serviceScope.launch {
                            appContainer.playbackController.toggleLikeActiveVideo()
                            updateCustomButtons(appContainer.playbackController.uiState.value.isActiveVideoLiked)
                        }
                    }
                    COMMAND_PREVIOUS -> appContainer.playbackController.skipToPrevious()
                    COMMAND_NEXT -> appContainer.playbackController.skipToNext()
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .setCallback(callback)
            .build()

        appContainer.playbackController.attachPlayer(player, trackSelector, bandwidthMeter)

        // Two-way sync Favorite button icon in Android 13+ notification shade
        serviceScope.launch {
            appContainer.playbackController.uiState
                .map { it.isActiveVideoLiked }
                .distinctUntilChanged()
                .collect { isLiked ->
                    updateCustomButtons(isLiked)
                }
        }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                appContainer.playbackController.onAudioSessionIdChanged(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && isPlaceholderForegroundActive) {
                    // Media3's MediaNotificationManager now owns notification ID 1001
                    isPlaceholderForegroundActive = false
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.mediaItemCount > 0) {
                    isPlaceholderForegroundActive = false
                } else if (
                    isPlaceholderForegroundActive &&
                    (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) &&
                    player.mediaItemCount == 0
                ) {
                    clearPlaceholderForeground()
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (isPlaceholderForegroundActive && player.mediaItemCount == 0) {
                    clearPlaceholderForeground()
                }
            }
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Synchronous foreground fail-safe BEFORE super.onStartCommand() or any I/O/extraction:
        // Satisfies Android's 5-second startForeground() contract for explicit foreground-start
        // intents (e.g., media button wake-ups or legacy starts) without throwing.
        val hasActiveMedia = ::player.isInitialized && player.mediaItemCount > 0
        if (!hasActiveMedia && !hasActiveNotificationPosted()) {
            ensureNotificationChannel()
            promoteToForegroundPlaceholder()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    /**
     * Android 15 (API 35+) foreground service timeout safeguard.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        runCatching { appContainer.playbackController.setTempSpeedBoost(false) }
        runCatching {
            if (::player.isInitialized) player.pause()
        }
        clearPlaceholderForeground()
        stopSelf(startId)
    }

    private fun hasActiveNotificationPosted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        val nm = getSystemService(NotificationManager::class.java) ?: return false
        return runCatching {
            nm.activeNotifications.any { it.id == PLACEHOLDER_NOTIFICATION_ID }
        }.getOrDefault(false)
    }

    private fun promoteToForegroundPlaceholder() {
        runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                PLACEHOLDER_NOTIFICATION_ID,
                buildPlaceholderNotification(),
                fgsType,
            )
            isPlaceholderForegroundActive = true
        }.onFailure {
            DiagnosticsLogger.recordNonFatal("PlaybackService", "Failed immediate startForeground", it)
        }
    }

    private fun clearPlaceholderForeground() {
        isPlaceholderForegroundActive = false
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        runCatching { getSystemService(NotificationManager::class.java)?.cancel(PLACEHOLDER_NOTIFICATION_ID) }
    }

    private fun buildPlaceholderNotification(): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, AppConfig.CHANNEL_ID_PLAYBACK)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Lumen")
            .setContentText("Preparing playback…")
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
    }

    private fun updateCustomButtons(isLiked: Boolean) {
        val session = mediaSession ?: return
        runCatching {
            val prevBtn = CommandButton.Builder()
                .setDisplayName(getString(R.string.action_previous))
                .setSessionCommand(SessionCommand(COMMAND_PREVIOUS, Bundle.EMPTY))
                .setIconResId(android.R.drawable.ic_media_previous)
                .build()

            val nextBtn = CommandButton.Builder()
                .setDisplayName(getString(R.string.action_next))
                .setSessionCommand(SessionCommand(COMMAND_NEXT, Bundle.EMPTY))
                .setIconResId(android.R.drawable.ic_media_next)
                .build()

            val favIcon = if (isLiked) {
                android.R.drawable.btn_star_big_on
            } else {
                android.R.drawable.btn_star_big_off
            }
            val favBtn = CommandButton.Builder()
                .setDisplayName(getString(R.string.action_save_favorite))
                .setSessionCommand(SessionCommand(COMMAND_TOGGLE_FAVORITE, Bundle.EMPTY))
                .setIconResId(favIcon)
                .build()

            session.setCustomLayout(listOf(prevBtn, nextBtn, favBtn))
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val shouldKeepPlaying = if (::player.isInitialized) {
            runCatching { player.playWhenReady && player.playbackState != Player.STATE_ENDED }.getOrDefault(false)
        } else {
            false
        }
        if (!shouldKeepPlaying) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        runCatching { appContainer.mediaSourceBuilder.setBandwidthMeter(null) }
        runCatching { bandwidthMeter?.removeEventListener(bandwidthListener) }
        bandwidthMeter = null
        runCatching { appContainer.playbackController.detachPlayer() }
        mediaSession?.run {
            runCatching {
                if (this@LumenPlaybackService::player.isInitialized) this@LumenPlaybackService.player.release()
            }
            runCatching { release() }
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                AppConfig.CHANNEL_ID_PLAYBACK,
                getString(R.string.notification_channel_playback),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_playback_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
