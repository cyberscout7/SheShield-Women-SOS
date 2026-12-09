package com.sheshield.sos.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {
    /** SYLLABUS: Flow - Room re-emits automatically whenever the table changes. */
    @Query("SELECT * FROM contacts ORDER BY isPrimary DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM contacts ORDER BY isPrimary DESC")
    suspend fun getAll(): List<ContactEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(contact: ContactEntity): Long

    @Update
    suspend fun update(contact: ContactEntity)

    @Delete
    suspend fun delete(contact: ContactEntity)

    @Query("UPDATE contacts SET isPrimary = (id = :id)")
    suspend fun setPrimary(id: Long)

    @Query("SELECT COUNT(*) FROM contacts WHERE phone = :phone")
    suspend fun countWithPhone(phone: String): Int

    @Query("SELECT COUNT(*) FROM contacts")
    suspend fun count(): Int
}

@Dao
interface SosEventDao {
    @Query("SELECT * FROM sos_events ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<SosEventEntity>>

    @Query("SELECT * FROM sos_events WHERE id = :id")
    suspend fun get(id: Long): SosEventEntity?

    @Insert
    suspend fun insert(event: SosEventEntity): Long

    @Update
    suspend fun update(event: SosEventEntity)

    @Query("UPDATE sos_events SET endedAt = :endedAt WHERE endedAt IS NULL")
    suspend fun closeOpenEvents(endedAt: Long)

    @Query("SELECT * FROM sos_events WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun latestOpen(): SosEventEntity?

    @Query("UPDATE sos_events SET mediaPaths = :paths WHERE id = :id")
    suspend fun setMedia(id: Long, paths: String)

    @Query("DELETE FROM sos_events")
    suspend fun clear()
}
