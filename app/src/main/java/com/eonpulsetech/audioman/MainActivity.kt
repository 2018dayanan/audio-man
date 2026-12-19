package com.eonpulsetech.audioman

import android.Manifest
import android.content.Intent
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.eonpulsetech.audioman.ui.theme.MyApplicationTheme
import java.io.File

class MainActivity : ComponentActivity() {
    private var player: MediaPlayer? = null
    private var activeFile by mutableStateOf<File?>(null)
    private var isPlaying by mutableStateOf(false)
    private var playbackPosition by mutableStateOf(0)
    private var playbackDuration by mutableStateOf(0)
    private var playbackSpeed by mutableStateOf(1f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MyApplicationTheme { RecorderScreen() } }
    }

    @Composable
    private fun RecorderScreen() {
        val context = LocalContext.current
        var recordings by remember { mutableStateOf(loadRecordings()) }
        LaunchedEffect(isPlaying, activeFile) {
            while (isPlaying && player != null) {
                player?.let { playbackPosition = runCatching { it.currentPosition }.getOrDefault(playbackPosition) }
                delay(250)
            }
        }
        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { }

        Scaffold { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                Button(onClick = {
                    val permissions = buildList {
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    permissionLauncher.launch(permissions.toTypedArray())
                }, modifier = Modifier.fillMaxWidth()) { Text("1. Grant permissions") }
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }, modifier = Modifier.fillMaxWidth()) { Text("2. Enable floating button (Accessibility)") }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { recordings = loadRecordings() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Refresh list")
                }
                Spacer(Modifier.height(16.dp))
                Text("My recordings", style = MaterialTheme.typography.titleMedium)
                if (recordings.isEmpty()) {
                    Text("No recordings yet", modifier = Modifier.padding(vertical = 16.dp))
                } else {
                    LazyColumn {
                        items(recordings, key = { it.absolutePath }) { file ->
                            ListItem(
                                headlineContent = { Text(file.name) },
                                supportingContent = { Text("${file.length() / 1024} KB") },
                                modifier = Modifier.clickable {
                                    if (activeFile == file && player != null) togglePlayback()
                                    else play(file)
                                }
                            )
                            if (activeFile == file) PlaybackControls()
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PlaybackControls() {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { togglePlayback() }) { Text(if (isPlaying) "Pause" else "Play") }
                Text("${formatTime(playbackPosition)} / ${formatTime(playbackDuration)}")
            }
            Slider(
                value = if (playbackDuration > 0) playbackPosition.toFloat().coerceIn(0f, playbackDuration.toFloat()) else 0f,
                onValueChange = { playbackPosition = it.toInt() },
                onValueChangeFinished = { runCatching { player?.seekTo(playbackPosition) } },
                valueRange = 0f..playbackDuration.coerceAtLeast(1).toFloat()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Speed:")
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                    TextButton(onClick = { applyPlaybackSpeed(speed) }) {
                        Text(if (playbackSpeed == speed) "${speed}× ✓" else "${speed}×")
                    }
                }
            }
        }
    }

    private fun togglePlayback() {
        val current = player ?: return
        runCatching {
            if (current.isPlaying) {
                current.pause()
                isPlaying = false
            } else {
                current.start()
                isPlaying = true
            }
        }
    }

    private fun applyPlaybackSpeed(speed: Float) {
        playbackSpeed = speed
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { player?.playbackParams = PlaybackParams().setSpeed(speed) }
        }
    }

    private fun formatTime(milliseconds: Int): String {
        val seconds = (milliseconds / 1000).coerceAtLeast(0)
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    override fun onResume() {
        super.onResume()
        // The screen's Refresh button also reloads the list after returning from Accessibility settings.
    }

    private fun loadRecordings(): List<File> =
        File(getExternalFilesDir(null), "recordings")
            .listFiles { file -> file.isFile && file.extension.equals("m4a", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    private fun play(file: File) {
        runCatching {
            player?.release()
            isPlaying = false
            activeFile = file
            playbackPosition = 0
            playbackSpeed = 1f
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                playbackDuration = duration
                setOnCompletionListener { completedPlayer ->
                    this@MainActivity.isPlaying = false
                    playbackPosition = playbackDuration
                    completedPlayer.seekTo(0)
                }
                start()
            }
            isPlaying = true
        }.onFailure {
            player?.release()
            player = null
            activeFile = null
            isPlaying = false
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        isPlaying = false
        super.onDestroy()
    }
}