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
import com.eonpulsetech.audioman.model.AudioRecord
import com.eonpulsetech.audioman.model.AudioAiResult
import com.eonpulsetech.audioman.model.AudioChatMessage
import com.eonpulsetech.audioman.model.ChatConversation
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
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val audioSyncMessage: String? = null,
    val remoteAudioRecords: List<AudioRecord> = emptyList(),
    val aiBusy: Boolean = false,
    val aiMessage: String? = null,
    val aiTranscript: String? = null,
    val aiSummary: String? = null,
    val chatMessages: List<AudioChatMessage> = emptyList(),
    val chatConversations: List<ChatConversation> = emptyList(),
    val activeConversationId: Int? = null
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
    private val syncInProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    private val recordsByPath = mutableMapOf<String, com.eonpulsetech.audioman.model.AudioRecord>()

    private val playback = PlaybackController(scope) { state ->
        _uiState.update { current ->
            val next = current.copy(
                activeRecording = state.activeFile,
                playbackDuration = state.duration,
                playbackSpeed = state.speed,
                isPlaying = state.isPlaying
            )
            if (next == current) current else next
        }
    }

    /** The playback position, updated at most once per second. */
    val playbackPosition: SharedFlow<Int> = playback.positionFlow

    init {
        refreshRecordings(syncRemote = false)
        // Emits the position once a second. The list only needs this slow value.
        playback.startPositionUpdates()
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
            // Only rescan when the folder actually changed. Scanning on every
            // tick and writing a new list made the visible rows rebuild
            // constantly while recording, which felt slow when scrolling.
            val before = RecordingStore.listRecordings(context)
            delay(1000)
            val after = RecordingStore.listRecordings(context)
            if (before.size != after.size || before.map { it.file.absolutePath } != after.map { it.file.absolutePath }) {
                _uiState.update { it.copy(recordings = after) }
            }
        }
    }

    fun syncRecordingState() {
        _uiState.update { it.copy(isRecording = RecorderService.active) }
    }

    fun refreshRecordings(syncRemote: Boolean = true) {
        scope.launch(Dispatchers.IO) {
            if (syncRemote && !syncInProgress.compareAndSet(false, true)) return@launch
            try {
            val files = RecordingStore.listRecordings(context)
            _uiState.update { current ->
                val sameFiles = current.recordings.size == files.size &&
                    current.recordings.indices.all { index ->
                        current.recordings[index].file.absolutePath == files[index].file.absolutePath &&
                            current.recordings[index].sizeKB == files[index].sizeKB
                    }
                if (sameFiles) current else current.copy(recordings = files)
            }
            if (syncRemote && session.isLoggedIn()) {
                _uiState.update { it.copy(audioSyncMessage = "Syncing recordings…") }
                var failed = false
                // Upload every local file that has no persisted remote ID. Do not match
                // by title: older recordings often share generic timestamp-based names.
                // Skip unfinished recordings: the recorder writes the MP4 index only on stop.
                var incompleteCount = 0
                files.forEach { recording ->
                    val path = recording.file.absolutePath
                    if (audioIds.contains(path)) return@forEach
                    if (RecorderService.active) return@forEach
                    if (!RecordingStore.isCompleteRecording(recording.file)) {
                        incompleteCount++
                        return@forEach
                    }
                    val shouldUpload = synchronized(uploadsInProgress) { uploadsInProgress.add(path) }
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
                try {
                    _uiState.update { it.copy(remoteAudioRecords = audioRepository.list()) }
                } catch (exception: Exception) {
                    failed = true
                    _uiState.update { it.copy(audioSyncMessage = exception.message ?: "Could not refresh server recordings") }
                }
                if (!failed) _uiState.update { it.copy(audioSyncMessage = null) }
                if (incompleteCount > 0 && !failed) {
                    _uiState.update {
                        it.copy(
                            audioSyncMessage = if (incompleteCount == 1)
                                "1 recording is incomplete and was not uploaded. Record it again."
                            else
                                "$incompleteCount recordings are incomplete and were not uploaded. Record them again."
                        )
                    }
                }
            }
            } catch (exception: Exception) {
                if (syncRemote) {
                    _uiState.update {
                        it.copy(audioSyncMessage = exception.message ?: "Could not refresh recordings")
                    }
                }
            } finally {
                if (syncRemote) syncInProgress.set(false)
            }
        }
    }

    fun loadRemoteAudioRecords() {
        if (!session.isLoggedIn()) return
        scope.launch(Dispatchers.IO) {
            runCatching { audioRepository.list() }.onSuccess { records ->
                _uiState.update { current ->
                    if (current.remoteAudioRecords == records) current
                    else current.copy(remoteAudioRecords = records)
                }
            }
        }
    }

    fun summarizeAudio(recordId: Int) {
        scope.launch {
            _uiState.update { it.copy(aiBusy = true, aiMessage = "Generating Hindi transcript and summary…", aiTranscript = null, aiSummary = null, chatMessages = emptyList()) }
            try {
                val result = withContext(Dispatchers.IO) { audioRepository.summarize(recordId) }
                _uiState.update {
                    it.copy(
                        aiBusy = false,
                        aiMessage = null,
                        aiTranscript = result.transcript,
                        aiSummary = result.summary,
                        remoteAudioRecords = it.remoteAudioRecords.map { record ->
                            if (record.id == result.audioRecordId) record.copy(
                                transcript = result.transcript,
                                summary = result.summary
                            ) else record
                        }
                    )
                }
                refreshRecordings(syncRemote = false)
            } catch (exception: Exception) {
                _uiState.update { it.copy(aiBusy = false, aiMessage = exception.message ?: "Could not summarize recording") }
            }
        }
    }

    /** Sends a chat message. A null [recordId] means normal chat with no audio. */
    fun chatAboutAudio(recordId: Int?, question: String) {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isEmpty()) return
        val previous = _uiState.value.chatMessages
        val history = previous.takeLast(12)
        val conversationId = _uiState.value.activeConversationId
        val requestedAudioRecordId = recordId
        _uiState.update {
            it.copy(
                aiBusy = true,
                aiMessage = null,
                chatMessages = previous + AudioChatMessage("user", cleanQuestion)
            )
        }
        scope.launch {
            try {
                val answer = withContext(Dispatchers.IO) {
                    if (requestedAudioRecordId == null) {
                        audioRepository.generalChat(cleanQuestion, history, conversationId)
                    } else {
                        audioRepository.chat(requestedAudioRecordId, cleanQuestion, history, conversationId)
                    }
                }
                _uiState.update { it.copy(aiBusy = false, activeConversationId = answer.second, chatMessages = it.chatMessages + AudioChatMessage("assistant", answer.first)) }
                refreshChatConversations()
            } catch (exception: Exception) {
                _uiState.update { it.copy(aiBusy = false, aiMessage = exception.message ?: "AI chat failed") }
            }
        }
    }

    fun resetAiConversation() {
        _uiState.update { it.copy(aiMessage = null, aiTranscript = null, aiSummary = null, chatMessages = emptyList(), activeConversationId = null) }
    }

    fun refreshChatConversations() {
        if (!session.isLoggedIn()) return
        scope.launch(Dispatchers.IO) {
            runCatching { audioRepository.conversations() }.onSuccess { conversations ->
                _uiState.update { it.copy(chatConversations = conversations) }
            }
        }
    }

    fun openChatConversation(id: Int) {
        scope.launch(Dispatchers.IO) {
            runCatching { audioRepository.conversation(id) }.onSuccess { conversation ->
                _uiState.update {
                    it.copy(
                        activeConversationId = conversation.id,
                        chatMessages = conversation.messages,
                        chatConversations = it.chatConversations,
                        aiMessage = null,
                        aiTranscript = null,
                        aiSummary = null
                    )
                }
            }.onFailure { error ->
                _uiState.update { it.copy(aiMessage = error.message ?: "Could not load chat history") }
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
                refreshRecordings(syncRemote = false)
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
                refreshRecordings(syncRemote = false)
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
