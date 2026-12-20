package com.eonpulsetech.audioman.service

import com.eonpulsetech.audioman.config.ApiConstants
import com.eonpulsetech.audioman.model.AudioRecord
import com.eonpulsetech.audioman.storage.SessionManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** HTTP adapter for the authenticated /users/me/audio CRUD endpoints. */
class AudioApi(private val session: SessionManager) {
    fun list(): List<AudioRecord> = request("GET", ApiConstants.AUDIO_URL).let { json ->
        val data = unwrap(json)
        val array = data as? JSONArray ?: JSONArray()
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

    private fun readJson(connection: HttpURLConnection): JSONObject {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        val json = runCatching { JSONObject(text) }.getOrElse { JSONObject().put("detail", text) }
        if (code !in 200..299) {
            val detail = json.opt("detail")
            val message = if (detail is String) detail else json.optString("message", "Audio request failed ($code)")
            throw IllegalStateException(message)
        }
        return json
    }

    private fun unwrap(json: JSONObject): Any =
        if (json.has("data")) json.get("data") else json
}