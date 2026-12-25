package com.example.diagnostics

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.config.AppConfig
import com.example.util.DateTimeFormatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter

data class NonFatalErrorEntry(
    val timestamp: String,
    val tag: String,
    val message: String,
    val detail: String = "",
)

/**
 * In-app crash logger & non-fatal playback diagnostics store.
 * Chains cleanly onto the platform default UncaughtExceptionHandler so crashes are persisted
 * to filesDir/last_crash.txt without breaking system crash reporting.
 */
object DiagnosticsLogger {
    private const val TAG = "LumenDiagnostics"

    @Volatile
    private var crashFile: File? = null

    @Volatile
    private var installed = false

    @Volatile
    private var crashReportModified = false

    private val lock = Any()
    private val nonFatalBuffer = ArrayDeque<NonFatalErrorEntry>(AppConfig.DIAGNOSTICS_MAX_NON_FATAL)

    private val _lastCrashReport = MutableStateFlow<String?>(null)
    val lastCrashReport: StateFlow<String?> = _lastCrashReport.asStateFlow()

    private val _recentErrors = MutableStateFlow<List<NonFatalErrorEntry>>(emptyList())
    val recentErrors: StateFlow<List<NonFatalErrorEntry>> = _recentErrors.asStateFlow()

    fun install(context: Context) {
        val appContext = context.applicationContext
        val file = File(appContext.filesDir, AppConfig.CRASH_LOG_FILE_NAME)
        crashFile = file

        crashReportModified = false
        Thread(
            {
                if (file.exists()) {
                    val saved = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
                    if (!saved.isNullOrBlank() && !crashReportModified) {
                        _lastCrashReport.compareAndSet(null, saved)
                    }
                }
            },
            "lumen-crash-log-loader",
        ).apply {
            isDaemon = true
            start()
        }

        if (installed) return
        installed = true

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val report = formatCrashReport(thread, throwable)
                FileOutputStream(file, false).use { out ->
                    out.write(report.toByteArray(Charsets.UTF_8))
                    out.flush()
                    runCatching { out.fd.sync() }
                }
                crashReportModified = true
                _lastCrashReport.value = report
                Log.e(TAG, "Captured uncaught exception on ${thread.name}", throwable)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    fun recordNonFatal(tag: String, message: String, throwable: Throwable? = null) {
        val ts = nowTimestamp()
        val detail = throwable?.let { stackTraceString(it).take(1_200) }.orEmpty()
        Log.w("$TAG/$tag", "$message${if (detail.isNotEmpty()) "\n$detail" else ""}")
        synchronized(lock) {
            if (nonFatalBuffer.size >= AppConfig.DIAGNOSTICS_MAX_NON_FATAL) {
                nonFatalBuffer.removeFirst()
            }
            nonFatalBuffer.addLast(
                NonFatalErrorEntry(
                    timestamp = ts,
                    tag = tag,
                    message = message,
                    detail = detail,
                ),
            )
            _recentErrors.value = nonFatalBuffer.toList().asReversed()
        }
    }

    fun recordInfo(tag: String, message: String) {
        Log.i("$TAG/$tag", message)
    }

    fun clearCrashReport() {
        crashReportModified = true
        runCatching {
            crashFile?.takeIf { it.exists() }?.delete()
        }
        _lastCrashReport.value = null
    }

    fun clearNonFatalErrors() {
        synchronized(lock) {
            nonFatalBuffer.clear()
            _recentErrors.value = emptyList()
        }
    }

    private fun formatCrashReport(thread: Thread, throwable: Throwable): String {
        val sb = StringBuilder()
        sb.appendLine("Lumen Crash Report")
        sb.appendLine("Time: ${nowTimestamp()}")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})")
        sb.appendLine("Thread: ${thread.name}")
        sb.appendLine("Exception: ${throwable.javaClass.name}: ${throwable.message.orEmpty()}")
        sb.appendLine("---")
        sb.appendLine(stackTraceString(throwable))
        return sb.toString()
    }

    private fun stackTraceString(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }

    private fun nowTimestamp(): String = DateTimeFormatters.formatNowTimestamp()
}
