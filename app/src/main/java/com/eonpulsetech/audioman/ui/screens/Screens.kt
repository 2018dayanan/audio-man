package com.eonpulsetech.audioman.ui.screens

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eonpulsetech.audioman.controller.AuthController
import com.eonpulsetech.audioman.controller.PlaybackState
import com.eonpulsetech.audioman.model.ApiResult
import com.eonpulsetech.audioman.model.Recording
import com.eonpulsetech.audioman.model.AudioRecord
import com.eonpulsetech.audioman.model.AudioChatMessage
import com.eonpulsetech.audioman.storage.SessionManager
import com.eonpulsetech.audioman.ui.widgets.PlaybackControls
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharedFlow
import java.io.File

data class UiState(
    val selectedTab: String = "Home"
)

@Composable
fun AppFlow(
    sharedPreferences: SharedPreferences,
    sessionManager: SessionManager,
    authController: AuthController,
    hasAudioPermission: Boolean,
    permissionsLauncher: () -> Unit,
    onAccessibilitySettings: () -> Unit,
    refreshRecordings: () -> Unit,
    syncRecordings: () -> Unit,
    recordingList: List<Recording>,
    playbackPositionFlow: SharedFlow<Int>,
    onRecordingSelected: (File) -> Unit,
    playbackState: PlaybackState,
    onPlaybackToggle: () -> Unit,
    onPlaybackSpeed: (Float) -> Unit,
    onPlaybackSeek: (Int) -> Unit,
    activeRecording: File?,
    onRenameRecording: (File, String) -> Unit,
    onDeleteRecording: (File) -> Unit,
    onShareRecording: (File) -> Unit,
    isRecording: Boolean,
    audioSyncMessage: String?,
    remoteAudioRecords: List<AudioRecord>,
    aiBusy: Boolean,
    aiMessage: String?,
    aiTranscript: String?,
    aiSummary: String?,
    chatMessages: List<AudioChatMessage>,
    chatConversations: List<com.eonpulsetech.audioman.model.ChatConversation>,
    onLoadRemoteAudioRecords: () -> Unit,
    onSummarizeAudio: (Int) -> Unit,
    onChatAboutAudio: (Int?, String) -> Unit,
    onRefreshChatHistory: () -> Unit,
    onOpenChatConversation: (Int) -> Unit,
    onResetAiConversation: () -> Unit,
    onToggleRecording: () -> Unit
) {
    var onboardingComplete by remember {
        mutableStateOf(sharedPreferences.getBoolean("onboarding_complete", false))
    }
    var loggedIn by remember { mutableStateOf(sessionManager.isLoggedIn()) }
    var profileName by remember { mutableStateOf(sessionManager.getUser()?.name.orEmpty()) }
    var profileEmail by remember { mutableStateOf(sessionManager.getUser()?.email.orEmpty()) }
    var selectedTab by remember { mutableStateOf("Home") }
    // Users with an account start at Login. New users start at Register.
    var hasAccount by remember {
        mutableStateOf(sharedPreferences.getBoolean("has_account", false))
    }
    var showRegister by remember { mutableStateOf(!hasAccount) }

    when {
        !onboardingComplete -> OnboardingScreen(onContinue = {
            sharedPreferences.edit().putBoolean("onboarding_complete", true).apply()
            onboardingComplete = true
        })
        !loggedIn && showRegister -> RegisterScreen(
            onRegister = { name, email, phone, password ->
                val result = authController.register(name, email, phone, password)
                if (result is ApiResult.Success) {
                    profileName = result.data.name
                    profileEmail = result.data.email
                    sharedPreferences.edit().putBoolean("has_account", true).apply()
                    hasAccount = true
                    showRegister = false
                    loggedIn = true
                    syncRecordings()
                }
                result
            },
            onGoToLogin = { showRegister = false }
        )
        !loggedIn -> {
            val savedRememberMe = sharedPreferences.getBoolean("remember_me", false)
            LoginScreen(
                initialEmail = if (savedRememberMe) sharedPreferences.getString("remembered_email", "").orEmpty() else "",
                initialPassword = if (savedRememberMe) sharedPreferences.getString("remembered_password", "").orEmpty() else "",
                initialRememberMe = savedRememberMe,
                onLogin = { email, password, rememberMe ->
                    val result = authController.login(email, password)
                    if (result is ApiResult.Success) {
                        if (rememberMe) {
                            sharedPreferences.edit()
                                .putBoolean("remember_me", true)
                                .putString("remembered_email", email.trim())
                                .putString("remembered_password", password)
                                .apply()
                        } else {
                            sharedPreferences.edit()
                                .putBoolean("remember_me", false)
                                .remove("remembered_email")
                                .remove("remembered_password")
                                .apply()
                        }
                        profileName = result.data.name
                        profileEmail = result.data.email
                        sharedPreferences.edit().putBoolean("has_account", true).apply()
                        hasAccount = true
                        loggedIn = true
                        syncRecordings()
                    }
                    result
                },
                onGoToRegister = { showRegister = true }
            )
        }
        else -> MainTabs(
            selectedTab = selectedTab,
            onTabSelected = { selectedTab = it },
            profileName = profileName,
            profileEmail = profileEmail,
            onLogout = {
                sessionManager.clear()
                selectedTab = "Home"
                // An account exists now, so send the user to Login after logout.
                showRegister = false
                loggedIn = false
            },
            recordings = recordingList,
            playbackPositionFlow = playbackPositionFlow,
            onRefresh = syncRecordings,
            onItemSelected = onRecordingSelected,
            playbackState = playbackState,
            onPlaybackToggle = onPlaybackToggle,
            onPlaybackSpeed = onPlaybackSpeed,
            onPlaybackSeek = onPlaybackSeek,
            activeFile = activeRecording,
            onGrantPermissions = permissionsLauncher,
            hasAudioPermission = hasAudioPermission,
            onAccessibilitySettings = onAccessibilitySettings,
            onRenameRecording = onRenameRecording,
            onDeleteRecording = onDeleteRecording,
            onShareRecording = onShareRecording,
            isRecording = isRecording,
            audioSyncMessage = audioSyncMessage,
            remoteAudioRecords = remoteAudioRecords,
            aiBusy = aiBusy,
            aiMessage = aiMessage,
            aiTranscript = aiTranscript,
            aiSummary = aiSummary,
            chatMessages = chatMessages,
            chatConversations = chatConversations,
            onLoadRemoteAudioRecords = onLoadRemoteAudioRecords,
            onSummarizeAudio = onSummarizeAudio,
            onChatAboutAudio = onChatAboutAudio,
            onRefreshChatHistory = onRefreshChatHistory,
            onOpenChatConversation = onOpenChatConversation,
            onResetAiConversation = onResetAiConversation,
            onToggleRecording = onToggleRecording
        )
    }
}

