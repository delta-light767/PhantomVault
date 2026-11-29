package com.phantomvault.vault

import com.phantomvault.encryption.CorruptedFileException
import org.json.JSONObject
import java.io.FileNotFoundException
import java.io.IOException

enum class FileKind(val label: String) {
    PHOTO("Photo"), VIDEO("Video"), AUDIO("Audio"), PDF("PDF"), DOCX("DOCX"), TEXT("Text"), APK("APK"), OTHER("Other")
}

enum class SortMode(val label: String) { NAME("Name"), DATE("Date"), TYPE("Type") }

class VaultException(message: String) : Exception(message)

data class ApkMeta(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val label: String,
    val sha256: String
) {
    fun toJson(): String = JSONObject()
        .put("p", packageName).put("vn", versionName).put("vc", versionCode)
        .put("l", label).put("h", sha256).toString()

    companion object {
        fun fromJson(s: String): ApkMeta {
            val o = JSONObject(s)
            return ApkMeta(o.getString("p"), o.optString("vn"), o.optLong("vc"), o.optString("l"), o.optString("h"))
        }
    }
}

data class VaultFile(
    val id: String,
    val name: String,
    val mime: String,
    val kind: FileKind,
    val size: Long,
    val addedAt: Long,
    val folderId: String?,
    val meta: ApkMeta?,
    val hasIcon: Boolean
)

data class VaultFolder(val id: String, val name: String, val parentId: String?)

fun detectKind(name: String, mime: String): FileKind {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        ext == "apk" || mime == "application/vnd.android.package-archive" -> FileKind.APK
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif") -> FileKind.PHOTO
        mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "3gp", "mov", "avi") -> FileKind.VIDEO
        mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "wav", "ogg", "flac", "opus") -> FileKind.AUDIO
        mime == "application/pdf" || ext == "pdf" -> FileKind.PDF
        mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" || ext == "docx" -> FileKind.DOCX
        mime == "text/plain" || ext in setOf("txt", "md", "log", "csv", "json", "xml") -> FileKind.TEXT
        else -> FileKind.OTHER
    }
}

fun Throwable.userMessage(): String = when (this) {
    is VaultException -> message ?: "The operation failed."
    is CorruptedFileException -> "Encrypted data is corrupted or was modified. ${message ?: ""}".trim()
    is FileNotFoundException -> "The file could not be found. It may have been moved or deleted."
    is SecurityException -> "Permission denied. Please grant access and try again."
    is OutOfMemoryError -> "Not enough memory to open this item."
    is IOException -> "Storage error: ${message ?: "I/O failure"}"
    else -> "Unexpected error (${javaClass.simpleName})."
}
