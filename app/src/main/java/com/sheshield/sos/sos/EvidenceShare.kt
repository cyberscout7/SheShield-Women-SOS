package com.sheshield.sos.sos

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Plain SMS cannot carry photos or video. Evidence is therefore:
 *  1. stored privately on the phone (SOS History),
 *  2. uploaded automatically to the alert server when online (EvidenceUploadWorker),
 *  3. shareable in one tap to WhatsApp / MMS / email via the system share sheet.
 */
object EvidenceShare {

    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun files(paths: String): List<File> =
        paths.split('|').filter { it.isNotBlank() }.map(::File).filter { it.exists() }

    fun mimeOf(file: File): String = when (file.extension.lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "mp4" -> "video/mp4"
        "m4a" -> "audio/mp4"
        else -> "*/*"
    }

    /** ACTION_SEND_MULTIPLE chooser with read permission granted on every file. */
    fun shareIntent(context: Context, files: List<File>, text: String): Intent {
        val uris = ArrayList(files.map { uri(context, it) })
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = if (files.all { mimeOf(it).startsWith("image/") }) "image/*" else "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_TEXT, text)
            if (uris.isNotEmpty()) {
                clipData = ClipData.newRawUri("evidence", uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Send SOS evidence").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    fun whatsAppInstalled(context: Context): String? = WHATSAPP_PACKAGES.firstOrNull { pkg ->
        runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
    }

    /**
     * Opens WhatsApp straight in the chat with [phone] with every photo/video attached:
     * she only taps Send. (WhatsApp offers no API to send without that tap, and
     * auto-pressing it would break WhatsApp's terms and fail after any UI update.)
     * Falls back to the normal share sheet when WhatsApp isn't installed.
     */
    fun whatsAppIntent(context: Context, files: List<File>, phone: String, text: String): Intent {
        val pkg = whatsAppInstalled(context) ?: return shareIntent(context, files, text)
        val uris = ArrayList(files.map { uri(context, it) })
        val digits = phone.filter(Char::isDigit)
        return Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
            setPackage(pkg)
            type = if (files.all { mimeOf(it).startsWith("image/") }) "image/*" else "*/*"
            if (uris.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            else uris.firstOrNull()?.let { putExtra(Intent.EXTRA_STREAM, it) }
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra("jid", "$digits@s.whatsapp.net") // opens this contact's chat directly
            if (uris.isNotEmpty()) {
                clipData = ClipData.newRawUri("evidence", uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun viewIntent(context: Context, file: File): Intent =
        Intent(Intent.ACTION_VIEW).setDataAndType(uri(context, file), mimeOf(file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
}
