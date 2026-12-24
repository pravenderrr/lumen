package com.example

import android.Manifest
import android.app.PictureInPictureUiState
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.FormatUtils
import com.example.model.PlayerSheetState
import com.example.model.ThemeMode
import com.example.model.VideoItem
import com.example.ui.navigation.LumenAppShell
import com.example.ui.navigation.PipController
import com.example.ui.theme.LumenTheme
import com.example.ui.viewmodel.LumenViewModel

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: LumenViewModel
    private lateinit var pipController: PipController
    private var isInPipModeState by mutableStateOf(false)
    private var isTransitioningToPipState by mutableStateOf(false)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Denial is non-fatal; playback and downloads proceed normally. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestPostNotificationsIfNeeded()

        val container = (application as LumenApp).container
        viewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LumenViewModel(container) as T
                }
            },
        )[LumenViewModel::class.java]

        pipController = PipController(
            activity = this,
            controller = viewModel.playbackController,
            onTransitioningChanged = { isTransitioningToPipState = it },
        )
        pipController.register()

        handleIncomingIntent(intent)

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val playbackState by viewModel.playbackController.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(
                playbackState.isPlaying,
                playbackState.isBackgroundAudioMode,
                playbackState.isAudioOnly,
                playbackState.activeVideo?.id,
            ) {
                pipController.updateParams(
                    autoEnter = playbackState.isPlaying &&
                        !playbackState.isBackgroundAudioMode &&
                        !playbackState.isAudioOnly &&
                        playbackState.activeVideo != null,
                    isPlaying = playbackState.isPlaying,
                )
            }

            LaunchedEffect(playbackState.sheetState) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (playbackState.sheetState == PlayerSheetState.FULLSCREEN) {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }

            LumenTheme(darkTheme = prefs.themeMode == ThemeMode.DARK) {
                LumenAppShell(
                    viewModel = viewModel,
                    isInPipMode = isInPipModeState,
                    isTransitioningToPip = isTransitioningToPipState,
                    onRequestPip = { pipController.enterPipSafely(playbackState.isPlaying) },
                    onUpdatePipSourceRect = { rect -> pipController.updateSourceRect(rect) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.data ?: return
        val url = data.toString()
        if (url.contains("youtube.com") || url.contains("youtu.be")) {
            val vid = FormatUtils.extractVideoId(url)
            viewModel.playbackController.playSingleVideo(
                VideoItem(
                    id = vid,
                    url = url,
                    title = "Loading video…",
                    channelName = "YouTube",
                ),
                openExpanded = true,
            )
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            isTransitioningToPipState = false
        }
    }

    override fun onPictureInPictureUiStateChanged(pipState: PictureInPictureUiState) {
        super.onPictureInPictureUiStateChanged(pipState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            isTransitioningToPipState = pipState.isTransitioningToPip
        }
    }

    private fun requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onDestroy() {
        pipController.unregister()
        super.onDestroy()
    }
}
