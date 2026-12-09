package com.sheshield.sos.data.repository

import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.Outcome
import com.sheshield.sos.core.PhoneValidator
import com.sheshield.sos.core.outcomeOf
import com.sheshield.sos.data.local.ContactDao
import com.sheshield.sos.data.local.ContactEntity
import com.sheshield.sos.data.local.SosEventDao
import com.sheshield.sos.data.local.SosEventEntity
import com.sheshield.sos.data.remote.AlertApi
import com.sheshield.sos.data.remote.GeocodeApi
import com.sheshield.sos.data.remote.dto.SosAlertRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * SYLLABUS: Repository pattern (the "M" in MVVM) + Generics.
 * ViewModels talk to this interface, so tests can pass a fake implementation.
 */
interface ContactRepository {
    val contacts: Flow<List<ContactEntity>>
    suspend fun all(): List<ContactEntity>
    suspend fun add(name: String, phone: String, relation: String): Outcome<Long>
    suspend fun delete(contact: ContactEntity)
    suspend fun makePrimary(contact: ContactEntity)
}

class RoomContactRepository(private val dao: ContactDao) : ContactRepository {
    override val contacts: Flow<List<ContactEntity>> = dao.observeAll()

    override suspend fun all() = dao.getAll()

    override suspend fun add(name: String, phone: String, relation: String): Outcome<Long> {
        if (name.isBlank()) return Outcome.Failure("Name is required")
        if (!PhoneValidator.isValid(phone)) return Outcome.Failure("Enter a valid mobile number")
        val normalized = PhoneValidator.normalize(phone)
        if (dao.countWithPhone(normalized) > 0) return Outcome.Failure("${name.trim()} is already in your emergency contacts")
        if (dao.count() >= MAX_CONTACTS) return Outcome.Failure("You can save up to $MAX_CONTACTS contacts")
        return outcomeOf {
            dao.insert(
                ContactEntity(
                    name = name.trim(),
                    phone = normalized,
                    relation = relation.trim(),
                    isPrimary = dao.count() == 0,
                )
            )
        }
    }

    override suspend fun delete(contact: ContactEntity) = dao.delete(contact)
    override suspend fun makePrimary(contact: ContactEntity) = dao.setPrimary(contact.id)

    companion object { const val MAX_CONTACTS = 10 }
}

class HistoryRepository(private val dao: SosEventDao) {
    val events: Flow<List<SosEventEntity>> = dao.observeAll()
    suspend fun start(event: SosEventEntity): Long = dao.insert(event)
    suspend fun get(id: Long) = dao.get(id)
    suspend fun update(event: SosEventEntity) = dao.update(event)
    suspend fun latestOpen() = dao.latestOpen()
    suspend fun closeAll(now: Long = System.currentTimeMillis()) = dao.closeOpenEvents(now)
    suspend fun clear() = dao.clear()
    suspend fun setMedia(id: Long, paths: List<String>) = dao.setMedia(id, paths.joinToString("|"))
}

class RemoteRepository(private val alertApi: AlertApi, private val geocodeApi: GeocodeApi) {

    /** Switches to the IO dispatcher; network calls never block the main thread. */
    suspend fun sendAlert(url: String, request: SosAlertRequest): Outcome<Int> = withContext(Dispatchers.IO) {
        outcomeOf {
            val response = alertApi.sendAlert(url, request)
            if (!response.isSuccessful) error("Server returned HTTP ${response.code()}")
            response.code()
        }
    }

    suspend fun addressFor(point: GeoPoint): Outcome<String> = withContext(Dispatchers.IO) {
        outcomeOf {
            val response = withTimeoutOrNull(8_000) { geocodeApi.reverse(point.latitude, point.longitude) }
                ?: error("Address lookup timed out")
            response.shortAddress() ?: error("No address found")
        }
    }
}
