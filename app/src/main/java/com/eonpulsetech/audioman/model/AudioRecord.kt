package com.eonpulsetech.audioman.model

data class AudioRecord(
    val id: Int,
    val uuid: String,
    val userId: Int,
    val title: String,
    val description: String?,
    val audioUrl: String,
    val contentType: String,
    val sizeBytes: Long,
    val createdAt: String,
    val updatedAt: String,
    val transcript: String? = null,
    val summary: String? = null
) {
    companion object {
        fun fromJson(json: org.json.JSONObject): AudioRecord = AudioRecord(
            id = json.getInt("id"),
            uuid = json.optString("uuid"),
            userId = json.optInt("user_id"),
            title = json.optString("title"),
            description = json.optString("description").takeUnless { it == "null" || it.isBlank() },
            audioUrl = json.optString("audio_url"),
            contentType = json.optString("content_type", "audio/mp4"),
            sizeBytes = json.optLong("size_bytes"),
            createdAt = json.optString("created_at"),
            updatedAt = json.optString("updated_at"),
            transcript = json.optString("transcript").takeUnless { it == "null" || it.isBlank() },
            summary = json.optString("summary").takeUnless { it == "null" || it.isBlank() }
        )
    }
}

data class AudioChatMessage(val role: String, val content: String)

data class ChatConversation(
    val id: Int,
    val title: String,
    val audioRecordId: Int?,
    val updatedAt: String,
    val messages: List<AudioChatMessage>
) {
    companion object {
        fun fromJson(json: org.json.JSONObject): ChatConversation {
            val messages = json.optJSONArray("messages") ?: org.json.JSONArray()
            return ChatConversation(
                id = json.getInt("id"),
                title = json.optString("title", "Chat"),
                audioRecordId = if (json.isNull("audio_record_id")) null else json.optInt("audio_record_id"),
                updatedAt = json.optString("updated_at"),
                messages = (0 until messages.length()).mapNotNull { index ->
                    messages.optJSONObject(index)?.let {
                        AudioChatMessage(it.optString("role"), it.optString("content"))
                    }
                }
            )
        }
    }
}

data class AudioAiResult(val audioRecordId: Int, val transcript: String, val summary: String)