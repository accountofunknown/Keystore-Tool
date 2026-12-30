// SPDX-FileCopyrightText: 2026 Shashank Poojari
// SPDX-License-Identifier: GPL-3.0-or-later

package spc.keystore.tool

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val UTC_FULL_DATE_FORMAT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
}

private val UTC_SHORT_DATE_FORMAT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("MMM dd, yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
}

internal fun formatDate(d: Date): String = UTC_FULL_DATE_FORMAT.get()!!.format(d)

internal fun formatShortDate(d: Date): String = UTC_SHORT_DATE_FORMAT.get()!!.format(d)

internal fun sharePlainText(
    ctx: Context,
    text: String,
    chooserTitle: String,
    showMessage: (String) -> Unit,
) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val shared = runCatching {
        ctx.startActivity(Intent.createChooser(send, chooserTitle))
    }.isSuccess
    if (!shared) showMessage("No app found to share")
}

internal fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

internal fun handleLostKeyExport(
    scope: CoroutineScope,
    ctx: Context,
    uri: Uri,
    showMessage: (String) -> Unit,
) {
    scope.launch {
        val deleted = withContext(Dispatchers.IO) {
            runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, uri) }.getOrDefault(false)
        }
        showMessage(
            if (deleted) {
                "App closed while file picker was open — key was cleared from memory. Generate and save again."
            } else {
                "App closed while file picker was open — key was cleared from memory. Remove the empty file, then generate and save again."
            },
        )
    }
}

internal fun saveToAsync(
    scope: CoroutineScope,
    ctx: Context,
    uri: Uri,
    showMessage: (String) -> Unit,
    successMessage: String,
    onSuccess: () -> Unit = {},
    write: (OutputStream) -> Unit,
) {
    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                val out = runCatching { ctx.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                    ?: ctx.contentResolver.openOutputStream(uri)
                    ?: throw IOException("Cannot open the chosen file")
                out.use(write)
            }
            onSuccess()
            showMessage(successMessage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showMessage("Save failed: ${e.message ?: "Unknown error"}")
        }
    }
}


private const val CLIPBOARD_AUTO_CLEAR_MS = 60_000L
private val clipboardClearHandler = Handler(Looper.getMainLooper())
private var pendingClipboardClear: Runnable? = null

/**
 * Copies text to the system clipboard.
 * When [sensitive] is true:
 * - Marks the clip with `EXTRA_IS_SENSITIVE` so Android 13+ hides it from clipboard previews.
 * - Schedules a best-effort 60-second auto-clear if the clipboard still holds the same secret.
 */
internal fun copyToClipboard(
    ctx: Context,
    label: String,
    text: String,
    sensitive: Boolean,
    showMessage: (String) -> Unit,
    alwaysNotifyMessage: String? = null,
) {
    val appCtx = ctx.applicationContext
    val cm = appCtx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(label, text)
    if (sensitive) {
        val sensitiveKey = if (Build.VERSION.SDK_INT >= 33) {
            ClipDescription.EXTRA_IS_SENSITIVE
        } else {
            "android.content.extra.IS_SENSITIVE"
        }
        clip.description.extras = PersistableBundle().apply { putBoolean(sensitiveKey, true) }
    }
    cm.setPrimaryClip(clip)

    pendingClipboardClear?.let { clipboardClearHandler.removeCallbacks(it) }
    pendingClipboardClear = null
    if (sensitive) {
        val expectedHash = sha256Utf8(text)
        val clearTask = Runnable {
            runCatching {
                val current = cm.primaryClip
                val currentText = if (current != null && current.itemCount > 0) {
                    current.getItemAt(0).text?.toString()
                } else {
                    null
                }
                if (currentText != null && MessageDigest.isEqual(sha256Utf8(currentText), expectedHash)) {
                    if (Build.VERSION.SDK_INT >= 28) {
                        cm.clearPrimaryClip()
                    } else {
                        cm.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            }
            pendingClipboardClear = null
        }
        pendingClipboardClear = clearTask
        clipboardClearHandler.postDelayed(clearTask, CLIPBOARD_AUTO_CLEAR_MS)
    }

    if (alwaysNotifyMessage != null) {
        showMessage(alwaysNotifyMessage)
    } else if (Build.VERSION.SDK_INT < 33) {
        showMessage("$label copied")
    }
}

private fun sha256Utf8(text: String): ByteArray =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray(StandardCharsets.UTF_8))

internal fun queryDisplayNameAndSize(ctx: Context, uri: Uri): Pair<String?, Long?> = runCatching {
    ctx.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null,
    )?.use { c ->
        if (c.moveToFirst()) {
            val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
            val name = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null
            val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx).takeIf { it >= 0L } else null
            name to size
        } else {
            null to null
        }
    } ?: (null to null)
}.getOrDefault(null to null)
