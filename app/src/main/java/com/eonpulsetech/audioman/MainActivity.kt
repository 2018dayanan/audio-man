package com.eonpulsetech.audioman

import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.eonpulsetech.audioman.service.FloatingButtonService as FloService
import android.os.Build
import androidx.core.content.FileProvider
import com.eonpulsetech.audioman.controller.AppController
import com.eonpulsetech.audioman.controller.PlaybackState
import com.eonpulsetech.audioman.ui.screens.AppFlow
import com.eonpulsetech.audioman.ui.theme.MyApplicationTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var appController: AppController

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appController = AppController(this)

        startFloatingButton()

        setContent {
            MyApplicationTheme {
                val uiState by appController.uiState.collectAsState()
                AppFlow(
                    sharedPreferences = getSharedPreferences("app_preferences", MODE_PRIVATE),
                    permissionsLauncher = {
                        val perms = mutableListOf<String>()
                        perms.add(android.Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= 33)
                            perms.add(android.Manifest.permission.POST_NOTIFICATIONS)
                        permissionLauncher.launch(perms.toTypedArray())
                    },
                    onAccessibilitySettings = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    refreshRecordings = { appController.refreshRecordings() },
                    recordingList = uiState.recordings,
                    onRecordingSelected = { file -> appController.onRecordingSelected(file) },
                    playbackState = PlaybackState(
                        activeFile = uiState.activeRecording,
                        isPlaying = uiState.isPlaying,
                        position = uiState.playbackPosition,
                        duration = uiState.playbackDuration,
                        speed = uiState.playbackSpeed
                    ),
                    onPlaybackToggle = { appController.onPlaybackToggle() },
                    onPlaybackSpeed = { appController.onPlaybackSpeed(it) },
                    onPlaybackSeek = { appController.onPlaybackSeek(it) },
                    activeRecording = uiState.activeRecording,
                    onRenameRecording = { file, newName ->
                        appController.renameRecording(file, newName)
                    },
                    onDeleteRecording = { file ->
                        appController.deleteRecording(file)
                    },
                    onShareRecording = { file ->
                        shareRecording(file)
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        appController.refreshRecordings()
    }

    private fun shareRecording(file: File) {
        val uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share recording"))
    }

    private fun startFloatingButton() {
        val intent = Intent(this, FloService::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }
}
