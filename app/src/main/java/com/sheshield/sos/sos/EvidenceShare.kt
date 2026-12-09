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

    fun viewIntent(context: Context, file: File): Intent =
        Intent(Intent.ACTION_VIEW).setDataAndType(uri(context, file), mimeOf(file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
}
