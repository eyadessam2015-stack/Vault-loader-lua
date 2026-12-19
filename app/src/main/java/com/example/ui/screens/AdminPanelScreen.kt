package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.FormatUtils
import com.example.core.LuaEngine
import com.example.data.FileCategory
import com.example.data.LuaScript
import com.example.data.StorageMode
import com.example.data.TutorialVideo
import com.example.data.UiState
import com.example.data.VaultFile
import com.example.data.VideoCategory
import com.example.ui.SoundKind
import com.example.ui.components.EmptyVaultCard
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun AdminPanelScreen(
    isAdmin: Boolean,
    isBusy: Boolean,
    initialSubTab: Int,
    filesState: UiState<List<VaultFile>>,
    videosState: UiState<List<TutorialVideo>>,
    scriptsState: UiState<List<LuaScript>>,
    onUploadFile: (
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
        onDone: () -> Unit
    ) -> Unit,
    onToggleFilePublished: (VaultFile) -> Unit,
    onDeleteFile: (VaultFile) -> Unit,
    onPublishVideo: (
        title: String,
        description: String,
        category: VideoCategory,
        videoUrl: String,
        thumbnailUrl: String,
        durationLabel: String,
        stepsText: String,
        published: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteVideo: (TutorialVideo) -> Unit,
    onPublishLua: (
        title: String,
        description: String,
        version: String,
        luaCode: String,
        encryptPassphrase: String?,
        keyHint: String,
        published: Boolean,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteLua: (LuaScript) -> Unit,
    onCopyToast: (String) -> Unit,
    onSound: (SoundKind) -> Unit
) {
    if (!isAdmin) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            EmptyVaultCard(
                icon = Icons.Default.Lock,
                title = "Owner Access Only",
                subtitle = "Only the verified VaultLoader owner can upload or modify files, videos, and Lua scripts."
            )
        }
        return
    }

    var selectedTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab) }
    val tabs = listOf("Files", "Videos", "Lua")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_panel_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    Text(
                        text = "Admin Console",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "Owner-verified management • Users can only download & view.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = {
                            onSound(SoundKind.TAP)
                            selectedTab = index
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        modifier = Modifier.testTag("admin_tab_$label")
                    ) {
                        Text(label)
                    }
                }
            }
        }

        if (isBusy) {
            item {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        when (selectedTab) {
            0 -> {
                item {
                    AdminFileUploadCard(
                        isBusy = isBusy,
                        onUploadFile = onUploadFile,
                        onCopyToast = onCopyToast,
                        onSound = onSound
                    )
                }
                val files = (filesState as? UiState.Success)?.data ?: emptyList()
                item {
                    Text(
                        text = "Manage Files (${files.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(files, key = { it.id }) { file ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${file.fileName} • ${file.downloadCount} dl",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!file.published) {
                                StatusPill("DRAFT", MaterialTheme.colorScheme.error)
                            } else if (file.encrypted) {
                                StatusPill("ENC", MaterialTheme.colorScheme.tertiary)
                            }
                            IconButton(onClick = { onToggleFilePublished(file) }) {
                                Icon(
                                    imageVector = if (file.published) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (file.published) "Hide file" else "Publish file"
                                )
                            }
                            IconButton(onClick = { onDeleteFile(file) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete file",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                item {
                    AdminVideoUploadCard(
                        isBusy = isBusy,
                        onPublishVideo = onPublishVideo,
                        onSound = onSound
                    )
                }
                val videos = (videosState as? UiState.Success)?.data ?: emptyList()
                item {
                    Text(
                        text = "Manage Tutorials (${videos.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(videos, key = { it.id }) { video ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(video.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${video.durationLabel} • ${video.viewCount} views",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteVideo(video) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete video",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    AdminLuaUploadCard(
                        isBusy = isBusy,
                        onPublishLua = onPublishLua,
                        onCopyToast = onCopyToast,
                        onSound = onSound
                    )
                }
                val scripts = (scriptsState as? UiState.Success)?.data ?: emptyList()
                item {
                    Text(
                        text = "Manage Lua Scripts (${scripts.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(scripts, key = { it.id }) { script ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(script.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "v${script.version} • ${script.copyCount} exports",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (script.encrypted) {
                                StatusPill("AES-256", MaterialTheme.colorScheme.tertiary, Icons.Default.Lock)
                            }
                            IconButton(onClick = { onDeleteLua(script) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Lua script",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminFileUploadCard(
    isBusy: Boolean,
    onUploadFile: (
        String, String, String, FileCategory, String, StorageMode,
        String, ByteArray?, String, String?, String, Boolean, () -> Unit
    ) -> Unit,
    onCopyToast: (String) -> Unit,
    onSound: (SoundKind) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("1.0.0") }
    var category by remember { mutableStateOf(FileCategory.CONFIG) }
    var storageMode by remember { mutableStateOf(StorageMode.CLOUD_INLINE) }
    var externalUrl by remember { mutableStateOf("") }
    var inlineText by remember { mutableStateOf("") }
    var pickedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pickedMime by remember { mutableStateOf("application/octet-stream") }
    var encryptEnabled by remember { mutableStateOf(true) }
    var passphrase by remember { mutableStateOf("") }
    var keyHint by remember { mutableStateOf("") }
    var published by remember { mutableStateOf(true) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val cr = context.contentResolver
                val mime = cr.getType(uri) ?: "application/octet-stream"
                var displayName = "upload_file.bin"
                cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = c.getString(idx) ?: displayName
                    }
                }
                val bytes = cr.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    pickedBytes = bytes
                    pickedMime = mime
                    fileName = FormatUtils.sanitizeFileName(displayName)
                    if (title.isBlank()) title = displayName.substringBeforeLast(".")
                    onSound(SoundKind.TAP)
                    onCopyToast("Selected $fileName (${FormatUtils.formatBytes(bytes.size.toLong())})")
                }
            } catch (e: Exception) {
                onSound(SoundKind.ERROR)
                onCopyToast(e.message ?: "Failed to read file.")
            }
        }
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Upload New Release",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                StorageMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = storageMode == mode,
                        onClick = { storageMode = mode },
                        shape = SegmentedButtonDefaults.itemShape(idx, StorageMode.entries.size)
                    ) {
                        Text(mode.label, maxLines = 1)
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Release Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_file_title")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("File Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1.5f)
                )
                OutlinedTextField(
                    value = version,
                    onValueChange = { version = it },
                    label = { Text("Version") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description / Notes") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FileCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) }
                    )
                }
            }

            if (storageMode == StorageMode.CLOUD_INLINE) {
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        pickedBytes?.let { "Picked: $fileName (${FormatUtils.formatBytes(it.size.toLong())})" }
                            ?: "Pick File (≤ 600 KB encrypted inline)"
                    )
                }
                OutlinedTextField(
                    value = inlineText,
                    onValueChange = { inlineText = it },
                    label = { Text("Or paste text/config payload") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = externalUrl,
                    onValueChange = { externalUrl = it },
                    label = { Text("Direct HTTPS Download URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Encrypt with AES-256-GCM", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = encryptEnabled, onCheckedChange = { encryptEnabled = it })
            }
            AnimatedVisibility(visible = encryptEnabled && storageMode == StorageMode.CLOUD_INLINE) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Encryption Passphrase (min 4 chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = keyHint,
                        onValueChange = { keyHint = it },
                        label = { Text("Optional Key Hint (e.g. Contact @Eyad9123)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Publish immediately", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = published, onCheckedChange = { published = it })
            }

            Button(
                onClick = {
                    val bytes = pickedBytes ?: inlineText.takeIf { it.isNotBlank() }?.toByteArray(Charsets.UTF_8)
                    val finalName = fileName.ifBlank {
                        if (pickedBytes != null) "vault_file.bin" else "config.txt"
                    }
                    onUploadFile(
                        title,
                        finalName,
                        description,
                        category,
                        version,
                        storageMode,
                        externalUrl,
                        bytes,
                        pickedMime,
                        if (encryptEnabled && storageMode == StorageMode.CLOUD_INLINE) passphrase else null,
                        keyHint,
                        published
                    ) {
                        title = ""
                        fileName = ""
                        description = ""
                        externalUrl = ""
                        inlineText = ""
                        pickedBytes = null
                        passphrase = ""
                        keyHint = ""
                    }
                },
                enabled = !isBusy && title.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_upload_file_button")
            ) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Upload File")
            }
        }
    }
}

