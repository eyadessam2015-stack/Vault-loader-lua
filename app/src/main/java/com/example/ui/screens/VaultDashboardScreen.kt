package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.FormatUtils
import com.example.data.FileCategory
import com.example.data.StorageMode
import com.example.data.UiState
import com.example.data.VaultFile
import com.example.ui.SoundKind
import com.example.ui.components.EmptyVaultCard
import com.example.ui.components.GlassCard
import com.example.ui.components.LivePulseDot
import com.example.ui.components.SecurityBadgeRow
import com.example.ui.components.StaggeredEnter
import com.example.ui.components.StatTile
import com.example.ui.components.StatusPill
import com.example.ui.components.TelegramSupportCard
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardHigh

@Composable
fun VaultDashboardScreen(
    filesState: UiState<List<VaultFile>>,
    videoCount: Int,
    luaCount: Int,
    isAdmin: Boolean,
    isBusy: Boolean,
    onDownloadInline: (VaultFile, String?, (String) -> Unit, () -> Unit) -> Unit,
    onDownloadExternal: (VaultFile) -> Unit,
    onOpenAdminUpload: () -> Unit,
    onCopyToast: (String) -> Unit,
    onSound: (SoundKind) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<FileCategory?>(null) }
    var decryptTarget by remember { mutableStateOf<VaultFile?>(null) }
    var decryptPass by remember { mutableStateOf("") }
    var decryptError by remember { mutableStateOf<String?>(null) }

    val allFiles = (filesState as? UiState.Success)?.data ?: emptyList()
    val filteredFiles = remember(allFiles, searchQuery, selectedCategory) {
        allFiles.filter { file ->
            val matchCat = selectedCategory == null || file.category.equals(selectedCategory!!.name, ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val matchQ = q.isEmpty() ||
                file.title.lowercase().contains(q) ||
                file.fileName.lowercase().contains(q) ||
                file.description.lowercase().contains(q)
            matchCat && matchQ
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("vault_dashboard_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                color = ObsidianCard
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_vault_hero_1797670870902),
                        contentDescription = "VaultLoader cyber vault hero banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xF0090E17),
                                        Color(0xCC090E17),
                                        Color(0x55090E17)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LivePulseDot(color = MaterialTheme.colorScheme.secondary)
                            Text(
                                text = "CLOUD ONLINE • ENCRYPTED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.weight(1f))
                            StatusPill(
                                text = if (isAdmin) "ADMIN" else "READ-ONLY",
                                color = if (isAdmin) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                icon = if (isAdmin) Icons.Default.Shield else Icons.Default.Lock
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "VaultLoader",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White
                            )
                            Text(
                                text = if (isAdmin) {
                                    "Owner mode unlocked. Upload encrypted files, Lua configs & tutorials."
                                } else {
                                    "Download verified files securely & follow owner tutorials."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFCBD5E1)
                            )
                            Spacer(Modifier.height(2.dp))
                            SecurityBadgeRow()
                        }
                    }
                }
            }
        }

        // Busy indicator
        if (isBusy) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = ObsidianCardHigh
                )
            }
        }

        // Live Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatTile(
                    label = "Files",
                    value = allFiles.size.toString(),
                    accent = MaterialTheme.colorScheme.primary,
                    icon = Icons.Default.CloudDone,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = "Tutorials",
                    value = videoCount.toString(),
                    accent = MaterialTheme.colorScheme.secondary,
                    icon = Icons.Default.PlayCircle,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    label = "Lua Vault",
                    value = luaCount.toString(),
                    accent = MaterialTheme.colorScheme.tertiary,
                    icon = Icons.Default.Code,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Telegram Support Banner
        item {
            TelegramSupportCard(
                onOpenTelegram = {
                    onSound(SoundKind.TAP)
                    val opened = FormatUtils.openTelegram(context)
                    if (!opened) onCopyToast(context.getString(R.string.msg_telegram_copied))
                },
                onCopyHandle = {
                    onSound(SoundKind.TAP)
                    FormatUtils.copyToClipboard(context, "Telegram", FormatUtils.TELEGRAM_HANDLE)
                    onCopyToast(context.getString(R.string.msg_telegram_copied))
                }
            )
        }

        // Search & Filter Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search files, configs, or versions…") },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.primary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianCard,
                        unfocusedContainerColor = ObsidianCard,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = ObsidianBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = {
                            onSound(SoundKind.TAP)
                            selectedCategory = null
                        },
                        label = { Text("All") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                    FileCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = {
                                onSound(SoundKind.TAP)
                                selectedCategory = if (selectedCategory == cat) null else cat
                            },
                            label = { Text(cat.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
        }

        // Section Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Available Releases",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${filteredFiles.size} item(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Content States
        when (filesState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    EmptyVaultCard(
                        icon = Icons.Default.Shield,
                        title = "Unable to sync vault",
                        subtitle = filesState.message
                    )
                }
            }
            is UiState.Success -> {
                if (filteredFiles.isEmpty()) {
                    item {
                        EmptyVaultCard(
                            icon = Icons.Default.Inventory2,
                            title = if (allFiles.isEmpty()) "No releases uploaded yet" else "No matching files",
                            subtitle = if (allFiles.isEmpty()) {
                                if (isAdmin) {
                                    "Use the Admin tab to upload your first encrypted file or HTTPS package."
                                } else {
                                    "The owner hasn't published any files yet. Check back soon or contact @Eyad9123."
                                }
                            } else {
                                "Try clearing your search or selecting another category."
                            },
                            actionLabel = if (allFiles.isEmpty() && isAdmin) "Open Admin Upload" else null,
                            onAction = if (allFiles.isEmpty() && isAdmin) onOpenAdminUpload else null
                        )
                    }
                } else {
                    itemsIndexed(filteredFiles, key = { _, f -> f.id }) { idx, file ->
                        StaggeredEnter(delayMs = (idx * 35).coerceAtMost(210)) {
                            VaultFileCard(
                                file = file,
                                onDownload = {
                                    onSound(SoundKind.TAP)
                                    val mode = StorageMode.fromRaw(file.storageMode)
                                    if (mode == StorageMode.EXTERNAL_URL && file.downloadUrl.startsWith("https://")) {
                                        onDownloadExternal(file)
                                        val ok = FormatUtils.openExternalHttpsUrl(context, file.downloadUrl)
                                        if (!ok) onCopyToast("Unable to open link.")
                                    } else if (file.encrypted) {
                                        decryptPass = ""
                                        decryptError = null
                                        decryptTarget = file
                                    } else {
                                        onDownloadInline(file, null, { err -> onCopyToast(err) }, {})
                                    }
                                },
                                onCopySha = {
                                    onSound(SoundKind.TAP)
                                    FormatUtils.copyToClipboard(context, "SHA-256", file.sha256)
                                    onCopyToast(context.getString(R.string.msg_checksum_copied))
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Decryption passphrase dialog
    val target = decryptTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { decryptTarget = null },
            containerColor = ObsidianCard,
            icon = {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
            },
            title = { Text("Decrypt & Download") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${target.fileName} is protected with AES-256-GCM encryption.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (target.encryptionHint.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = "Hint: ${target.encryptionHint}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = decryptPass,
                        onValueChange = {
                            decryptPass = it
                            decryptError = null
                        },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("decrypt_passphrase_input")
                    )
                    AnimatedVisibility(visible = decryptError != null) {
                        Text(
                            text = decryptError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = "Need the key? Contact ${FormatUtils.TELEGRAM_HANDLE} on Telegram.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSound(SoundKind.TAP)
                        decryptError = null
                        onDownloadInline(
                            target,
                            decryptPass,
                            { err -> decryptError = err },
                            { decryptTarget = null }
                        )
                    },
                    enabled = decryptPass.isNotBlank(),
                    modifier = Modifier.testTag("confirm_decrypt_button")
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = { decryptTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun VaultFileCard(
    file: VaultFile,
    onDownload: () -> Unit,
    onCopySha: () -> Unit
) {
    val category = FileCategory.fromRaw(file.category)
    val storageMode = StorageMode.fromRaw(file.storageMode)
    val accent = when (category) {
        FileCategory.LUA -> MaterialTheme.colorScheme.tertiary
        FileCategory.ASSETS, FileCategory.PACKAGE -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    val icon = when (category) {
        FileCategory.LUA -> Icons.Default.Code
        FileCategory.ASSETS, FileCategory.PACKAGE -> Icons.Default.FolderZip
        else -> Icons.Default.Description
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_file_card_${file.id}"),
        borderColor = if (file.encrypted) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f) else ObsidianBorder
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${file.fileName} • v${file.version}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!file.published) {
                    StatusPill("DRAFT", MaterialTheme.colorScheme.error, Icons.Default.VisibilityOff)
                } else if (file.encrypted) {
                    StatusPill("AES-256", MaterialTheme.colorScheme.tertiary, Icons.Default.Lock)
                }
            }

            if (file.description.isNotBlank()) {
                Text(
                    text = file.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(category.label.uppercase(), accent)
                StatusPill(
                    if (file.sizeBytes > 0) FormatUtils.formatBytes(file.sizeBytes) else storageMode.label,
                    MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${file.downloadCount} dl",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (file.sha256.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "SHA ${FormatUtils.shortSha(file.sha256)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(onClick = onCopySha) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy SHA-256 checksum",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = FormatUtils.formatDate(file.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onDownload,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("download_file_button_${file.id}")
                ) {
                    Icon(
                        imageVector = if (storageMode == StorageMode.EXTERNAL_URL) {
                            Icons.AutoMirrored.Filled.OpenInNew
                        } else if (file.encrypted) {
                            Icons.Default.LockOpen
                        } else {
                            Icons.Default.Download
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            storageMode == StorageMode.EXTERNAL_URL -> "Open"
                            file.encrypted -> "Decrypt"
                            else -> "Download"
                        }
                    )
                }
            }
        }
    }
}
