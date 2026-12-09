package com.sheshield.sos.work

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sheshield.sos.R
import com.sheshield.sos.core.immutableFlag
import com.sheshield.sos.service.NotificationHelper
import com.sheshield.sos.ui.FakeCallActivity
import java.util.concurrent.TimeUnit

/**
 * Fake incoming call after a delay. Android 10+ blocks activity starts from the
 * background, so we use a full-screen-intent notification (how real dialers work).
 */
class FakeCallWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val name = inputData.getString(KEY_NAME) ?: "Mom"
        val intent = Intent(applicationContext, FakeCallActivity::class.java)
            .putExtra(FakeCallActivity.EXTRA_CALLER, name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(applicationContext, 7, intent, PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag)

        val notification = NotificationCompat.Builder(applicationContext, NotificationHelper.CHANNEL_FAKE_CALL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(name)
            .setContentText("Incoming call")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setTimeoutAfter(45_000)
            .build()
        NotificationHelper.notifyIfAllowed(applicationContext, NotificationHelper.ID_FAKE_CALL, notification)
        return Result.success()
    }

    companion object {
        private const val KEY_NAME = "name"

        fun schedule(context: Context, callerName: String, delaySeconds: Long) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "fake_call", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<FakeCallWorker>()
                    .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                    .setInputData(workDataOf(KEY_NAME to callerName))
                    .build(),
            )
        }
    }
}
