package com.eonpulsetech.audioman.controller

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.eonpulsetech.audioman.model.Recording
import com.eonpulsetech.audioman.model.RecordingStore
import com.eonpulsetech.audioman.controller.PlaybackController
import com.eonpulsetech.audioman.controller.PlaybackState
import com.eonpulsetech.audioman.service.RecorderService
import com.eonpulsetech.audioman.service.AudioApi
import com.eonpulsetech.audioman.repository.AudioRepository
import com.eonpulsetech.audioman.storage.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class AppUiState(
    val selection: String = "Home",
    val recordings: List<Recording> = emptyList(),
    val activeRecording: File? = null,
    val permissionStepShown: Boolean = true,
    val loggedIn: Boolean = false,
    val onboardingComplete: Boolean = false,
    val playbackPosition: Int = 0,
    val playbackDuration: Int = 0,
    val playbackSpeed: Float = 1f,
    val isPlaying: Boolean = false,
    val isRecording: Boolean = false,
    val audioSyncMessage: String? = null
)

class AppController(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob())
) {
    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()
    private val session = SessionManager(context)
    private val audioRepository = AudioRepository(AudioApi(session))
    private val audioIds = context.getSharedPreferences("audio_record_ids", Context.MODE_PRIVATE)
    private val uploadsInProgress = mutableSetOf<String>()
    private val recordsByPath = mutableMapOf<String, com.eonpulsetech.audioman.model.AudioRecord>()

    private val playback = PlaybackController(scope) { state ->
        _uiState.update {
            it.copy(
                activeRecording = state.activeFile,
                playbackPosition = state.position,
                playbackDuration = state.duration,
                playbackSpeed = state.speed,
                isPlaying = state.isPlaying
            )
        }
    }

    init {
        refreshRecordings()
    }

    fun toggleRecording() {
        val intent = Intent(context, RecorderService::class.java)
        if (RecorderService.active) {
            intent.action = RecorderService.ACTION_STOP
            context.startService(intent)
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
            intent.action = RecorderService.ACTION_START
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                return
            }
        }
        scope.launch {
            delay(400)
            syncRecordingState()
            refreshRecordings()
        }
    }

    fun syncRecordingState() {
        _uiState.update { it.copy(isRecording = RecorderService.active) }
    }

    fun refreshRecordings() {
        val files = RecordingStore.listRecordings(context)
        _uiState.update { it.copy(recordings = files) }
        if (session.isLoggedIn()) {
            scope.launch(Dispatchers.IO) {
                _uiState.update { it.copy(audioSyncMessage = "Syncing recordings…") }
                var failed = false
                // Upload every local file that has no persisted remote ID. Do not match
                // by title: older recordings often share generic timestamp-based names.
                files.forEach { recording ->
                    val path = recording.file.absolutePath
                    val shouldUpload = synchronized(uploadsInProgress) {
                        if (audioIds.contains(path) || !uploadsInProgress.add(path)) false else true
                    }
                    if (!shouldUpload) return@forEach
                    try {
                        val remote = audioRepository.upload(recording.file, recording.name)
                        audioIds.edit().putInt(path, remote.id).apply()
                        recordsByPath[path] = remote
                    } catch (exception: Exception) {
                        // Keep the local recording. A later refresh retries the upload.
                        failed = true
                        _uiState.update { it.copy(audioSyncMessage = exception.message ?: "Upload failed") }
                    } finally {
                        synchronized(uploadsInProgress) { uploadsInProgress.remove(path) }
                    }
                }
                if (!failed) _uiState.update { it.copy(audioSyncMessage = null) }
            }
        }
    }

    fun onAccessibilitySettings() {
        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun onRecordingSelected(file: File) {
        if (playback.stateSnapshot().activeFile == file) {
            playback.toggle()
        } else {
            playback.play(file)
        }
    }

    fun renameRecording(file: File, newName: String) {
        val oldPath = file.absolutePath
        val remoteId = audioIds.getInt(oldPath, -1)
        scope.launch(Dispatchers.IO) {
            try {
                if (remoteId >= 0 && session.isLoggedIn()) {
                    val remote = audioRepository.update(remoteId, title = newName.trim())
                    recordsByPath[oldPath] = remote
                }
                val renamed = RecordingStore.rename(file, newName) ?: return@launch
                if (playback.stateSnapshot().activeFile == file) playback.stop()
                if (remoteId >= 0) {
                    audioIds.edit().remove(oldPath).putInt(renamed.absolutePath, remoteId).apply()
                    recordsByPath.remove(oldPath)?.let { recordsByPath[renamed.absolutePath] = it.copy(title = newName.trim()) }
                }
                refreshRecordings()
            } catch (_: Exception) {
                // Keep the local file unchanged when its remote rename fails.
            }
        }
    }

    fun deleteRecording(file: File) {
        val path = file.absolutePath
        val remoteId = audioIds.getInt(path, -1)
        scope.launch(Dispatchers.IO) {
            try {
                if (remoteId >= 0 && session.isLoggedIn()) audioRepository.delete(remoteId)
                if (playback.stateSnapshot().activeFile == file) playback.stop()
                RecordingStore.delete(file)
                audioIds.edit().remove(path).apply()
                recordsByPath.remove(path)
                refreshRecordings()
            } catch (_: Exception) {
                // Preserve the local copy if server deletion fails; user can retry.
            }
        }
    }

    fun onPlaybackToggle() {
        playback.toggle()
    }

    fun onPlaybackSpeed(speed: Float) {
        playback.setSpeed(speed)
    }

    fun onPlaybackSeek(position: Int) {
        playback.seekTo(position)
    }

    fun markOnboardingComplete(preferences: SharedPreferences) {
        preferences.edit().putBoolean("onboarding_complete", true).apply()
        _uiState.update { it.copy(onboardingComplete = true) }
    }

    fun markLoggedIn() {
        _uiState.update { it.copy(loggedIn = true) }
    }

    fun setTab(tab: String) {
        _uiState.update { it.copy(selection = tab) }
    }
}
