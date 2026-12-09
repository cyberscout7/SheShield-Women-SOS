package com.sheshield.sos.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sheshield.sos.appContainer
import com.sheshield.sos.core.TriggerSource
import com.sheshield.sos.data.settings.JourneyState
import com.sheshield.sos.service.NotificationHelper
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * "Safe Journey" (inspired by T-Safe's ride monitoring): the user sets an
 * expected arrival time. If she hasn't tapped "I reached safely" by then,
 * this worker fires and sends an SOS SMS with the last known location.
 * A reminder worker warns 5 minutes before the deadline.
 */
class SafeJourneyWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        val journey = container.settings.journey.first()
        if (!journey.active) return Result.success()

        if (inputData.getBoolean(KEY_REMINDER, false)) {
            NotificationHelper.info(
                applicationContext,
                "Reached ${journey.destination.ifBlank { "safely" }}?",
                "Tap to check in. SOS will be sent automatically in 5 minutes.",
            )
            return Result.success()
        }

        // Full SOS (siren, calls, live tracking) if the service may start; otherwise SMS + call directly.
        val started = com.sheshield.sos.service.SafetyService.send(
            applicationContext, com.sheshield.sos.service.SafetyService.ACTION_TRIGGER_SOS, TriggerSource.SAFE_JOURNEY,
        )
        if (!started) container.sosEngine.trigger(TriggerSource.SAFE_JOURNEY, placeCall = true)
        container.settings.setJourney(journey.copy(active = false))
        NotificationHelper.info(applicationContext, "SOS sent", "You missed your safe-journey check-in. Contacts were alerted.")
        return Result.success()
    }

    companion object {
        private const val KEY_REMINDER = "reminder"
        private const val WORK_DEADLINE = "journey_deadline"
        private const val WORK_REMINDER = "journey_reminder"

        fun schedule(context: Context, deadlineMillis: Long) {
            val wm = WorkManager.getInstance(context)
            val delay = (deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0)
            wm.enqueueUniqueWork(
                WORK_DEADLINE, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<SafeJourneyWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
            )
            val reminderDelay = delay - TimeUnit.MINUTES.toMillis(5)
            if (reminderDelay > 0) {
                wm.enqueueUniqueWork(
                    WORK_REMINDER, ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<SafeJourneyWorker>()
                        .setInitialDelay(reminderDelay, TimeUnit.MILLISECONDS)
                        .setInputData(androidx.work.workDataOf(KEY_REMINDER to true))
                        .build(),
                )
            }
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).apply {
                cancelUniqueWork(WORK_DEADLINE)
                cancelUniqueWork(WORK_REMINDER)
            }
        }

        fun inactive() = JourneyState(active = false, destination = "", deadlineMillis = 0)
    }
}
