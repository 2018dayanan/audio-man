package com.eonpulsetech.audioman.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eonpulsetech.audioman.model.AudioChatMessage
import com.eonpulsetech.audioman.model.AudioRecord
import com.eonpulsetech.audioman.model.ChatConversation

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioAiScreen(
    records: List<AudioRecord>,
    isBusy: Boolean,
    message: String?,
    transcript: String?,
    summary: String?,
    chatMessages: List<AudioChatMessage>,
    conversations: List<ChatConversation>,
    onRefresh: () -> Unit,
    onRefreshHistory: () -> Unit,
    onOpenConversation: (Int) -> Unit,
    onSummarize: (Int) -> Unit,
    onSendMessage: (Int?, String) -> Unit,
    onReset: () -> Unit
) {
    var attachedRecordId by remember { mutableStateOf<Int?>(null) }
    var question by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val attached = records.firstOrNull { it.id == attachedRecordId }
    val displayedSummary = summary ?: attached?.summary
    val chatListState = rememberLazyListState()

    LaunchedEffect(chatMessages.size, isBusy, attachedRecordId) {
        val extra = if (isBusy) 1 else 0
        val lastIndex = chatMessages.lastIndex + extra
        if (lastIndex >= 0) chatListState.animateScrollToItem(lastIndex)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Surface(shadowElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .size(38.dp)
                        .then(Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("✦", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Audi AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        attached?.title ?: "Your AI agent for recordings",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                if (attached != null) {
                    TextButton(
                        onClick = {
                            attachedRecordId = null
                            onReset()
                        },
                        enabled = !isBusy
                    ) { Text("Detach") }
                }
                IconButton(onClick = onRefresh, enabled = !isBusy) {
                    Text("↻", style = MaterialTheme.typography.titleLarge)
                }
                TextButton(onClick = { showHistory = true; onRefreshHistory() }, enabled = !isBusy) {
                    Text("History")
                }
            }
        }

        // Chat area
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = chatListState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (chatMessages.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("✦", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text("Hi, I'm Audi AI", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Ask me anything, or tap + in the message box to add a recording for context.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (attached == null) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            OutlinedButton(
                                onClick = { showPicker = true },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(20.dp)
                            ) { Text("+ Add a recording") }
                        }
                    }
                } else {
                    displayedSummary?.let { summaryText ->
                        item { AiTextCard(title = "Summary · ${attached.title}", body = summaryText) }
                    }
                    if (isBusy && transcript.isNullOrBlank()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Preparing this recording…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SuggestionChipText("मुख्य बातें क्या हैं?") {
                                if (!isBusy) {
                                    onSendMessage(attached.id, "इस रिकॉर्डिंग की मुख्य बातें क्या हैं?")
                                }
                            }
                            SuggestionChipText("एक छोटा सार दें") {
                                if (!isBusy) {
                                    onSendMessage(attached.id, "इस रिकॉर्डिंग का छोटा सार दें।")
                                }
                            }
                        }
                    }
                }
            }

            itemsIndexed(chatMessages, key = { index, item -> "$index-${item.role}" }) { _, item ->
                ChatBubble(item)
            }

            if (isBusy && chatMessages.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        Text("Thinking…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            message?.let { error ->
                item { Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 6.dp)) }
            }
        }

        // Attached recording chip
        attached?.let { record ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("♫", color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            record.title.ifBlank { "Recording" },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                        IconButton(
                            onClick = {
                                attachedRecordId = null
                                onReset()
                            },
                            enabled = !isBusy,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Text("✕", color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }
        }

        // Agent input box
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 3.dp,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                IconButton(
                    onClick = { showPicker = true },
                    enabled = !isBusy,
                    modifier = Modifier
                        .size(44.dp)
                        .then(Modifier)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (attached != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(
                                "+",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (attached != null) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(if (attached != null) "Ask about this recording…" else "Message Audi AI…") },
                    enabled = !isBusy,
                    maxLines = 5,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent
                    )
                )
                IconButton(
                    enabled = !isBusy && question.isNotBlank(),
                    modifier = Modifier.size(44.dp),
                    onClick = {
                        val clean = question.trim()
                        if (clean.isEmpty()) return@IconButton
                        onSendMessage(attached?.id, clean)
                        question = ""
                    }
                ) {
                    Text(
                        "➤",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (question.isNotBlank() && !isBusy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showPicker) {
        ModalBottomSheet(
            onDismissRequest = { showPicker = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Add a recording", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Choose a recording for Audi AI to use as context.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRefresh, enabled = !isBusy) {
                        Text("↻", style = MaterialTheme.typography.titleLarge)
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (records.isEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("No recordings yet")
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Record audio on the Home tab. The app uploads it to your account. Then refresh here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = onRefresh, enabled = !isBusy) { Text("Refresh recordings") }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(records, key = { _, record -> record.id }) { _, record ->
                            val isSelected = record.id == attachedRecordId
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isBusy) {
                                        attachedRecordId = record.id
                                        showPicker = false
                                        onReset()
                                        if (record.transcript.isNullOrBlank() && record.summary.isNullOrBlank()) {
                                            onSummarize(record.id)
                                        }
                                    },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text("♫", style = MaterialTheme.typography.titleLarge)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(record.title.ifBlank { "Recording" }, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            if (record.summary.isNullOrBlank()) "No summary yet" else "Summary ready",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isSelected) Text("✓", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHistory) {
        ModalBottomSheet(
            onDismissRequest = { showHistory = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text("Chat history", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                if (conversations.isEmpty()) {
                    Text("No saved chats yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(conversations, key = { _, conversation -> conversation.id }) { _, conversation ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable(enabled = !isBusy) {
                                    showHistory = false
                                    attachedRecordId = conversation.audioRecordId
                                    onOpenConversation(conversation.id)
                                },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                    Text(conversation.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                    Text(
                                        conversation.messages.lastOrNull()?.content.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ChatBubble(message: AudioChatMessage) {
    val isUser = message.role == "user"
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
        Card(
            modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.96f),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = if (isUser) 5.dp else 20.dp, bottomStart = if (isUser) 20.dp else 5.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (!isUser) {
                    Text(
                        "Audi AI",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(message.content, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun SuggestionChipText(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 1.dp
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun AiTextCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, maxLines = 6)
        }
    }
}
