package com.eonpulsetech.audioman.config

object ApiConstants {
    const val BASE_URL = "http://192.168.1.51:8000/api"
    const val REGISTER_PATH = "/auth/register"
    const val LOGIN_PATH = "/auth/login"
    const val AUDIO_PATH = "/users/me/audio"
    const val AI_CHAT_PATH = "/ai/chat"

    const val REGISTER_URL = BASE_URL + REGISTER_PATH
    const val LOGIN_URL = BASE_URL + LOGIN_PATH
    const val AUDIO_URL = BASE_URL + AUDIO_PATH
    const val AI_CHAT_URL = BASE_URL + AI_CHAT_PATH
    const val AI_CONVERSATIONS_URL = BASE_URL + "/ai/conversations"

    const val CONNECT_TIMEOUT_MS = 15000
    const val READ_TIMEOUT_MS = 15000
}
