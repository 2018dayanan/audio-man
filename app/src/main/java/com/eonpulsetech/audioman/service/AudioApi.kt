package com.eonpulsetech.audioman.service

import com.eonpulsetech.audioman.config.ApiConstants
import com.eonpulsetech.audioman.model.AudioRecord
import com.eonpulsetech.audioman.model.AudioAiResult
import com.eonpulsetech.audioman.model.AudioChatMessage
import com.eonpulsetech.audioman.model.ChatConversation
import com.eonpulsetech.audioman.storage.SessionManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** HTTP adapter for the authenticated /users/me/audio CRUD endpoints. */
class AudioApi(private val session: SessionManager) {
    fun list(): List<AudioRecord> = requestList(ApiConstants.AUDIO_URL).let { array ->
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let(AudioRecord::fromJson)
        }
    }

    fun get(id: Int): AudioRecord = AudioRecord.fromJson(
        unwrap(request("GET", "${ApiConstants.AUDIO_URL}/$id")) as JSONObject
    )

    fun create(file: File, title: String, description: String? = null): AudioRecord =
        AudioRecord.fromJson(unwrap(upload("POST", ApiConstants.AUDIO_URL, file, title, description)) as JSONObject)

    fun update(id: Int, title: String? = null, description: String? = null, file: File? = null): AudioRecord =
        AudioRecord.fromJson(unwrap(upload("PATCH", "${ApiConstants.AUDIO_URL}/$id", file, title, description)) as JSONObject)

    fun delete(id: Int) {
        request("DELETE", "${ApiConstants.AUDIO_URL}/$id")
    }

    fun summarize(id: Int): AudioAiResult {
        val data = unwrap(request("POST", "${ApiConstants.AUDIO_URL}/$id/summarize")) as JSONObject
        return AudioAiResult(
            audioRecordId = data.optInt("audio_record_id", id),
            transcript = data.optString("transcript"),
            summary = data.optString("summary")
        )
    }

    fun chat(id: Int, question: String, history: List<AudioChatMessage>, conversationId: Int?): Pair<String, Int> =
        askAi("${ApiConstants.AUDIO_URL}/$id/chat", question, history, conversationId)

    /** Normal text chat, with no audio attached. */
    fun generalChat(question: String, history: List<AudioChatMessage>, conversationId: Int?): Pair<String, Int> =
        askAi(ApiConstants.AI_CHAT_URL, question, history, conversationId)

    fun conversations(): List<ChatConversation> = requestList(ApiConstants.AI_CONVERSATIONS_URL).let { array ->
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let(ChatConversation::fromJson)
        }
    }

    fun conversation(id: Int): ChatConversation = ChatConversation.fromJson(
        unwrap(request("GET", "${ApiConstants.AI_CONVERSATIONS_URL}/$id")) as JSONObject
    )

    private fun askAi(endpoint: String, question: String, history: List<AudioChatMessage>, conversationId: Int? = null): Pair<String, Int> {
        val historyJson = JSONArray()
        history.takeLast(12).forEach { message ->
            historyJson.put(JSONObject().put("role", message.role).put("content", message.content))
        }
        val body = JSONObject().put("question", question).put("history", historyJson)
        conversationId?.let { body.put("conversation_id", it) }
        val data = unwrap(postJson(endpoint, body)) as JSONObject
        val answer = data.optString("answer").takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("The AI returned an empty answer")
        return answer to data.optInt("conversation_id", conversationId ?: -1)
    }

    private fun postJson(endpoint: String, body: JSONObject): JSONObject {
        val connection = open("POST", endpoint).apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            return readJson(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun request(method: String, endpoint: String): JSONObject {
        val connection = open(method, endpoint)
        try {
            return readJson(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun upload(method: String, endpoint: String, file: File?, title: String?, description: String?): JSONObject {
        val boundary = "AudiMan-${System.currentTimeMillis()}"
        val connection = open(method, endpoint).apply {
            doOutput = true
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            DataOutputStream(connection.outputStream).use { output ->
                if (title != null) writeField(output, boundary, "title", title)
                if (description != null) writeField(output, boundary, "description", description)
                if (file != null) {
                    output.writeBytes("--$boundary\r\n")
                    output.writeBytes("Content-Disposition: form-data; name=\"audio_file\"; filename=\"${file.name}\"\r\n")
                    output.writeBytes("Content-Type: audio/mp4\r\n\r\n")
                    file.inputStream().use { input -> input.copyTo(output) }
                    output.writeBytes("\r\n")
                }
                output.writeBytes("--$boundary--\r\n")
                output.flush()
            }
            return readJson(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun writeField(output: DataOutputStream, boundary: String, name: String, value: String) {
        output.writeBytes("--$boundary\r\n")
        output.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
        output.write(value.toByteArray(Charsets.UTF_8))
        output.writeBytes("\r\n")
    }

    private fun open(method: String, endpoint: String): HttpURLConnection =
        (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = ApiConstants.CONNECT_TIMEOUT_MS
            readTimeout = maxOf(ApiConstants.READ_TIMEOUT_MS, 120_000)
            setRequestProperty("Accept", "application/json")
            session.getAuthHeader()?.let { setRequestProperty("Authorization", it) }
        }

    private fun requestList(endpoint: String): JSONArray {
        val connection = open("GET", endpoint)
        try {
            val text = readText(connection)
            val trimmed = text.trim()
            if (trimmed.startsWith("[")) return JSONArray(trimmed)
            if (trimmed.startsWith("{")) {
                val json = JSONObject(trimmed)
                for (key in listOf("data", "items", "results", "audios", "records")) {
                    json.optJSONArray(key)?.let { return it }
                }
                val data = json.optJSONObject("data")
                if (data != null) {
                    for (key in listOf("items", "results", "audios", "records")) {
                        data.optJSONArray(key)?.let { return it }
                    }
                }
                return JSONArray()
            }
            throw IllegalStateException("Audio request returned an unexpected response")
        } finally {
            connection.disconnect()
        }
    }

    private fun readText(connection: HttpURLConnection): String {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val json = runCatching { JSONObject(text) }.getOrNull()
            val detail = json?.opt("detail")
            val message = if (detail is String) detail else json?.optString("message", "Audio request failed ($code)") ?: "Audio request failed ($code)"
            throw IllegalStateException(message)
        }
        return text
    }

    private fun readJson(connection: HttpURLConnection): JSONObject {
        val text = readText(connection)
        return runCatching { JSONObject(text) }.getOrElse { JSONObject().put("detail", text) }
    }

    private fun unwrap(json: JSONObject): Any =
        if (json.has("data")) json.get("data") else json
}