@Composable
private fun AdminVideoUploadCard(
    isBusy: Boolean,
    onPublishVideo: (String, String, VideoCategory, String, String, String, String, Boolean, () -> Unit) -> Unit,
    onSound: (SoundKind) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(VideoCategory.SETUP) }
    var videoUrl by remember { mutableStateOf("") }
    var thumbnailUrl by remember { mutableStateOf("") }
    var duration by remember { mutableStateOf("03:30") }
    var stepsText by remember { mutableStateOf("") }
    var published by remember { mutableStateOf(true) }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Publish Tutorial Video",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Video Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_video_title")
            )
            OutlinedTextField(
                value = videoUrl,
                onValueChange = { videoUrl = it },
                label = { Text("HTTPS Video Stream URL (.mp4 / direct)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = duration,
                    onValueChange = { duration = it },
                    label = { Text("Duration") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = thumbnailUrl,
                    onValueChange = { thumbnailUrl = it },
                    label = { Text("Thumbnail HTTPS URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(2f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VideoCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = {
                            onSound(SoundKind.TAP)
                            category = cat
                        },
                        label = { Text(cat.label) }
                    )
                }
            }
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Summary") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = stepsText,
                onValueChange = { stepsText = it },
                label = { Text("Steps (one per line)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Publish immediately", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = published, onCheckedChange = { published = it })
            }
            Button(
                onClick = {
                    onPublishVideo(title, description, category, videoUrl, thumbnailUrl, duration, stepsText, published) {
                        title = ""
                        description = ""
                        videoUrl = ""
                        thumbnailUrl = ""
                        stepsText = ""
                    }
                },
                enabled = !isBusy && title.isNotBlank() && videoUrl.startsWith("https://"),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_publish_video_button")
            ) {
                Icon(Icons.Default.VideoCall, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Publish Video")
            }
        }
    }
}

