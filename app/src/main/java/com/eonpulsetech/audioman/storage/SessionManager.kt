package com.eonpulsetech.audioman.storage

import android.content.Context
import com.eonpulsetech.audioman.model.User
import org.json.JSONObject

/**
 * Saves the login session on the device with Android SharedPreferences.
 * This is the Android version of Flutter's shared_preferences plugin.
 */
class SessionManager(context: Context) {
    private val preferences = context.getSharedPreferences("audioman_session", Context.MODE_PRIVATE)

    fun saveToken(accessToken: String, tokenType: String) {
        preferences.edit()
            .putString(KEY_TOKEN, accessToken.trim())
            .putString(KEY_TOKEN_TYPE, tokenType.trim().ifBlank { "bearer" })
            .apply()
    }

    fun getToken(): String? = preferences.getString(KEY_TOKEN, null)?.trim()?.takeIf { it.isNotBlank() }

    fun getTokenType(): String = preferences.getString(KEY_TOKEN_TYPE, "bearer")?.trim()?.ifBlank { "bearer" } ?: "bearer"

    fun getAuthHeader(): String? = getToken()?.let { "${getTokenType()} $it" }

    fun isLoggedIn(): Boolean = !getToken().isNullOrBlank()

    fun saveUser(user: User) {
        val json = JSONObject()
            .put("id", user.id)
            .put("uuid", user.uuid)
            .put("name", user.name)
            .put("email", user.email)
            .put("phone", user.phone)
            .put("profile_image_url", user.profileImageUrl)
            .put("role", user.role)
            .put("created_at", user.createdAt)
        preferences.edit().putString(KEY_USER, json.toString()).apply()
    }

    fun getUser(): User? {
        val raw = preferences.getString(KEY_USER, null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            User(
                id = json.optInt("id"),
                uuid = json.optString("uuid"),
                name = json.optString("name"),
                email = json.optString("email"),
                phone = json.optString("phone"),
                profileImageUrl = json.optString("profile_image_url"),
                role = json.optString("role"),
                createdAt = json.optString("created_at")
            )
        }.getOrNull()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    companion object {
        private const val KEY_TOKEN = "access_token"
        private const val KEY_TOKEN_TYPE = "token_type"
        private const val KEY_USER = "user"
    }
}
