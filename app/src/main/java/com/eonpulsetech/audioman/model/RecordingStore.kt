package com.eonpulsetech.audioman.model

import android.content.Context
import java.io.File

object RecordingStore {
    fun recordingDirectory(context: Context): File {
        val dir = File(context.getExternalFilesDir(null), "recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listRecordings(context: Context): List<Recording> {
        val dir = recordingDirectory(context)
        val files = dir.listFiles()
            ?.filter { it.isFile }
            ?.filter { !it.name.startsWith(".") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
        return files.map { Recording.fromFile(it) }
    }

    fun delete(file: File): Boolean {
        return runCatching { file.delete() }.getOrDefault(false)
    }

    /** An MP4/M4A file is usable only after the recorder writes its final "moov" atom. */
    fun isCompleteRecording(file: File): Boolean {
        val name = file.name.lowercase()
        if (!name.endsWith(".m4a") && !name.endsWith(".mp4")) return true
        if (!file.isFile || file.length() <= 0L) return false
        return runCatching {
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                var matched = 0
                val marker = byteArrayOf('m'.code.toByte(), 'o'.code.toByte(), 'o'.code.toByte(), 'v'.code.toByte())
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    for (i in 0 until read) {
                        if (buffer[i] == marker[matched]) {
                            matched++
                            if (matched == marker.size) return@use true
                        } else {
                            matched = if (buffer[i] == marker[0]) 1 else 0
                        }
                    }
                }
                false
            }
        }.getOrDefault(false)
    }

    fun rename(file: File, newName: String): File? {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return null
        val extension = file.extension
        val targetName = if (extension.isNotEmpty()) "$trimmed.$extension" else trimmed
        val target = File(file.parentFile, targetName)
        if (target.exists()) return null
        return if (file.renameTo(target)) target else null
    }
}
