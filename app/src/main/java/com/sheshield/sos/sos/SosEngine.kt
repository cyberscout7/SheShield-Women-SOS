package com.sheshield.sos.sos

import android.content.Context
import android.util.Log
import com.sheshield.sos.core.CallTargetResolver
import com.sheshield.sos.core.GeoPoint
import com.sheshield.sos.core.SosMessageBuilder
import com.sheshield.sos.core.TriggerSource
import com.sheshield.sos.core.batteryPercent
import com.sheshield.sos.core.toMapsLink
import com.sheshield.sos.data.local.SosEventEntity
import com.sheshield.sos.data.repository.ContactRepository
import com.sheshield.sos.data.repository.HistoryRepository
import com.sheshield.sos.data.settings.SettingsRepository
import com.sheshield.sos.location.LocationTracker
import com.sheshield.sos.work.AlertSyncWorker

/**
 * The single place that knows "what happens when SOS fires".
 * Used by the foreground service, the widget/shortcut path and the safe-journey worker.
 *
 * Order matters: SMS first (works offline, highest delivery chance), then the call,
 * then the internet-dependent server sync (queued in WorkManager, retried when online).
 */
class SosEngine(
    private val context: Context,
    private val contacts: ContactRepository,
    private val history: HistoryRepository,
    private val settings: SettingsRepository,
    private val location: LocationTracker,
    private val sms: SmsSender,
    private val caller: EmergencyCaller,
) {

    data class SosResult(
        val eventId: Long,
        val location: GeoPoint?,
        val smsSent: Int,
        val smsFailed: Int,
        val called: Boolean,
        val calledNumber: String?,
        val noContacts: Boolean,
    )

    suspend fun trigger(source: TriggerSource, placeCall: Boolean = true): SosResult {
        val s = settings.current()
        sms.simChoice = s.simChoice
        val numbers = contacts.all().map { it.phone }

        // 1. Location - speed first: a fix from the last 2 min is used instantly;
        //    otherwise wait at most 5 s for GPS, then fall back to the last saved point.
        //    Live tracking sends a precise update moments later anyway.
        val point = location.recentLocation(maxAgeMillis = 120_000)
            ?: location.currentLocation(timeoutMillis = 5_000)
            ?: settings.currentLastLocation()
        point?.let { settings.saveLastLocation(it) }

        // 2. Log the event first so nothing is lost even if a later step crashes.
        val eventId = history.start(
            SosEventEntity(
                startedAt = System.currentTimeMillis(),
                source = source.name,
                latitude = point?.latitude,
                longitude = point?.longitude,
            )
        )

        // 3. SMS to every contact (offline-capable).
        val message = SosMessageBuilder.build(s.userName, s.messageTemplate, point, context.batteryPercent())
        val report = sms.sendToAll(numbers, message)

        // 4. Auto-call: primary emergency contact (default) or 112.
        val numberToCall = CallTargetResolver.resolve(s.callTarget, numbers, s.emergencyNumber)
        val called = placeCall && s.autoCall112 && caller.call(numberToCall, s.simChoice)

        history.get(eventId)?.let {
            history.update(it.copy(smsSent = report.sent, smsFailed = report.failed, smsError = report.error, called = called))
        }

        // 5. Server alert - WorkManager waits for network and retries with backoff.
        AlertSyncWorker.enqueue(context, eventId, numbers.size)

        Log.i(TAG, "SOS[$source] id=$eventId sms=${report.sent}/${numbers.size} call=$called loc=${point?.toMapsLink()}")
        return SosResult(eventId, point, report.sent, report.failed, called, numberToCall.takeIf { called }, numbers.isEmpty())
    }

    /** Periodic live-location SMS while SOS is active. */
    /** Live-location SMS to ALL contacts. [numbers] = cached list (falls back to the DB). */
    suspend fun sendLocationUpdate(point: GeoPoint, numbers: List<String> = emptyList()): SmsSender.Report {
        val s = settings.current()
        settings.saveLastLocation(point)
        val msg = SosMessageBuilder.build(s.userName, "", point, context.batteryPercent(), isUpdate = true)
            .replace(SosMessageBuilder.DEFAULT_TEMPLATE, "Still in danger, tracking live.")
        return sms.sendToAll(numbers.ifEmpty { contacts.all().map { it.phone } }, msg)
    }

    suspend fun cancel(notifyContacts: Boolean, numbers: List<String> = emptyList()) {
        val s = settings.current()
        history.closeAll()
        if (notifyContacts) sms.sendToAll(numbers.ifEmpty { contacts.all().map { it.phone } }, SosMessageBuilder.safeMessage(s.userName))
    }

    suspend fun markCalled(eventId: Long) {
        history.get(eventId)?.takeIf { !it.called }?.let { history.update(it.copy(called = true)) }
    }

    suspend fun attachAudio(eventId: Long, path: String) {
        history.get(eventId)?.let { history.update(it.copy(audioPath = path)) }
    }

    private companion object { const val TAG = "SosEngine" }
}
