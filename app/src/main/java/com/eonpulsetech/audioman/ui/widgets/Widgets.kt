package com.eonpulsetech.audioman.ui.widgets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eonpulsetech.audioman.controller.PlaybackState

@Composable
fun PermissionButtons(
    onGrantPermissions: () -> Unit,
    hasAudioPermission: Boolean,
    onAccessibilitySettings: () -> Unit
) {
    Text(
        if (hasAudioPermission) "Microphone: allowed" else "Microphone: not allowed",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = onGrantPermissions,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(if (hasAudioPermission) "Permissions granted" else "Grant permissions")
    }
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = onAccessibilitySettings,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Enable floating button")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackControls(
    playbackState: PlaybackState,
    onPlaybackToggle: () -> Unit,
    onPlaybackSpeed: (Float) -> Unit,
    onPlaybackSeek: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 2.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onPlaybackToggle,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        if (playbackState.isPlaying) "\u23F8" else "\u25B6",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (playbackState.isPlaying) "Playing" else "Paused",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        formatTime(playbackState.position) + " / " + formatTime(playbackState.duration),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Slider(
                value = if (playbackState.duration > 0)
                    playbackState.position.toFloat().coerceIn(0f, playbackState.duration.toFloat())
                else 0f,
                onValueChange = { onPlaybackSeek(it.toInt()) },
                valueRange = 0f..playbackState.duration.coerceAtLeast(1).toFloat()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                Text(
                    "Speed",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                        FilterChip(
                            selected = playbackState.speed == speed,
                            onClick = { onPlaybackSpeed(speed) },
                            label = { Text("${speed}x") }
                        )
                    }
                }
            }
        }
    }
}

fun formatTime(milliseconds: Int): String {
    val seconds = (milliseconds / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
