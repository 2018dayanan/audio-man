package com.eonpulsetech.audioman.model

import java.io.File

data class Recording(
    val file: File,
    val name: String,
    val sizeKB: Int,
    val remoteId: Int? = null,
    val remoteUrl: String? = null
) {
    companion object {
        fun fromFile(file: File): Recording {
            val name = file.nameWithoutExtension
            val sizeKB = (file.length() / 1024).toInt()
            return Recording(file, name, sizeKB)
        }
    }
}
