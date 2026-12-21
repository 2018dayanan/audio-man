package com.eonpulsetech.audioman.service

import com.eonpulsetech.audioman.config.ApiConstants
import com.eonpulsetech.audioman.model.ApiResult
import com.eonpulsetech.audioman.model.AuthToken
import com.eonpulsetech.audioman.model.LoginRequest
import com.eonpulsetech.audioman.model.RegisterRequest
import com.eonpulsetech.audioman.model.User
import com.eonpulsetech.audioman.model.ValidationError
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object ApiClient {

    private const val TAG = "ApiClient"

    suspend fun login(request: LoginRequest): ApiResult<AuthToken> = withContext(Dispatchers.IO) {
        Log.d(TAG, "Login request -> ${ApiConstants.LOGIN_URL} email=${maskEmail(request.email)}")
        val body = JSONObject()
            .put("email", request.email)
            .put("password", request.password)
        when (val response = postJson(ApiConstants.LOGIN_URL, body)) {
            is RawResponse.Failure -> {
                Log.d(TAG, "Login failed: ${response.message}")
                ApiResult.Error(response.message, response.validationErrors)
            }
            is RawResponse.Success -> {
                Log.d(TAG, "Login response code=${response.code} body=${maskToken(response.body)}")
                runCatching {
                    // The server wraps JSON in {"status","message","data"}.
                    val root = JSONObject(response.body)
                    val json = root.optJSONObject("data") ?: root
                    AuthToken(
                        accessToken = json.optString("access_token").trim(),
                        tokenType = json.optString("token_type", "bearer").ifBlank { "bearer" }
                    )
                }.fold(
                    onSuccess = {
                        if (it.accessToken.isBlank()) {
                            Log.d(TAG, "Login parse error: empty access_token")
                            ApiResult.Error("The server did not send a login token.")
                        } else {
                            ApiResult.Success(it)
                        }
                    },
                    onFailure = {
                        Log.d(TAG, "Login parse error: ${it.message}")
                        ApiResult.Error("Unexpected server response.")
                    }
                )
            }
        }
    }

    suspend fun register(request: RegisterRequest): ApiResult<User> = withContext(Dispatchers.IO) {
        Log.d(
            TAG,
            "Register request -> ${ApiConstants.REGISTER_URL} name=${request.name} email=${maskEmail(request.email)} phone=${request.phone}"
        )
        val body = JSONObject()
            .put("name", request.name)
            .put("email", request.email)
            .put("phone", request.phone)
            .put("password", request.password)
        when (val response = postJson(ApiConstants.REGISTER_URL, body)) {
            is RawResponse.Failure -> {
                Log.d(TAG, "Register failed: ${response.message}")
                ApiResult.Error(response.message, response.validationErrors)
            }
            is RawResponse.Success -> {
                Log.d(TAG, "Register response code=${response.code} body=${response.body}")
                runCatching {
                    val root = JSONObject(response.body)
                    parseUser(root.optJSONObject("data") ?: root)
                }.fold(
                    onSuccess = { ApiResult.Success(it) },
                    onFailure = {
                        Log.d(TAG, "Register parse error: ${it.message}")
                        ApiResult.Error("Unexpected server response.")
                    }
                )
            }
        }
    }

    private fun maskToken(body: String): String =
        body.replace(Regex("\"access_token\"\\s*:\\s*\"[^\"]*\""), "\"access_token\":\"***\"")

    private fun maskEmail(email: String): String {
        val at = email.indexOf('@')
        if (at <= 1) return "***"
        return email.take(2) + "***" + email.substring(at)
    }

    private fun parseUser(json: JSONObject) = User(
        id = json.optInt("id"),
        uuid = json.optString("uuid"),
        name = json.optString("name"),
        email = json.optString("email"),
        phone = json.optString("phone"),
        profileImageUrl = json.optString("profile_image_url"),
        role = json.optString("role"),
        createdAt = json.optString("created_at")
    )

    private fun postJson(url: String, body: JSONObject): RawResponse {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = ApiConstants.CONNECT_TIMEOUT_MS
                readTimeout = ApiConstants.READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            Log.d(TAG, "POST $url -> HTTP $code")
            if (code in 200..299) {
                RawResponse.Success(text, code)
            } else {
                Log.d(TAG, "Error body: $text")
                val (message, errors) = parseError(code, text)
                RawResponse.Failure(message, errors)
            }
        } catch (exception: Exception) {
            Log.d(TAG, "POST $url failed: ${exception.javaClass.simpleName}: ${exception.message}")
            RawResponse.Failure("Cannot reach the server. Check the internet connection.", emptyList())
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseError(code: Int, text: String): Pair<String, List<ValidationError>> {
        val json = runCatching { JSONObject(text) }.getOrNull()
            ?: return "Request failed ($code)." to emptyList()
        val detail = json.opt("detail")
        if (detail is JSONArray) {
            val errors = mutableListOf<ValidationError>()
            for (index in 0 until detail.length()) {
                val item = detail.optJSONObject(index) ?: continue
                val locArray = item.optJSONArray("loc")
                val loc = mutableListOf<String>()
                if (locArray != null) {
                    for (i in 0 until locArray.length()) loc.add(locArray.opt(i).toString())
                }
                errors.add(
                    ValidationError(
                        loc = loc,
                        msg = item.optString("msg"),
                        type = item.optString("type"),
                        input = item.opt("input")?.toString()?.takeIf { it != "null" } ?: ""
                    )
                )
            }
            val message = errors.firstOrNull()?.msg?.takeIf { it.isNotBlank() }
                ?: "Please check your details."
            return message to errors
        }
        val message = when (detail) {
            is String -> detail
            else -> json.optString("message", "Request failed ($code).")
        }
        return message to emptyList()
    }

    private sealed class RawResponse {
        data class Success(val body: String, val code: Int) : RawResponse()
        data class Failure(
            val message: String,
            val validationErrors: List<ValidationError>
        ) : RawResponse()
    }
}
