package com.sheshield.sos.data

import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.sheshield.sos.core.PhoneBookDedup
import com.sheshield.sos.core.PhoneBookEntry
import com.sheshield.sos.core.hasPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the device phone book (READ_CONTACTS) on the IO dispatcher and removes duplicates. */
class PhoneBookReader(private val context: Context) {

    suspend fun load(): List<PhoneBookEntry> = withContext(Dispatchers.IO) {
        if (!context.hasPermission(PERMISSION)) return@withContext emptyList()
        val rows = mutableListOf<PhoneBookEntry>()
        runCatching {
            context.contentResolver.query(
                Phone.CONTENT_URI,
                arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER),
                null, null, "${Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    rows += PhoneBookEntry(c.getString(0).orEmpty(), c.getString(1).orEmpty())
                }
            }
        }
        PhoneBookDedup.dedupe(rows)
    }

    companion object { const val PERMISSION = "android.permission.READ_CONTACTS" }
}
