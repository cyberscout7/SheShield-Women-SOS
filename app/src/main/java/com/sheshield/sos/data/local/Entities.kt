package com.sheshield.sos.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "contacts", indices = [Index(value = ["phone"], unique = true)])
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val relation: String = "",
    val isPrimary: Boolean = false,
)

@Entity(tableName = "sos_events")
data class SosEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val source: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val smsSent: Int = 0,
    val smsFailed: Int = 0,
    /** Why SMS failed (shown in History), null when all were sent. */
    val smsError: String? = null,
    val called: Boolean = false,
    val audioPath: String? = null,
    /** Photo / video evidence file paths, separated by '|'. */
    val mediaPaths: String = "",
    val syncedToServer: Boolean = false,
)