@Composable
private fun AdminLuaUploadCard(
    isBusy: Boolean,
    onPublishLua: (String, String, String, String, String?, String, Boolean, () -> Unit) -> Unit,
    onCopyToast: (String) -> Unit,
    onSound: (SoundKind) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("1.0.0") }
    var luaCode by remember {
        mutableStateOf(
            "-- VaultLoader Lua Script\nlocal mode = \"secure\"\nprint(\"Initialized: \" .. mode)\nreturn \"OK\""
        )
    }
    var encryptEnabled by remember { mutableStateOf(true) }
    var passphrase by remember { mutableStateOf("") }
    var keyHint by remember { mutableStateOf("Contact @Eyad9123 for key") }
    var published by remember { mutableStateOf(true) }
    var validationMessage by remember { mutableStateOf<String?>(null) }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Publish Lua Script",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Script Title") },
                    singleLine = true,
                    modifier = Modifier.weight(2f).testTag("admin_lua_title")
                )
                OutlinedTextField(
                    value = version,
                    onValueChange = { version = it },
                    label = { Text("Ver") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = luaCode,
                onValueChange = { luaCode = it },
                label = { Text("Lua Source Code") },
                minLines = 6,
                maxLines = 12,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val res = LuaEngine.validate(luaCode)
                        if (res.valid) {
                            onSound(SoundKind.TAP)
                            validationMessage = if (res.warnings.isEmpty()) "Syntax valid ✓" else res.warnings.joinToString("\n")
                        } else {
                            onSound(SoundKind.ERROR)
                            validationMessage = res.issues.joinToString("\n")
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Validate")
                }
                OutlinedButton(
                    onClick = {
                        val run = LuaEngine.runPreview(luaCode)
                        onSound(SoundKind.ENCRYPT)
                        validationMessage = run.logs.joinToString("\n")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sandbox")
                }
            }
            if (validationMessage != null) {
                Text(
                    text = validationMessage ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Encrypt with AES-256-GCM", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = encryptEnabled, onCheckedChange = { encryptEnabled = it })
            }
            AnimatedVisibility(visible = encryptEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Passphrase (min 4 chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = keyHint,
                        onValueChange = { keyHint = it },
                        label = { Text("Key Hint") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Button(
                onClick = {
                    val check = LuaEngine.validate(luaCode)
                    if (!check.valid) {
                        onSound(SoundKind.ERROR)
                        onCopyToast(check.issues.firstOrNull() ?: "Fix Lua syntax errors first.")
                        return@Button
                    }
                    onPublishLua(
                        title,
                        description,
                        version,
                        luaCode,
                        if (encryptEnabled) passphrase else null,
                        keyHint,
                        published
                    ) {
                        title = ""
                        description = ""
                        passphrase = ""
                        validationMessage = null
                    }
                },
                enabled = !isBusy && title.isNotBlank() && luaCode.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_publish_lua_button")
            ) {
                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (encryptEnabled) "Encrypt & Publish Lua" else "Publish Lua")
            }
        }
    }
}
