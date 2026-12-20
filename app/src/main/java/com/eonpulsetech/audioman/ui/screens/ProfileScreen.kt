package com.eonpulsetech.audioman.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eonpulsetech.audioman.ui.widgets.PermissionButtons

@Composable
fun ProfileScreen(
    onGrantPermissions: () -> Unit,
    hasAudioPermission: Boolean,
    onAccessibilitySettings: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Profile", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Audi Man audio management",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
        Spacer(Modifier.height(24.dp))
        Text("Setup", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        PermissionButtons(
            onGrantPermissions = onGrantPermissions,
            hasAudioPermission = hasAudioPermission,
            onAccessibilitySettings = onAccessibilitySettings
        )
    }
}
