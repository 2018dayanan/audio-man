package com.eonpulsetech.audioman.controller

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackState(
    val position: Int = 0,
    val duration: Int = 0,
    val speed: Float = 1f,
    val isPlaying: Boolean = false,
    val activeFile: File? = null
)

class PlaybackController(
    private val scope: CoroutineScope,
    private val onStateUpdated: (PlaybackState) -> Unit = {}
) {
    private val _state = MutableStateFlow(PlaybackState())

    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun stateSnapshot(): PlaybackState = _state.value

    /**
     * A slow stream of the playback position, at most once per second.
     * Keeping this separate from the shared UI state means the recording
     * list does not recompose while the audio is playing.
     */
    private val _position = MutableStateFlow(0)
    val positionFlow: SharedFlow<Int> = _position.asStateFlow()

    private var lastEmitted = -1

    fun startPositionUpdates() {
        scope.launch {
            while (isActive) {
                delay(1000L)
                val pos = player?.let { current ->
                    runCatching { current.currentPosition }.getOrDefault(-1)
                } ?: -1
                if (pos >= 0 && pos != lastEmitted) {
                    lastEmitted = pos
                    _position.value = pos
                }
            }
        }
    }

    private var player: android.media.MediaPlayer? = null

    fun play(file: File) {
        stop()
        val nextPlayer = android.media.MediaPlayer()
        player = nextPlayer
        try {
            nextPlayer.setDataSource(file.absolutePath)
            nextPlayer.setOnPreparedListener { prepared ->
                if (player !== prepared) {
                    prepared.release()
                    return@setOnPreparedListener
                }
                val duration = prepared.duration
                runCatching {
                    prepared.setPlaybackParams(android.media.PlaybackParams().setSpeed(_state.value.speed))
                }
                _state.update {
                    it.copy(activeFile = file, duration = duration, position = 0, isPlaying = true)
                }
                _position.value = 0
                prepared.start()
            }
            nextPlayer.setOnCompletionListener { completed ->
                if (player === completed) {
                    _state.update { it.copy(isPlaying = false, position = 0, activeFile = null) }
                    completed.release()
                    player = null
                }
            }
            nextPlayer.setOnErrorListener { failedPlayer, _, _ ->
                if (player === failedPlayer) {
                    player = null
                    _state.update { it.copy(isPlaying = false, position = 0, activeFile = null, duration = 0) }
                    failedPlayer.release()
                }
                true
            }
            _state.update { it.copy(activeFile = file, isPlaying = false, position = 0, duration = 0) }
            nextPlayer.prepareAsync()
        } catch (_: Exception) {
            if (player === nextPlayer) player = null
            runCatching { nextPlayer.release() }
            _state.update { it.copy(activeFile = null, isPlaying = false, position = 0, duration = 0) }
        }
    }

    fun toggle() {
        val st = _state.value
        if (st.isPlaying) {
            stop()
        } else if (player != null) {
            // A prepared player is waiting to start. Let its prepared callback do so.
            return
        } else if (st.activeFile != null) {
            play(st.activeFile)
        }
    }

    fun stop() {
        player?.let { current -> runCatching { current.release() } }
        player = null
        _state.update { it.copy(isPlaying = false, position = 0) }
        _position.value = 0
        onStateUpdated(stateSnapshot())
    }

    fun setSpeed(speed: Float) {
        val params = android.media.PlaybackParams().setSpeed(speed)
        player?.let { current -> runCatching { current.setPlaybackParams(params) } }
        _state.update { it.copy(speed = speed) }
        onStateUpdated(stateSnapshot())
    }

    fun seekTo(position: Int) {
        val safePosition = position.coerceIn(0, _state.value.duration)
        player?.let { current -> runCatching { current.seekTo(safePosition) } }
        _state.update { it.copy(position = safePosition) }
        _position.value = safePosition
        onStateUpdated(stateSnapshot())
    }

    init {
        scope.launch {
            _state.collect { state ->
                onStateUpdated(state)
            }
        }
    }
}
