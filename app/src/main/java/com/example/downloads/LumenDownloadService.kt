package com.example.downloads

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.LumenApp
import com.example.R
import com.example.config.AppConfig
import com.example.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LumenDownloadService : Service() {

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            DiagnosticsLogger.recordNonFatal("DownloadService", "Unhandled download service error", throwable)
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler)

    private val lockGuard = Any()
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var lockedActiveCount: Int = 0

    override fun onCreate() {
        super.onCreate()
        ensureForegroundStarted()

        val manager = (application as LumenApp).container.downloadManager
        val nm = getSystemService(NotificationManager::class.java)
        scope.launch {
            manager.aggregateProgress.collect { prog ->
                updateLocksForActiveCount(prog.activeCount)
                if (prog.activeCount > 0 && nm != null) {
                    val pct = (prog.overallProgress * 100f).toInt().coerceIn(0, 100)
                    val title = if (prog.activeCount > 1) {
                        "${prog.currentTitle} (+${prog.activeCount - 1} more)"
                    } else prog.currentTitle
                    val metrics = buildList {
                        if (prog.totalBytesPerSec > 0L) {
                            add(DownloadSpeedFormatter.formatSpeed(prog.totalBytesPerSec))
                        }
                        if (prog.totalBytes > 0L) {
                            add("${DownloadSpeedFormatter.formatMb(prog.downloadedBytes)} / ${DownloadSpeedFormatter.formatMb(prog.totalBytes)}")
                        } else if (prog.downloadedBytes > 0L) {
                            add(DownloadSpeedFormatter.formatMb(prog.downloadedBytes))
                        }
                        prog.etaSeconds?.let { eta ->
                            add("ETA ${DownloadSpeedFormatter.formatEta(eta)}")
                        }
                    }.joinToString(" · ")
                    val contentText = if (metrics.isNotEmpty()) "$title · $metrics" else title
                    runCatching { nm.notify(AppConfig.NOTIFICATION_ID_DOWNLOAD, buildNotification(contentText, pct)) }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Call startForeground() synchronously on every start command before any OkHttp/SAF work.
        ensureForegroundStarted()
        return START_NOT_STICKY
    }

    /**
     * Centralized count-based non-reference-counted lock coordination:
     * - Acquires on 0 -> 1 active downloads (with safety timeout on WakeLock).
     * - Releases strictly on 1 -> 0 active downloads, checking isHeld before release().
     */
    private fun updateLocksForActiveCount(activeCount: Int) {
        synchronized(lockGuard) {
            val prev = lockedActiveCount
            lockedActiveCount = activeCount.coerceAtLeast(0)
            if (prev == 0 && lockedActiveCount > 0) {
                acquireLocksLocked()
            } else if (prev > 0 && lockedActiveCount == 0) {
                releaseLocksLocked()
            }
        }
    }

    private fun acquireLocksLocked() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            if (pm != null && wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Lumen:DownloadWakeLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                // 30-minute safety cap prevents permanent battery drain if a service leaks
                wakeLock?.acquire(30L * 60L * 1000L)
            }
        }.onFailure {
            DiagnosticsLogger.recordNonFatal("DownloadService", "Could not acquire WakeLock", it)
        }

        runCatching {
            val wm = applicationContext.getSystemService(WifiManager::class.java)
            if (wm != null && wifiLock == null) {
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "Lumen:DownloadWifiLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        }.onFailure {
            DiagnosticsLogger.recordNonFatal("DownloadService", "Could not acquire WifiLock", it)
        }
    }

    private fun releaseLocksLocked() {
        runCatching {
            wakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
        }.onFailure {
            DiagnosticsLogger.recordNonFatal("DownloadService", "Could not release WakeLock", it)
        }
        runCatching {
            wifiLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
        }.onFailure {
            DiagnosticsLogger.recordNonFatal("DownloadService", "Could not release WifiLock", it)
        }
    }

    private fun ensureForegroundStarted() {
        ensureChannel()
        val initial = buildNotification("Preparing download…", 0)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else 0
        runCatching {
            ServiceCompat.startForeground(this, AppConfig.NOTIFICATION_ID_DOWNLOAD, initial, fgsType)
        }.onFailure {
            DiagnosticsLogger.recordNonFatal("DownloadService", "Failed startForeground", it)
        }
    }

    /**
     * Android 15 (API 35+) dataSync 6-hour/24h foreground service budget safeguard:
     * Checkpoint/cancel active work and stop foreground immediately to avoid ForegroundServiceDidNotStopInTimeException.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        synchronized(lockGuard) {
            lockedActiveCount = 0
            releaseLocksLocked()
        }
        runCatching { (application as LumenApp).container.downloadManager.handleServiceTimeout() }
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf(startId)
    }

    private fun buildNotification(text: String, progressPercent: Int): Notification {
        return NotificationCompat.Builder(this, AppConfig.CHANNEL_ID_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Lumen Downloads")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPercent, progressPercent == 0)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                AppConfig.CHANNEL_ID_DOWNLOADS,
                getString(R.string.notification_channel_downloads),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_downloads_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        synchronized(lockGuard) {
            lockedActiveCount = 0
            releaseLocksLocked()
        }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
