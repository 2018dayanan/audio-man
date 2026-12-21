package com.eonpulsetech.audioman.repository

import com.eonpulsetech.audioman.model.AudioRecord
import com.eonpulsetech.audioman.model.AudioAiResult
import com.eonpulsetech.audioman.model.AudioChatMessage
import com.eonpulsetech.audioman.model.ChatConversation
import com.eonpulsetech.audioman.service.AudioApi
import java.io.File

/** Keeps API operations separate from UI state and local file handling. */
class AudioRepository(private val api: AudioApi) {
    fun list(): List<AudioRecord> = api.list()
    fun get(id: Int): AudioRecord = api.get(id)
    fun upload(file: File, title: String, description: String? = null): AudioRecord =
        api.create(file, title, description)
    fun update(id: Int, title: String? = null, description: String? = null, file: File? = null): AudioRecord =
        api.update(id, title, description, file)
    fun delete(id: Int) = api.delete(id)
    fun summarize(id: Int): AudioAiResult = api.summarize(id)
    fun chat(id: Int, question: String, history: List<AudioChatMessage>, conversationId: Int?) = api.chat(id, question, history, conversationId)
    fun generalChat(question: String, history: List<AudioChatMessage>, conversationId: Int?) = api.generalChat(question, history, conversationId)
    fun conversations(): List<ChatConversation> = api.conversations()
    fun conversation(id: Int): ChatConversation = api.conversation(id)
}