@Composable
fun OnboardingScreen(onContinue: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(24.dp))
        Column {
            Text("Audi Man", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(16.dp))
            Text("Your recordings, organized", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            Text(
                "Record audio with the floating button, then find and play your recordings whenever you need them."
            )
        }
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text("Get started")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainTabs(
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    profileName: String,
    profileEmail: String,
    onLogout: () -> Unit,
    recordings: List<Recording>,
    playbackPositionFlow: SharedFlow<Int>,
    onRefresh: () -> Unit,
    onItemSelected: (File) -> Unit,
    playbackState: PlaybackState,
    onPlaybackToggle: () -> Unit,
    onPlaybackSpeed: (Float) -> Unit,
    onPlaybackSeek: (Int) -> Unit,
    activeFile: File?,
    onGrantPermissions: () -> Unit,
    hasAudioPermission: Boolean,
    onAccessibilitySettings: () -> Unit,
    onRenameRecording: (File, String) -> Unit,
    onDeleteRecording: (File) -> Unit,
    onShareRecording: (File) -> Unit,
    isRecording: Boolean,
    audioSyncMessage: String?,
    remoteAudioRecords: List<AudioRecord>,
    aiBusy: Boolean,
    aiMessage: String?,
    aiTranscript: String?,
    aiSummary: String?,
    chatMessages: List<AudioChatMessage>,
    chatConversations: List<com.eonpulsetech.audioman.model.ChatConversation>,
    onLoadRemoteAudioRecords: () -> Unit,
    onSummarizeAudio: (Int) -> Unit,
    onChatAboutAudio: (Int?, String) -> Unit,
    onRefreshChatHistory: () -> Unit,
    onOpenChatConversation: (Int) -> Unit,
    onResetAiConversation: () -> Unit,
    onToggleRecording: () -> Unit
) {
    val showRecorder = selectedTab == "Home" || selectedTab == "Recordings"
    LaunchedEffect(selectedTab) {
        if (selectedTab == "AI Chat") onLoadRemoteAudioRecords()
    }
    Scaffold(
        topBar = {
            if (selectedTab == "Home") {
                TopAppBar(
                    title = { Text("Audi Man", fontWeight = FontWeight.SemiBold) },
                    actions = {
                        IconButton(onClick = onToggleRecording) {
                            Text(
                                if (isRecording) "\u23F9" else "\u23FA",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (isRecording)
                                    MaterialTheme.colorScheme.error
                                else
                                    MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isRecording)
                                            MaterialTheme.colorScheme.errorContainer
                                        else
                                            MaterialTheme.colorScheme.primaryContainer
                                    )
                                    .padding(8.dp)
                            )
                        }
                    }
                )
            }
        },
        floatingActionButton = {
            if (showRecorder) {
                FloatingActionButton(
                    onClick = onToggleRecording,
                    containerColor = if (isRecording)
                        MaterialTheme.colorScheme.error
                    else
                        MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (isRecording)
                        MaterialTheme.colorScheme.onError
                    else
                        MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Text(
                        if (isRecording) "\u23F9" else "\u23FA",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar {
                listOf("Home", "Recordings", "AI Chat", "Profile").forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { onTabSelected(tab) },
                        icon = {
                            Text(
                                when (tab) {
                                    "Home" -> "\u2302"
                                    "Recordings" -> "\u266B"
                                    "AI Chat" -> "AI"
                                    else -> "\u25CF"
                                }
                            )
                        },
                        label = { Text(tab) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            when (selectedTab) {
                "Home", "Recordings" -> RecorderScreen(
                    recordings = recordings,
                    playbackPositionFlow = playbackPositionFlow,
                    onRefresh = onRefresh,
                    onItemSelected = onItemSelected,
                    playbackState = playbackState,
                    onPlaybackToggle = onPlaybackToggle,
                    onPlaybackSpeed = onPlaybackSpeed,
                    onPlaybackSeek = onPlaybackSeek,
                    activeFile = activeFile,
                    onRenameRecording = onRenameRecording,
                    onDeleteRecording = onDeleteRecording,
                    onShareRecording = onShareRecording,
                    audioSyncMessage = audioSyncMessage
                )
                "AI Chat" -> AudioAiScreen(
                    records = remoteAudioRecords,
                    isBusy = aiBusy,
                    message = aiMessage,
                    transcript = aiTranscript,
                    summary = aiSummary,
                    chatMessages = chatMessages,
                    conversations = chatConversations,
                    onRefresh = onRefresh,
                    onRefreshHistory = onRefreshChatHistory,
                    onOpenConversation = onOpenChatConversation,
                    onSummarize = onSummarizeAudio,
                    onSendMessage = onChatAboutAudio,
                    onReset = onResetAiConversation
                )
                else -> ProfileScreen(
                    onGrantPermissions = onGrantPermissions,
                    hasAudioPermission = hasAudioPermission,
                    onAccessibilitySettings = onAccessibilitySettings,
                    profileName = profileName,
                    profileEmail = profileEmail,
                    onLogout = onLogout
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecorderScreen(
    recordings: List<Recording>,
    playbackPositionFlow: SharedFlow<Int>,
    onRefresh: () -> Unit,
    onItemSelected: (File) -> Unit,
    playbackState: PlaybackState,
    onPlaybackToggle: () -> Unit,
    onPlaybackSpeed: (Float) -> Unit,
    onPlaybackSeek: (Int) -> Unit,
    activeFile: File?,
    onRenameRecording: (File, String) -> Unit,
    onDeleteRecording: (File) -> Unit,
    onShareRecording: (File) -> Unit,
    audioSyncMessage: String?
) {
    val playbackPosition by playbackPositionFlow.collectAsState(initial = playbackState.position)
    val currentPlaybackState = playbackState.copy(position = playbackPosition)
    var isRefreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            scope.launch {
                onRefresh()
                delay(350)
                isRefreshing = false
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = rememberLazyListState(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "My recordings",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "${recordings.size} recording(s)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                        audioSyncMessage?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (recordings.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "\u266B",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    "No recordings yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Record with the floating button, then pull down to refresh.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(
                    recordings,
                    key = { it.file.absolutePath },
                    contentType = { "recording" }
                ) { recording ->
                    val isActive = activeFile == recording.file
                    RecordingCard(
                        recording = recording,
                        isActive = isActive,
                        onClick = { onItemSelected(recording.file) },
                        playbackState = currentPlaybackState,
                        onPlaybackToggle = onPlaybackToggle,
                        onPlaybackSpeed = onPlaybackSpeed,
                        onPlaybackSeek = onPlaybackSeek,
                        onRename = onRenameRecording,
                        onDelete = onDeleteRecording,
                        onShare = onShareRecording
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordingCard(
    recording: Recording,
    isActive: Boolean,
    onClick: () -> Unit,
    playbackState: PlaybackState,
    onPlaybackToggle: () -> Unit,
    onPlaybackSpeed: (Float) -> Unit,
    onPlaybackSeek: (Int) -> Unit,
    onRename: (File, String) -> Unit,
    onDelete: (File) -> Unit,
    onShare: (File) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var newName by remember(recording.file) { mutableStateOf(recording.name) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive)
                MaterialTheme.colorScheme.primaryContainer
            else
                MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "\u266B",
                        color = if (isActive)
                            MaterialTheme.colorScheme.onPrimary
                        else
                            MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        recording.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${recording.sizeKB} KB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Text(
                            "\u22EE",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            onClick = {
                                showMenu = false
                                newName = recording.name
                                showRenameDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Share") },
                            onClick = {
                                showMenu = false
                                onShare(recording.file)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete") },
                            onClick = {
                                showMenu = false
                                showDeleteDialog = true
                            }
                        )
                    }
                }
            }

            if (isActive) {
                PlaybackControls(
                    playbackState = playbackState,
                    onPlaybackToggle = onPlaybackToggle,
                    onPlaybackSpeed = onPlaybackSpeed,
                    onPlaybackSeek = onPlaybackSeek
                )
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename recording") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("File name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRenameDialog = false
                        if (newName.isNotBlank() && newName.trim() != recording.name) {
                            onRename(recording.file, newName)
                        }
                    }
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete recording") },
            text = { Text("Delete \"${recording.name}\"? This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete(recording.file)
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
