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
import com.sheshield.sos.data.remote.NetworkModule
import com.sheshield.sos.sos.EvidenceShare
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Uploads photo / video / audio evidence to the alert server as multipart/form-data.
 * Waits for internet (constraint) and retries with backoff, so evidence captured
 * offline is delivered automatically once the phone is back online.
 */
class EvidenceUploadWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        val eventId = inputData.getLong(KEY_EVENT_ID, -1)
        val event = container.history.get(eventId) ?: return Result.failure()
        val url = container.settings.current().serverUrl
        if (url.isBlank()) return Result.success()

        val files = EvidenceShare.files(listOfNotNull(event.mediaPaths, event.audioPath).joinToString("|"))
        if (files.isEmpty()) return Result.success()

        val parts = files.map { f ->
            MultipartBody.Part.createFormData("files", f.name, f.asRequestBody(EvidenceShare.mimeOf(f).toMediaType()))
        }
        return try {
            val response = NetworkModule.evidenceApi.upload(url, eventId.toString().toRequestBody("text/plain".toMediaType()), parts)
            response.body()?.close()
            if (response.isSuccessful) Result.success() else retryOrFail()
        } catch (e: Exception) {
            retryOrFail()
        }
    }

    private fun retryOrFail() = if (runAttemptCount < 5) Result.retry() else Result.failure()

    companion object {
        private const val KEY_EVENT_ID = "event_id"

        fun enqueue(context: Context, eventId: Long) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "evidence_$eventId", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<EvidenceUploadWorker>()
                    .setInputData(workDataOf(KEY_EVENT_ID to eventId))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                    .build(),
            )
        }
    }
}
