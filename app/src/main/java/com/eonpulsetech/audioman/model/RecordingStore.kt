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
