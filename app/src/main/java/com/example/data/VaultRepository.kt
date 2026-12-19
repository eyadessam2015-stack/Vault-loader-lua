package com.example.data

import android.content.Context
import com.example.R
import com.example.core.FormatUtils
import com.example.core.VaultCrypto
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class VaultRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing VaultLoader.")

    fun isCurrentUserTokenAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(FormatUtils.ADMIN_EMAIL, ignoreCase = true)
    }

    suspend fun checkIsAdmin(uid: String): Boolean {
        if (isCurrentUserTokenAdmin()) return true
        return try {
            val snap = db.collection("admins").document(uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureUserProfile(): Result<UserProfile> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (snap.exists()) {
                val profile = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(id = uid, userId = uid, displayName = user.displayName ?: "Member")
                Result.success(profile)
            } else {
                val isAdmin = checkIsAdmin(uid)
                val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: user.email?.substringBefore("@") ?: "Member").take(100)
                val email = (user.email ?: "").take(200)
                val role = if (isAdmin) "admin" else "member"
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "role" to role,
                    "downloadsCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (email.isNotBlank()) payload["email"] = email
                ref.set(payload).await()
                Result.success(
                    UserProfile(
                        id = uid,
                        userId = uid,
                        displayName = displayName,
                        email = email,
                        role = role,
                        downloadsCount = 0L,
                        createdAt = Timestamp.now(),
                        updatedAt = Timestamp.now()
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeVaultFiles(isAdminView: Boolean): Flow<List<VaultFile>> = flow {
        val uid = requireUserId()
        val path = "vault_files"
        val query = if (isAdminView) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("published", true)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(VaultFile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    throw error
                }
        )
    }

    fun observeVideos(isAdminView: Boolean): Flow<List<TutorialVideo>> = flow {
        val uid = requireUserId()
        val path = "videos"
        val query = if (isAdminView) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("published", true)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(TutorialVideo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    throw error
                }
        )
    }

    fun observeLuaScripts(isAdminView: Boolean): Flow<List<LuaScript>> = flow {
        val uid = requireUserId()
        val path = "lua_scripts"
        val query = if (isAdminView) {
            db.collection(path)
        } else {
            db.collection(path).whereEqualTo("published", true)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(LuaScript::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    throw error
                }
        )
    }

    fun observeDownloadHistory(userId: String): Flow<List<DownloadRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User session changed." }
        val path = "users/$userId/downloads"
        emitAll(
            db.collection("users").document(userId).collection("downloads")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DownloadRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.downloadedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(error: Throwable, uid: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }

    // ---------- Admin File Management ----------
    suspend fun uploadVaultFile(
        title: String,
        fileName: String,
        description: String,
        category: FileCategory,
        version: String,
        storageMode: StorageMode,
        externalUrl: String,
        rawBytes: ByteArray?,
        mimeType: String,
        encryptWithPassphrase: String?,
        encryptionHint: String,
        published: Boolean
    ): Result<String> {
        val fileId = "vf_" + UUID.randomUUID().toString().replace("-", "").take(16)
        val path = "vault_files/$fileId"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanFileName = FormatUtils.sanitizeFileName(fileName).take(160)
            val cleanDesc = description.trim().take(600)
            val cleanVersion = version.trim().ifBlank { "1.0.0" }.take(32)
            val cleanHint = encryptionHint.trim().take(160)

            require(cleanTitle.isNotEmpty()) { "Title is required." }
            require(cleanFileName.isNotEmpty()) { "File name is required." }

            val shouldEncrypt = !encryptWithPassphrase.isNullOrBlank()
            val finalBytes: ByteArray?
            val shaHex: String
            val finalSizeBytes: Long
            val cleanUrl: String

            if (storageMode == StorageMode.CLOUD_INLINE) {
                require(rawBytes != null && rawBytes.isNotEmpty()) { "Select a file or enter file contents." }
                finalBytes = if (shouldEncrypt) {
                    VaultCrypto.encryptBytes(rawBytes, encryptWithPassphrase!!)
                } else {
                    rawBytes
                }
                val b64 = VaultCrypto.encodeBase64(finalBytes)
                require(b64.length <= 880_000) {
                    "Encrypted file exceeds cloud inline limit (~620 KB). Use HTTPS Link mode for large files."
                }
                shaHex = VaultCrypto.sha256Hex(rawBytes)
                finalSizeBytes = finalBytes.size.toLong()
                cleanUrl = ""

                val payloadDoc = mapOf(
                    "fileId" to fileId,
                    "mimeType" to mimeType.ifBlank { "application/octet-stream" }.take(120),
                    "contentBase64" to b64,
                    "encrypted" to shouldEncrypt,
                    "ownerId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("file_payloads").document(fileId).set(payloadDoc).await()
            } else {
                cleanUrl = externalUrl.trim().take(1000)
                require(cleanUrl.startsWith("https://")) { "External download URL must start with https://" }
                shaHex = if (rawBytes != null) VaultCrypto.sha256Hex(rawBytes) else ""
                finalSizeBytes = rawBytes?.size?.toLong() ?: 0L
            }

            val meta = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "fileName" to cleanFileName,
                "description" to cleanDesc,
                "category" to category.name,
                "version" to cleanVersion,
                "sizeBytes" to finalSizeBytes,
                "sha256" to shaHex,
                "storageMode" to storageMode.name,
                "encrypted" to shouldEncrypt,
                "downloadCount" to 0L,
                "published" to published,
                "ownerId" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanUrl.isNotEmpty()) meta["downloadUrl"] = cleanUrl
            if (cleanHint.isNotEmpty()) meta["encryptionHint"] = cleanHint

            db.collection("vault_files").document(fileId).set(meta).await()
            Result.success(fileId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleFilePublished(fileId: String, published: Boolean): Result<Unit> = try {
        requireUserId()
        db.collection("vault_files").document(fileId).update(
            mapOf("published" to published, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "vault_files/$fileId")
        Result.failure(e)
    }

    suspend fun deleteVaultFile(fileId: String): Result<Unit> = try {
        requireUserId()
        db.collection("vault_files").document(fileId).delete().await()
        try {
            db.collection("file_payloads").document(fileId).delete().await()
        } catch (_: Exception) {
            // Payload may not exist for EXTERNAL_URL items
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "vault_files/$fileId")
        Result.failure(e)
    }

    suspend fun fetchFilePayload(fileId: String): Result<FilePayload> = try {
        requireUserId()
        val snap = db.collection("file_payloads").document(fileId).get().await()
        val payload = snap.toObject(FilePayload::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: error("File payload not found in cloud vault.")
        Result.success(payload)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "file_payloads/$fileId")
        Result.failure(e)
    }

    suspend fun recordFileDownload(file: VaultFile): Result<Unit> = try {
        val uid = requireUserId()
        val dlId = "dl_" + UUID.randomUUID().toString().replace("-", "").take(16)
        db.collection("vault_files").document(file.id)
            .update("downloadCount", FieldValue.increment(1L))
            .await()

        db.collection("users").document(uid).collection("downloads").document(dlId).set(
            mapOf(
                "itemId" to file.id,
                "itemType" to "FILE",
                "title" to file.title.take(140),
                "fileName" to file.fileName.take(160),
                "sha256" to file.sha256.take(64),
                "downloadedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        try {
            db.collection("users").document(uid).update(
                mapOf(
                    "downloadsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
            // Non-critical stat increment
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "vault_files/${file.id}")
        Result.failure(e)
    }

    // ---------- Admin Video Management ----------
    suspend fun publishVideo(
        title: String,
        description: String,
        category: VideoCategory,
        videoUrl: String,
        thumbnailUrl: String,
        durationLabel: String,
        steps: List<String>,
        published: Boolean
    ): Result<String> {
        val videoId = "vid_" + UUID.randomUUID().toString().replace("-", "").take(16)
        val path = "videos/$videoId"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(140)
            val cleanDesc = description.trim().take(1000)
            val cleanUrl = videoUrl.trim().take(1000)
            val cleanThumb = thumbnailUrl.trim().take(1000)
            val cleanDuration = durationLabel.trim().ifBlank { "02:00" }.take(20)
            val cleanSteps = steps.map { it.trim() }.filter { it.isNotEmpty() }.take(12)

            require(cleanTitle.isNotEmpty()) { "Video title is required." }
            require(cleanUrl.startsWith("https://")) { "Video URL must start with https://" }
            require(cleanThumb.isEmpty() || cleanThumb.startsWith("https://")) {
                "Thumbnail URL must start with https://"
            }

            val meta = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "description" to cleanDesc,
                "category" to category.name,
                "videoUrl" to cleanUrl,
                "durationLabel" to cleanDuration,
                "steps" to cleanSteps,
                "viewCount" to 0L,
                "published" to published,
                "ownerId" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanThumb.isNotEmpty()) meta["thumbnailUrl"] = cleanThumb

            db.collection("videos").document(videoId).set(meta).await()
            Result.success(videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVideo(videoId: String): Result<Unit> = try {
        requireUserId()
        db.collection("videos").document(videoId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "videos/$videoId")
        Result.failure(e)
    }

    suspend fun incrementVideoView(videoId: String): Result<Unit> = try {
        requireUserId()
        db.collection("videos").document(videoId)
            .update("viewCount", FieldValue.increment(1L))
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "videos/$videoId")
        Result.failure(e)
    }

    // ---------- Admin Lua Script Management ----------
    suspend fun publishLuaScript(
        title: String,
        description: String,
        version: String,
        plainLuaCode: String,
        encryptWithPassphrase: String?,
        keyHint: String,
        published: Boolean
    ): Result<String> {
        val scriptId = "lua_" + UUID.randomUUID().toString().replace("-", "").take(16)
        val path = "lua_scripts/$scriptId"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanDesc = description.trim().take(600)
            val cleanVersion = version.trim().ifBlank { "1.0.0" }.take(32)
            val cleanHint = keyHint.trim().take(160)

            require(cleanTitle.isNotEmpty()) { "Script title is required." }
            require(plainLuaCode.isNotBlank()) { "Lua script content cannot be empty." }

            val shouldEncrypt = !encryptWithPassphrase.isNullOrBlank()
            val contentToStore = if (shouldEncrypt) {
                VaultCrypto.encryptTextToEnvelope(plainLuaCode, encryptWithPassphrase!!)
            } else {
                plainLuaCode
            }
            require(contentToStore.length <= 120_000) { "Script content exceeds 120 KB limit." }
            val shaHex = VaultCrypto.sha256Hex(plainLuaCode)

            val meta = mutableMapOf<String, Any>(
                "title" to cleanTitle,
                "description" to cleanDesc,
                "version" to cleanVersion,
                "scriptContent" to contentToStore,
                "encrypted" to shouldEncrypt,
                "encryptionAlgo" to if (shouldEncrypt) "AES-256-GCM" else "NONE",
                "sha256" to shaHex,
                "copyCount" to 0L,
                "published" to published,
                "ownerId" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanHint.isNotEmpty()) meta["keyHint"] = cleanHint

            db.collection("lua_scripts").document(scriptId).set(meta).await()
            Result.success(scriptId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLuaScript(scriptId: String): Result<Unit> = try {
        requireUserId()
        db.collection("lua_scripts").document(scriptId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "lua_scripts/$scriptId")
        Result.failure(e)
    }

    suspend fun recordLuaExport(script: LuaScript): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("lua_scripts").document(script.id)
            .update("copyCount", FieldValue.increment(1L))
            .await()
        val dlId = "dl_" + UUID.randomUUID().toString().replace("-", "").take(16)
        val ext = if (script.encrypted) ".vlua" else ".lua"
        db.collection("users").document(uid).collection("downloads").document(dlId).set(
            mapOf(
                "itemId" to script.id,
                "itemType" to "LUA",
                "title" to script.title.take(140),
                "fileName" to (FormatUtils.sanitizeFileName(script.title) + ext).take(160),
                "sha256" to script.sha256.take(64),
                "downloadedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "lua_scripts/${script.id}")
        Result.failure(e)
    }
}
