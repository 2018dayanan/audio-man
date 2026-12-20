package com.eonpulsetech.audioman.model

data class LoginRequest(
    val email: String,
    val password: String
)

data class RegisterRequest(
    val name: String,
    val email: String,
    val phone: String,
    val password: String
)

data class AuthToken(
    val accessToken: String,
    val tokenType: String
)

data class User(
    val id: Int = 0,
    val uuid: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val profileImageUrl: String = "",
    val role: String = "",
    val createdAt: String = ""
)

data class ValidationError(
    val loc: List<String> = emptyList(),
    val msg: String = "",
    val type: String = "",
    val input: String = ""
)

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val message: String,
        val validationErrors: List<ValidationError> = emptyList()
    ) : ApiResult<Nothing>()

    fun errorMessage(): String = when (this) {
        is Success -> ""
        is Error -> {
            val details = validationErrors.map { it.msg }.filter { it.isNotBlank() }
            if (details.isNotEmpty()) details.joinToString("\n") else message
        }
    }
}
