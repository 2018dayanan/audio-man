package com.eonpulsetech.audioman

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.eonpulsetech.audioman.controller.AppController
import com.eonpulsetech.audioman.controller.AuthController
import com.eonpulsetech.audioman.controller.PlaybackState
import kotlinx.coroutines.flow.SharedFlow
import com.eonpulsetech.audioman.storage.SessionManager
import com.eonpulsetech.audioman.ui.screens.AppFlow
import com.eonpulsetech.audioman.ui.theme.MyApplicationTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var appController: AppController
    private lateinit var sessionManager: SessionManager
    private lateinit var authController: AuthController
    private var hasAudioPermission by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appController = AppController(this)
        sessionManager = SessionManager(this)
        authController = AuthController(sessionManager)
        hasAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        setContent {
            MyApplicationTheme {
                val uiState by appController.uiState.collectAsState()
                AppFlow(
                    sharedPreferences = getSharedPreferences("app_preferences", MODE_PRIVATE),
                    sessionManager = sessionManager,
                    authController = authController,
                    hasAudioPermission = hasAudioPermission,
                    permissionsLauncher = { requestMissingPermissions() },
                    onAccessibilitySettings = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    refreshRecordings = { appController.refreshRecordings(syncRemote = false) },
                    syncRecordings = { appController.refreshRecordings(syncRemote = true) },
                    recordingList = uiState.recordings,
                    playbackPositionFlow = appController.playbackPosition,
                    onRecordingSelected = { file -> appController.onRecordingSelected(file) },
                    playbackState = PlaybackState(
                        activeFile = uiState.activeRecording,
                        isPlaying = uiState.isPlaying,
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
                    },
                    isRecording = uiState.isRecording,
                    audioSyncMessage = uiState.audioSyncMessage,
                    remoteAudioRecords = uiState.remoteAudioRecords,
                    aiBusy = uiState.aiBusy,
                    aiMessage = uiState.aiMessage,
                    aiTranscript = uiState.aiTranscript,
                    aiSummary = uiState.aiSummary,
                    chatMessages = uiState.chatMessages,
                    chatConversations = uiState.chatConversations,
                    onLoadRemoteAudioRecords = { appController.loadRemoteAudioRecords() },
                    onSummarizeAudio = { appController.summarizeAudio(it) },
                    onChatAboutAudio = { id, question -> appController.chatAboutAudio(id, question) },
                    onRefreshChatHistory = { appController.refreshChatConversations() },
                    onOpenChatConversation = { appController.openChatConversation(it) },
                    onResetAiConversation = { appController.resetAiConversation() },
                    onToggleRecording = {
                        if (!hasAudioPermission) requestMissingPermissions()
                        else appController.toggleRecording()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Returning from Settings or another activity should not start cloud
        // uploads while the user is trying to interact with the app.
        appController.refreshRecordings(syncRemote = false)
        appController.syncRecordingState()
        hasAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMissingPermissions() {
        val missing = mutableListOf<String>()
        val audioMissing = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) != PackageManager.PERMISSION_GRANTED
        if (audioMissing) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isEmpty()) {
            hasAudioPermission = true
            return
        }
        val preferences = getSharedPreferences("app_preferences", MODE_PRIVATE)
        val askedBefore = preferences.getBoolean("audio_permission_requested", false)
        if (audioMissing && askedBefore && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            // The user blocked microphone access. Android will not show the dialog again.
            // Open the app settings page so the user can allow it there.
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }
        preferences.edit().putBoolean("audio_permission_requested", true).apply()
        permissionLauncher.launch(missing.toTypedArray())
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
}
