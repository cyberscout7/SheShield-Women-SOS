package com.sheshield.sos.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sheshield.sos.appContainer
import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.Outcome
import com.sheshield.sos.core.batteryPercent
import com.sheshield.sos.core.toMapsLink
import com.sheshield.sos.data.remote.dto.SosAlertRequest
import java.util.concurrent.TimeUnit

/**
 * SYLLABUS: WorkManager + Retrofit. Posts the SOS event as JSON to the alert server.
 * Constraint = network connected, so when the phone is offline the job simply waits
 * and runs as soon as connectivity returns; HTTP failures retry with exponential backoff.
 */
class AlertSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        val eventId = inputData.getLong(KEY_EVENT_ID, -1)
        val event = container.history.get(eventId) ?: return Result.failure()
        val settings = container.settings.current()
        if (settings.serverUrl.isBlank()) return Result.success()

        val point = if (event.latitude != null && event.longitude != null) GeoPoint(event.latitude, event.longitude) else null
        val request = SosAlertRequest(
            eventId = event.id,
            userName = settings.userName,
            source = event.source,
            latitude = event.latitude,
            longitude = event.longitude,
            mapsLink = point?.toMapsLink(),
            battery = applicationContext.batteryPercent(),
            timestamp = event.startedAt,
            contactsNotified = inputData.getInt(KEY_CONTACTS, 0),
        )
        return when (container.remote.sendAlert(settings.serverUrl, request)) {
            is Outcome.Success -> {
                container.history.update(event.copy(syncedToServer = true))
                Result.success()
            }
            is Outcome.Failure -> if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val KEY_EVENT_ID = "event_id"
        private const val KEY_CONTACTS = "contacts"
        private const val MAX_ATTEMPTS = 6

        fun enqueue(context: Context, eventId: Long, contactsNotified: Int) {
            val request = OneTimeWorkRequestBuilder<AlertSyncWorker>()
                .setInputData(workDataOf(KEY_EVENT_ID to eventId, KEY_CONTACTS to contactsNotified))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag("alert_sync")
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("alert_sync_$eventId", ExistingWorkPolicy.KEEP, request)
        }
    }
}
