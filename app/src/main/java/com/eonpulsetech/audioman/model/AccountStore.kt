package com.eonpulsetech.audioman.model

import android.content.SharedPreferences

object AccountStore {
    private fun nameKey(email: String) = "account_name_$email"
    private fun passwordKey(email: String) = "account_password_$email"

    fun register(
        preferences: SharedPreferences,
        name: String,
        email: String,
        password: String
    ): Boolean {
        val key = email.trim().lowercase()
        if (preferences.contains(passwordKey(key))) return false
        preferences.edit()
            .putString(nameKey(key), name.trim())
            .putString(passwordKey(key), password)
            .apply()
        return true
    }

    fun login(preferences: SharedPreferences, email: String, password: String): String? {
        val key = email.trim().lowercase()
        val savedPassword = preferences.getString(passwordKey(key), null) ?: return null
        if (savedPassword != password) return null
        return preferences.getString(nameKey(key), "").orEmpty()
    }
}
