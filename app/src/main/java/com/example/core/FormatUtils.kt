package com.example.core

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.firebase.Timestamp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

object FormatUtils {
    const val TELEGRAM_HANDLE = "@Eyad9123"
    const val TELEGRAM_URL = "https://t.me/Eyad9123"
    const val ADMIN_EMAIL = "eyad.essam2015@gmail.com"

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    fun formatDate(timestamp: Timestamp?): String {
        val date = (timestamp ?: Timestamp.now()).toDate()
        return SimpleDateFormat("MMM dd, yyyy", Locale.US).format(date)
    }

    fun shortSha(sha: String): String {
        if (sha.length <= 16) return sha.ifBlank { "—" }
        return "${sha.take(8)}…${sha.takeLast(8)}"
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
        return cleaned.ifBlank { "vault_file.bin" }.take(120)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun openTelegram(context: Context): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            copyToClipboard(context, "Telegram", TELEGRAM_HANDLE)
            false
        }
    }

    fun openExternalHttpsUrl(context: Context, url: String): Boolean {
        if (!url.startsWith("https://")) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareExportedBytes(context: Context, fileName: String, bytes: ByteArray, mimeType: String = "application/octet-stream"): Boolean {
        return try {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = sanitizeFileName(fileName)
            val file = File(exportDir, safeName)
            file.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share $safeName").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}
