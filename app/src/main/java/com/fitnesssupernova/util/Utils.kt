package com.fitnesssupernova.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val dateFmt = SimpleDateFormat("EEE d MMM", Locale.getDefault())
private val dateTimeFmt = SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault())
private val shortFmt = SimpleDateFormat("d/M", Locale.getDefault())
private val monthFmt = SimpleDateFormat("MMM", Locale.getDefault())

fun fmtDate(t: Long): String = synchronized(dateFmt) { dateFmt.format(Date(t)) }
fun fmtDateTime(t: Long): String = synchronized(dateTimeFmt) { dateTimeFmt.format(Date(t)) }
fun fmtShort(t: Long): String = synchronized(shortFmt) { shortFmt.format(Date(t)) }
fun fmtMonth(t: Long): String = synchronized(monthFmt) { monthFmt.format(Date(t)) }
fun fmtDuration(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}

fun readClipboard(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

fun shareText(context: Context, title: String, text: String, fileName: String? = null) {
    val intent = Intent(Intent.ACTION_SEND)
    if (fileName != null) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, fileName)
        f.writeText(text)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
        intent.type = "application/json"
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        intent.putExtra(Intent.EXTRA_TEXT, text)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else {
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_TEXT, text)
    }
    intent.putExtra(Intent.EXTRA_SUBJECT, title)
    context.startActivity(Intent.createChooser(intent, title))
}

fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

/** Copies a picked image into internal storage so it survives; returns the absolute path. */
fun importImage(context: Context, uri: Uri): String? = try {
    val dir = File(context.filesDir, "images").apply { mkdirs() }
    val f = File(dir, UUID.randomUUID().toString() + ".jpg")
    context.contentResolver.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } }
    f.absolutePath
} catch (e: Exception) { null }

fun safeFileName(s: String) = s.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').ifEmpty { "item" }

/** Name validation: not blank and not used by another item (case-insensitive). */
fun nameError(name: String, others: List<String>): String? = when {
    name.isBlank() -> "Name can't be empty"
    others.any { it.trim().equals(name.trim(), ignoreCase = true) } -> "That name is already used"
    else -> null
}
