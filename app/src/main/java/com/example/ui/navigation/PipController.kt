package com.example.ui.navigation

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.core.content.ContextCompat
import com.example.playback.PlaybackController

class PipController(
    private val activity: Activity,
    private val controller: PlaybackController,
    private val onTransitioningChanged: (Boolean) -> Unit,
) {
    private var sourceRect: Rect? = null

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_PIP_CONTROL) return
            when (intent.getIntExtra(EXTRA_PIP_CMD, 0)) {
                PIP_CMD_PREV -> controller.skipToPrevious()
                PIP_CMD_PLAY_PAUSE -> controller.togglePlayPause()
                PIP_CMD_NEXT -> controller.skipToNext()
            }
        }
    }

    fun register() {
        ContextCompat.registerReceiver(
            activity,
            pipReceiver,
            IntentFilter(ACTION_PIP_CONTROL),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    fun unregister() {
        runCatching { activity.unregisterReceiver(pipReceiver) }
    }

    fun updateSourceRect(rect: Rect) {
        sourceRect = rect
    }

    fun updateParams(autoEnter: Boolean, isPlaying: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                buildParams(autoEnter, isPlaying)?.let { activity.setPictureInPictureParams(it) }
            }
        }
    }

    fun enterPipSafely(isPlaying: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            onTransitioningChanged(true)
            runCatching {
                buildParams(autoEnter = isPlaying, isPlaying = isPlaying)?.let {
                    activity.enterPictureInPictureMode(it)
                }
            }.onFailure {
                onTransitioningChanged(false)
            }
        }
    }

    private fun buildParams(autoEnter: Boolean, isPlaying: Boolean): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(
                listOf(
                    pipAction(PIP_CMD_PREV, "Previous", android.R.drawable.ic_media_previous),
                    pipAction(
                        PIP_CMD_PLAY_PAUSE,
                        if (isPlaying) "Pause" else "Play",
                        if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    ),
                    pipAction(PIP_CMD_NEXT, "Next", android.R.drawable.ic_media_next),
                ),
            )
        sourceRect?.takeIf { !it.isEmpty }?.let { builder.setSourceRectHint(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun pipAction(cmd: Int, title: String, iconRes: Int): RemoteAction {
        val pi = PendingIntent.getBroadcast(
            activity,
            cmd,
            Intent(ACTION_PIP_CONTROL).setPackage(activity.packageName).putExtra(EXTRA_PIP_CMD, cmd),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return RemoteAction(Icon.createWithResource(activity, iconRes), title, title, pi)
    }

    companion object {
        private const val ACTION_PIP_CONTROL = "com.example.lumen.PIP_CONTROL"
        private const val EXTRA_PIP_CMD = "cmd"
        private const val PIP_CMD_PREV = 1
        private const val PIP_CMD_PLAY_PAUSE = 2
        private const val PIP_CMD_NEXT = 3
    }
}
