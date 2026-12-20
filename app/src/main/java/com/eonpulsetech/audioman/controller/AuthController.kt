package com.eonpulsetech.audioman.controller

import android.util.Log
import com.eonpulsetech.audioman.model.ApiResult
import com.eonpulsetech.audioman.model.LoginRequest
import com.eonpulsetech.audioman.model.RegisterRequest
import com.eonpulsetech.audioman.model.User
import com.eonpulsetech.audioman.service.ApiClient
import com.eonpulsetech.audioman.storage.SessionManager

class AuthController(private val session: SessionManager) {

    private val tag = "AuthController"

    suspend fun login(email: String, password: String): ApiResult<User> {
        val request = LoginRequest(email = email.trim(), password = password)
        Log.d(tag, "login() start email=${request.email}")
        return when (val result = ApiClient.login(request)) {
            is ApiResult.Error -> {
                Log.d(tag, "login() error: ${result.errorMessage()}")
                result
            }
            is ApiResult.Success -> {
                session.saveToken(result.data.accessToken, result.data.tokenType)
                val saved = session.getUser()
                val user = if (saved != null && saved.email.equals(request.email, ignoreCase = true)) {
                    saved
                } else {
                    User(
                        name = nameFromEmail(request.email),
                        email = request.email
                    )
                }
                session.saveUser(user)
                Log.d(tag, "login() success name=${user.name} email=${user.email}")
                ApiResult.Success(user)
            }
        }
    }

    suspend fun register(
        name: String,
        email: String,
        phone: String,
        password: String
    ): ApiResult<User> {
        val request = RegisterRequest(
            name = name.trim(),
            email = email.trim(),
            phone = phone.trim(),
            password = password
        )
        Log.d(tag, "register() start email=${request.email} phone=${request.phone}")
        return when (val result = ApiClient.register(request)) {
            is ApiResult.Error -> {
                Log.d(tag, "register() error: ${result.errorMessage()}")
                result
            }
            is ApiResult.Success -> {
                Log.d(tag, "register() success id=${result.data.id} email=${result.data.email}")
                session.saveUser(result.data)
                // The register response has no token. Log in to get the access token.
                when (val loginResult = ApiClient.login(LoginRequest(request.email, request.password))) {
                    is ApiResult.Error -> {
                        Log.d(tag, "register() auto-login error: ${loginResult.errorMessage()}")
                        loginResult
                    }
                    is ApiResult.Success -> {
                        session.saveToken(loginResult.data.accessToken, loginResult.data.tokenType)
                        Log.d(tag, "register() auto-login success")
                        ApiResult.Success(result.data)
                    }
                }
            }
        }
    }

    private fun nameFromEmail(email: String): String {
        val prefix = email.substringBefore("@").trim()
        return prefix.ifBlank { "Audi Man user" }
    }
}
