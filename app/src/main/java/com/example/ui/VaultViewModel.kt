package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.VaultCrypto
import com.example.data.DownloadRecord
import com.example.data.FileCategory
import com.example.data.LuaScript
import com.example.data.StorageMode
import com.example.data.TutorialVideo
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VaultFile
import com.example.data.VaultRepository
import com.example.data.VideoCategory
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface VaultEvent {
    data class Toast(val message: String, val isError: Boolean = false) : VaultEvent
    data class Sound(val kind: SoundKind) : VaultEvent
    data class SaveFileReady(val fileName: String, val bytes: ByteArray, val mimeType: String) : VaultEvent
}

enum class SoundKind { TAP, DOWNLOAD_OK, UPLOAD_OK, ENCRYPT, ERROR }

@OptIn(ExperimentalCoroutinesApi::class)
class VaultViewModel(
    private val repository: VaultRepository,
    val currentUserId: String
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(repository.isCurrentUserTokenAdmin())
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _profile = MutableStateFlow<UserProfile?>(null)
    val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<VaultEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val adminFlag = repository.checkIsAdmin(currentUserId)
            _isAdmin.value = adminFlag
            repository.ensureUserProfile()
                .onSuccess { _profile.value = it }
                .onFailure { Log.w(TAG, "Profile init warning: ${it.message}") }
        }
    }

    val vaultFiles: StateFlow<UiState<List<VaultFile>>> = _isAdmin
        .flatMapLatest { adminView ->
            repository.observeVaultFiles(adminView)
                .map<List<VaultFile>, UiState<List<VaultFile>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreOrRethrow(error)
                    Log.w(TAG, "observeVaultFiles error", root)
                    emit(UiState.Error(root.message ?: "Failed to load vault files."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val videos: StateFlow<UiState<List<TutorialVideo>>> = _isAdmin
        .flatMapLatest { adminView ->
            repository.observeVideos(adminView)
                .map<List<TutorialVideo>, UiState<List<TutorialVideo>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreOrRethrow(error)
                    Log.w(TAG, "observeVideos error", root)
                    emit(UiState.Error(root.message ?: "Failed to load tutorials."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val luaScripts: StateFlow<UiState<List<LuaScript>>> = _isAdmin
        .flatMapLatest { adminView ->
            repository.observeLuaScripts(adminView)
                .map<List<LuaScript>, UiState<List<LuaScript>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreOrRethrow(error)
                    Log.w(TAG, "observeLuaScripts error", root)
                    emit(UiState.Error(root.message ?: "Failed to load Lua scripts."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val downloadHistory: StateFlow<UiState<List<DownloadRecord>>> = repository
        .observeDownloadHistory(currentUserId)
        .map<List<DownloadRecord>, UiState<List<DownloadRecord>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrRethrow(error)
            Log.w(TAG, "observeDownloadHistory error", root)
            emit(UiState.Error(root.message ?: "Failed to load download history."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private fun unwrapFirestoreOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    fun emitSound(kind: SoundKind) {
        _events.tryEmit(VaultEvent.Sound(kind))
    }

    fun emitToast(message: String, isError: Boolean = false) {
        _events.tryEmit(VaultEvent.Toast(message, isError))
    }

    // ---------- Download / Decrypt Flow ----------
    fun downloadInlineFile(
        file: VaultFile,
        passphrase: String?,
        onDecryptionFailed: (String) -> Unit = {},
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val payloadRes = repository.fetchFilePayload(file.id)
            payloadRes.fold(
                onSuccess = { payload ->
                    try {
                        val storedBytes = VaultCrypto.decodeBase64(payload.contentBase64)
                        val outputBytes = if (payload.encrypted) {
                            if (passphrase.isNullOrBlank()) {
                                _isBusy.value = false
                                onDecryptionFailed("Passphrase required to decrypt this file.")
                                _events.tryEmit(VaultEvent.Sound(SoundKind.ERROR))
                                return@launch
                            }
                            val dec = VaultCrypto.decryptBytes(storedBytes, passphrase)
                            if (dec.isFailure) {
                                _isBusy.value = false
                                val msg = dec.exceptionOrNull()?.message ?: "Wrong passphrase or corrupted file."
                                onDecryptionFailed(msg)
                                _events.tryEmit(VaultEvent.Sound(SoundKind.ERROR))
                                return@launch
                            }
                            _events.tryEmit(VaultEvent.Sound(SoundKind.ENCRYPT))
                            dec.getOrThrow()
                        } else {
                            storedBytes
                        }

                        repository.recordFileDownload(file)
                        _isBusy.value = false
                        onSuccess()
                        _events.tryEmit(VaultEvent.Sound(SoundKind.DOWNLOAD_OK))
                        _events.tryEmit(VaultEvent.SaveFileReady(file.fileName, outputBytes, payload.mimeType))
                        _events.tryEmit(VaultEvent.Toast("Ready to save ${file.fileName}"))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _isBusy.value = false
                        onDecryptionFailed(e.message ?: "Download failed.")
                        _events.tryEmit(VaultEvent.Sound(SoundKind.ERROR))
                        _events.tryEmit(VaultEvent.Toast(e.message ?: "Download failed.", true))
                    }
                },
                onFailure = { e ->
                    _isBusy.value = false
                    onDecryptionFailed(e.message ?: "Failed to fetch file.")
                    _events.tryEmit(VaultEvent.Sound(SoundKind.ERROR))
                    _events.tryEmit(VaultEvent.Toast(e.message ?: "Failed to fetch file.", true))
                }
            )
        }
    }

    fun recordExternalDownload(file: VaultFile) {
        viewModelScope.launch {
            repository.recordFileDownload(file)
            _events.tryEmit(VaultEvent.Sound(SoundKind.DOWNLOAD_OK))
        }
    }

    fun recordVideoView(video: TutorialVideo) {
        viewModelScope.launch {
            repository.incrementVideoView(video.id)
        }
    }

    fun recordLuaExport(script: LuaScript) {
        viewModelScope.launch {
            repository.recordLuaExport(script)
            _events.tryEmit(VaultEvent.Sound(SoundKind.DOWNLOAD_OK))
        }
    }

    // ---------- Admin Actions ----------
    fun uploadVaultFile(
        title: String,
        fileName: String,
        description: String,
        category: FileCategory,
        version: String,
        storageMode: StorageMode,
        externalUrl: String,
        rawBytes: ByteArray?,
        mimeType: String,
        encryptPassphrase: String?,
        encryptionHint: String,
        published: Boolean,
        onComplete: () -> Unit
    ) {
        if (!_isAdmin.value) {
            emitToast("Admin privileges required.", true)
            emitSound(SoundKind.ERROR)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.uploadVaultFile(
                title = title,
                fileName = fileName,
                description = description,
                category = category,
                version = version,
                storageMode = storageMode,
                externalUrl = externalUrl,
                rawBytes = rawBytes,
                mimeType = mimeType,
                encryptWithPassphrase = encryptPassphrase,
                encryptionHint = encryptionHint,
                published = published
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    emitSound(if (!encryptPassphrase.isNullOrBlank()) SoundKind.ENCRYPT else SoundKind.UPLOAD_OK)
                    emitToast("File uploaded to VaultLoader!")
                    onComplete()
                },
                onFailure = { e ->
                    emitSound(SoundKind.ERROR)
                    emitToast(e.message ?: "Upload failed.", true)
                }
            )
        }
    }

    fun toggleFilePublished(file: VaultFile) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repository.toggleFilePublished(file.id, !file.published)
                .onSuccess {
                    emitSound(SoundKind.TAP)
                    emitToast(if (!file.published) "Published ${file.title}" else "Hidden ${file.title}")
                }
                .onFailure {
                    emitSound(SoundKind.ERROR)
                    emitToast(it.message ?: "Update failed.", true)
                }
        }
    }

    fun deleteFile(file: VaultFile) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repository.deleteVaultFile(file.id)
                .onSuccess {
                    emitSound(SoundKind.TAP)
                    emitToast("Removed ${file.title}")
                }
                .onFailure {
                    emitSound(SoundKind.ERROR)
                    emitToast(it.message ?: "Delete failed.", true)
                }
        }
    }

    fun publishVideo(
        title: String,
        description: String,
        category: VideoCategory,
        videoUrl: String,
        thumbnailUrl: String,
        durationLabel: String,
        stepsText: String,
        published: Boolean,
        onComplete: () -> Unit
    ) {
        if (!_isAdmin.value) {
            emitToast("Admin privileges required.", true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val steps = stepsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val res = repository.publishVideo(
                title = title,
                description = description,
                category = category,
                videoUrl = videoUrl,
                thumbnailUrl = thumbnailUrl,
                durationLabel = durationLabel,
                steps = steps,
                published = published
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    emitSound(SoundKind.UPLOAD_OK)
                    emitToast("Tutorial video published!")
                    onComplete()
                },
                onFailure = { e ->
                    emitSound(SoundKind.ERROR)
                    emitToast(e.message ?: "Failed to publish video.", true)
                }
            )
        }
    }

    fun deleteVideo(video: TutorialVideo) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repository.deleteVideo(video.id)
                .onSuccess {
                    emitSound(SoundKind.TAP)
                    emitToast("Deleted ${video.title}")
                }
                .onFailure {
                    emitSound(SoundKind.ERROR)
                    emitToast(it.message ?: "Delete failed.", true)
                }
        }
    }

    fun publishLuaScript(
        title: String,
        description: String,
        version: String,
        luaCode: String,
        encryptPassphrase: String?,
        keyHint: String,
        published: Boolean,
        onComplete: () -> Unit
    ) {
        if (!_isAdmin.value) {
            emitToast("Admin privileges required.", true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.publishLuaScript(
                title = title,
                description = description,
                version = version,
                plainLuaCode = luaCode,
                encryptWithPassphrase = encryptPassphrase,
                keyHint = keyHint,
                published = published
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    emitSound(if (!encryptPassphrase.isNullOrBlank()) SoundKind.ENCRYPT else SoundKind.UPLOAD_OK)
                    emitToast("Lua script published!")
                    onComplete()
                },
                onFailure = { e ->
                    emitSound(SoundKind.ERROR)
                    emitToast(e.message ?: "Failed to publish Lua script.", true)
                }
            )
        }
    }

    fun deleteLuaScript(script: LuaScript) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repository.deleteLuaScript(script.id)
                .onSuccess {
                    emitSound(SoundKind.TAP)
                    emitToast("Deleted ${script.title}")
                }
                .onFailure {
                    emitSound(SoundKind.ERROR)
                    emitToast(it.message ?: "Delete failed.", true)
                }
        }
    }

    companion object {
        private const val TAG = "VaultVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}
