package com.example.playback

import android.os.SystemClock
import com.example.config.AppConfig
import com.example.data.repository.LumenRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Throttles Room watch-history position writes to every ~12 seconds during steady playback,
 * while exposing explicit flush() hooks for pause, seek, track switch, minimize, and close.
 */
class WatchHistoryTracker(
    private val repository: LumenRepository,
) {
    private var lastSavedElapsedMs: Long = 0L
    private var lastSavedVideoId: String = ""
    private var lastSavedPositionMs: Long = -1L

    @Volatile
    var isPaused: Boolean = false

    fun reset() {
        lastSavedElapsedMs = 0L
        lastSavedVideoId = ""
        lastSavedPositionMs = -1L
    }

    fun maybeSaveThrottled(
        scope: CoroutineScope,
        videoId: String,
        positionMs: Long,
        durationMs: Long,
        isPlaying: Boolean,
    ) {
        if (isPaused || !isPlaying || videoId.isBlank()) return
        val now = SystemClock.elapsedRealtime()
        if (videoId == lastSavedVideoId && now - lastSavedElapsedMs < AppConfig.HISTORY_SAVE_INTERVAL_MS) {
            return
        }
        commit(scope, videoId, positionMs, durationMs, now)
    }

    fun flushNow(
        scope: CoroutineScope,
        videoId: String,
        positionMs: Long,
        durationMs: Long,
    ) {
        if (isPaused || videoId.isBlank()) return
        val now = SystemClock.elapsedRealtime()
        if (videoId == lastSavedVideoId && kotlin.math.abs(positionMs - lastSavedPositionMs) < 1_000L) {
            return
        }
        commit(scope, videoId, positionMs, durationMs, now)
    }

    private fun commit(
        scope: CoroutineScope,
        videoId: String,
        positionMs: Long,
        durationMs: Long,
        elapsedNow: Long,
    ) {
        lastSavedVideoId = videoId
        lastSavedPositionMs = positionMs
        lastSavedElapsedMs = elapsedNow
        scope.launch {
            repository.updateHistoryPosition(videoId, positionMs, durationMs)
        }
    }
}
