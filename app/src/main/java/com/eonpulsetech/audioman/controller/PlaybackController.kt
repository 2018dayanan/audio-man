package com.eonpulsetech.audioman.controller

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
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
    private val _position = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val positionFlow: SharedFlow<Int> = _position.asSharedFlow()

    private var lastEmitted = -1

    fun startPositionUpdates() {
        scope.launch {
            while (isActive) {
                delay(1000L)
                val pos = player?.currentPosition ?: -1
                if (pos >= 0 && pos != lastEmitted) {
                    lastEmitted = pos
                    _position.tryEmit(pos)
                }
            }
        }
    }

    private var player: android.media.MediaPlayer? = null

    fun play(file: File) {
        stop()
        player = android.media.MediaPlayer().apply {
            setDataSource(file.absolutePath)
            prepare()
            setOnCompletionListener {
                _state.update { it.copy(isPlaying = false, position = 0, activeFile = null) }
                onStateUpdated(stateSnapshot())
            }
            _state.update { it.copy(activeFile = file, isPlaying = false) }
            val dur = duration
            _state.update { it.copy(duration = dur) }
            onStateUpdated(stateSnapshot())
            start()
            _state.update { it.copy(isPlaying = true, activeFile = file) }
            onStateUpdated(stateSnapshot())
        }
    }

    fun toggle() {
        val st = _state.value
        if (st.isPlaying) stop() else if (st.activeFile != null) play(st.activeFile) else {}
    }

    fun stop() {
        player?.release()
        player = null
        _state.update { it.copy(isPlaying = false, position = 0) }
        onStateUpdated(stateSnapshot())
    }

    fun setSpeed(speed: Float) {
        val params = android.media.PlaybackParams().setSpeed(speed)
        player?.setPlaybackParams(params)
        _state.update { it.copy(speed = speed) }
        onStateUpdated(stateSnapshot())
    }

    fun seekTo(position: Int) {
        player?.seekTo(position.coerceIn(0, _state.value.duration))
        _state.update { it.copy(position = position) }
        onStateUpdated(stateSnapshot())
    }

    init {
        scope.launch {
            _state.collect { state ->
                onStateUpdated(state)

                if (state.isPlaying) {
                    player?.let { mp ->
                        val pos = mp.currentPosition
                        _state.update { it.copy(position = pos) }
                        onStateUpdated(stateSnapshot())
                    }
                }
            }
        }
    }
}
