package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.FormatUtils
import com.example.core.LuaEngine
import com.example.core.LuaRunResult
import com.example.core.VaultCrypto
import com.example.data.LuaScript
import com.example.data.UiState
import com.example.ui.SoundKind
import com.example.ui.components.EmptyVaultCard
import com.example.ui.components.GlassCard
import com.example.ui.components.StaggeredEnter
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard

@Composable
fun LuaVaultScreen(
    scriptsState: UiState<List<LuaScript>>,
    isAdmin: Boolean,
    onExportScript: (LuaScript, String, String) -> Unit,
    onOpenAdminLua: () -> Unit,
    onCopyToast: (String) -> Unit,
    onSound: (SoundKind) -> Unit
) {
    val context = LocalContext.current
    val starterTemplate = remember(context) {
        try {
            context.assets.open("starter_templates.lua").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            "-- Starter Lua Template\nlocal version = \"1.0.0\"\nprint(\"Ready v\" .. version)\nreturn \"OK\""
        }
    }

    var unlockedMap by remember { mutableStateOf(mapOf<String, String>()) }
    var sandboxOutput by remember { mutableStateOf<LuaRunResult?>(null) }
    var sandboxTitle by remember { mutableStateOf("") }
    var unlockTarget by remember { mutableStateOf<LuaScript?>(null) }
    var unlockPass by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf<String?>(null) }

    val allScripts = (scriptsState as? UiState.Success)?.data ?: emptyList()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("lua_vault_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Lua Script Vault",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "AES-256-GCM encrypted scripts with safe syntax check and sandboxed preview.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Sandbox Output Card (when run)
        item {
            AnimatedVisibility(visible = sandboxOutput != null) {
                val out = sandboxOutput
                if (out != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF060B13),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "SANDBOX • $sandboxTitle",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                TextButton(onClick = { sandboxOutput = null }) {
                                    Text("Clear")
                                }
                            }
                            out.logs.forEach { line ->
                                Text(
                                    text = "> $line",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = Color(0xFFE2E8F0)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bundled clean starter template (from APK assets/)
        item {
            LuaScriptCard(
                title = "Starter Config Template",
                description = "Clean bundled Lua config shipped inside app assets/ for testing & learning.",
                version = "1.0.0",
                encrypted = false,
                unlocked = true,
                keyHint = "",
                displayCode = starterTemplate,
                sha256 = VaultCrypto.sha256Hex(starterTemplate),
                copyCount = null,
                onUnlock = {},
                onCopy = {
                    onSound(SoundKind.TAP)
                    FormatUtils.copyToClipboard(context, "Lua Script", starterTemplate)
                    onCopyToast(context.getString(R.string.msg_script_copied))
                },
                onRunSandbox = {
                    onSound(SoundKind.ENCRYPT)
                    sandboxTitle = "Starter Template"
                    sandboxOutput = LuaEngine.runPreview(starterTemplate)
                },
                onShare = {
                    onSound(SoundKind.TAP)
                    FormatUtils.shareExportedBytes(
                        context,
                        "starter_templates.lua",
                        starterTemplate.toByteArray(Charsets.UTF_8),
                        "text/plain"
                    )
                },
                onSave = {
                    onSound(SoundKind.DOWNLOAD_OK)
                    FormatUtils.shareExportedBytes(
                        context,
                        "starter_templates.lua",
                        starterTemplate.toByteArray(Charsets.UTF_8),
                        "text/plain"
                    )
                }
            )
        }

        item {
            Text(
                text = "Published Cloud Scripts",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (scriptsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    EmptyVaultCard(
                        icon = Icons.Default.Code,
                        title = "Couldn't load scripts",
                        subtitle = scriptsState.message
                    )
                }
            }
            is UiState.Success -> {
                if (allScripts.isEmpty()) {
                    item {
                        EmptyVaultCard(
                            icon = Icons.Default.Code,
                            title = "No cloud scripts yet",
                            subtitle = if (isAdmin) {
                                "Upload and optionally encrypt your Lua scripts from Admin → Lua tab."
                            } else {
                                "Published Lua scripts will sync here automatically."
                            },
                            actionLabel = if (isAdmin) "Publish Script" else null,
                            onAction = if (isAdmin) onOpenAdminLua else null
                        )
                    }
                } else {
                    itemsIndexed(allScripts, key = { _, s -> s.id }) { idx, script ->
                        val decrypted = unlockedMap[script.id]
                        val isUnlocked = !script.encrypted || decrypted != null
                        val content = decrypted ?: script.scriptContent
                        val ext = if (isUnlocked) ".lua" else ".vlua"
                        val fileName = FormatUtils.sanitizeFileName(script.title) + ext

                        StaggeredEnter(delayMs = (idx * 35).coerceAtMost(210)) {
                            LuaScriptCard(
                                title = script.title,
                                description = script.description,
                                version = script.version,
                                encrypted = script.encrypted,
                                unlocked = isUnlocked,
                                keyHint = script.keyHint,
                                displayCode = content,
                                sha256 = script.sha256,
                                copyCount = script.copyCount,
                                onUnlock = {
                                    onSound(SoundKind.TAP)
                                    unlockPass = ""
                                    unlockError = null
                                    unlockTarget = script
                                },
                                onCopy = {
                                    onSound(SoundKind.TAP)
                                    FormatUtils.copyToClipboard(context, script.title, content)
                                    onCopyToast(context.getString(R.string.msg_script_copied))
                                },
                                onRunSandbox = {
                                    onSound(SoundKind.ENCRYPT)
                                    sandboxTitle = script.title
                                    sandboxOutput = LuaEngine.runPreview(content)
                                },
                                onShare = {
                                    onSound(SoundKind.TAP)
                                    FormatUtils.shareExportedBytes(
                                        context,
                                        fileName,
                                        content.toByteArray(Charsets.UTF_8),
                                        "text/plain"
                                    )
                                },
                                onSave = {
                                    onExportScript(script, fileName, content)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Unlock Encrypted Lua Dialog
    val target = unlockTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { unlockTarget = null },
            containerColor = ObsidianCard,
            icon = {
                Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
            },
            title = { Text("Unlock Encrypted Script") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${target.title} is encrypted with ${target.encryptionAlgo}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (target.keyHint.isNotBlank()) {
                        Text(
                            text = "Hint: ${target.keyHint}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    OutlinedTextField(
                        value = unlockPass,
                        onValueChange = {
                            unlockPass = it
                            unlockError = null
                        },
                        label = { Text("Decryption Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lua_unlock_key_input")
                    )
                    if (unlockError != null) {
                        Text(
                            text = unlockError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        text = "Get the key from ${FormatUtils.TELEGRAM_HANDLE} on Telegram.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val res = VaultCrypto.decryptEnvelopeToText(target.scriptContent, unlockPass)
                        res.fold(
                            onSuccess = { plain ->
                                unlockedMap = unlockedMap + (target.id to plain)
                                onSound(SoundKind.ENCRYPT)
                                onCopyToast("Unlocked ${target.title}!")
                                unlockTarget = null
                            },
                            onFailure = {
                                onSound(SoundKind.ERROR)
                                unlockError = it.message ?: "Wrong passphrase."
                            }
                        )
                    },
                    enabled = unlockPass.isNotBlank(),
                    modifier = Modifier.testTag("lua_unlock_confirm_button")
                ) {
                    Text("Decrypt")
                }
            },
            dismissButton = {
                TextButton(onClick = { unlockTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun LuaScriptCard(
    title: String,
    description: String,
    version: String,
    encrypted: Boolean,
    unlocked: Boolean,
    keyHint: String,
    displayCode: String,
    sha256: String,
    copyCount: Long?,
    onUnlock: () -> Unit,
    onCopy: () -> Unit,
    onRunSandbox: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (encrypted && !unlocked) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f) else ObsidianBorder
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "v$version • SHA ${FormatUtils.shortSha(sha256)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when {
                    encrypted && !unlocked -> StatusPill("LOCKED", MaterialTheme.colorScheme.tertiary, Icons.Default.Lock)
                    encrypted && unlocked -> StatusPill("UNLOCKED", MaterialTheme.colorScheme.secondary, Icons.Default.LockOpen)
                    else -> StatusPill("LUA", MaterialTheme.colorScheme.primary, Icons.Default.CheckCircle)
                }
            }

            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (encrypted && !unlocked) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0F1A),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "AES-256-GCM ENCRYPTED ENVELOPE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = displayCode.take(120) + "…",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (keyHint.isNotBlank()) {
                            Text(
                                text = "Hint: $keyHint",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else {
                val highlighted = remember(displayCode) { LuaEngine.highlight(displayCode) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF060B13))
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = highlighted,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (encrypted && !unlocked) {
                    Button(
                        onClick = onUnlock,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Decrypt")
                    }
                    OutlinedButton(onClick = onSave, shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(".vlua")
                    }
                } else {
                    OutlinedButton(
                        onClick = onRunSandbox,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run")
                    }
                    Button(
                        onClick = onSave,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export")
                    }
                    IconButton(onClick = onCopy) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Lua script")
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Default.Share, contentDescription = "Share Lua script")
                    }
                }
            }

            if (copyCount != null) {
                Text(
                    text = "$copyCount export(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
