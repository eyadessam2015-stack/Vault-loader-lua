package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class FileCategory(val label: String) {
    CONFIG("Config"),
    ASSETS("Assets"),
    LUA("Lua"),
    RESOURCE("Resource"),
    GUIDE("Guide"),
    PACKAGE("Package");

    companion object {
        fun fromRaw(raw: String): FileCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: RESOURCE
    }
}

enum class StorageMode(val label: String) {
    CLOUD_INLINE("Encrypted Cloud"),
    EXTERNAL_URL("HTTPS Link");

    companion object {
        fun fromRaw(raw: String): StorageMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXTERNAL_URL
    }
}

enum class VideoCategory(val label: String) {
    SETUP("Setup"),
    LUA("Lua"),
    SECURITY("Security"),
    USAGE("Usage"),
    UPDATE("Update");

    companion object {
        fun fromRaw(raw: String): VideoCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SETUP
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "member",
    val downloadsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VaultFile(
    @DocumentId val id: String = "",
    val title: String = "",
    val fileName: String = "",
    val description: String = "",
    val category: String = FileCategory.CONFIG.name,
    val version: String = "1.0.0",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val storageMode: String = StorageMode.CLOUD_INLINE.name,
    val downloadUrl: String = "",
    val encrypted: Boolean = false,
    val encryptionHint: String = "",
    val downloadCount: Long = 0L,
    val published: Boolean = true,
    val ownerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FilePayload(
    @DocumentId val id: String = "",
    val fileId: String = "",
    val mimeType: String = "application/octet-stream",
    val contentBase64: String = "",
    val encrypted: Boolean = false,
    val ownerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TutorialVideo(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = VideoCategory.SETUP.name,
    val videoUrl: String = "",
    val thumbnailUrl: String = "",
    val durationLabel: String = "02:00",
    val steps: List<String> = emptyList(),
    val viewCount: Long = 0L,
    val published: Boolean = true,
    val ownerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LuaScript(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val version: String = "1.0.0",
    val scriptContent: String = "",
    val encrypted: Boolean = false,
    val encryptionAlgo: String = "NONE",
    val keyHint: String = "",
    val sha256: String = "",
    val copyCount: Long = 0L,
    val published: Boolean = true,
    val ownerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DownloadRecord(
    @DocumentId val id: String = "",
    val itemId: String = "",
    val itemType: String = "FILE",
    val title: String = "",
    val fileName: String = "",
    val sha256: String = "",
    @ServerTimestamp val downloadedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
