package com.eonpulsetech.audioman.controller

import android.content.Context
import android.content.SharedPreferences
import com.eonpulsetech.audioman.model.Recording
import com.eonpulsetech.audioman.model.RecordingStore
import com.eonpulsetech.audioman.controller.PlaybackController
import com.eonpulsetech.audioman.controller.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    val isPlaying: Boolean = false
)

class AppController(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob())
) {
    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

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

    fun refreshRecordings() {
        _uiState.update { it.copy(recordings = RecordingStore.listRecordings(context)) }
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
        if (RecordingStore.rename(file, newName) == null) return
        if (playback.stateSnapshot().activeFile == file) {
            playback.stop()
        }
        refreshRecordings()
    }

    fun deleteRecording(file: File) {
        if (playback.stateSnapshot().activeFile == file) {
            playback.stop()
        }
        RecordingStore.delete(file)
        refreshRecordings()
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
