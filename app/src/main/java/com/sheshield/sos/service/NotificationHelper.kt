package com.sheshield.sos.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.sheshield.sos.R
import com.sheshield.sos.core.PermissionPolicy
import com.sheshield.sos.core.hasPermission
import com.sheshield.sos.core.immutableFlag
import com.sheshield.sos.ui.MainActivity

object NotificationHelper {

    const val CHANNEL_GUARDIAN = "guardian"
    const val CHANNEL_SOS = "sos_alert"
    const val CHANNEL_FAKE_CALL = "fake_call"
    const val CHANNEL_INFO = "info"

    const val ID_SERVICE = 1001
    const val ID_FAKE_CALL = 1002
    const val ID_INFO = 1003
    const val ID_SMS_FALLBACK = 1009
    const val ID_EVIDENCE = 1004

    /** Channels exist only on API 26+; on 23-25 this is a no-op (priority is used instead). */
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        listOf(
            NotificationChannel(CHANNEL_GUARDIAN, "Guardian mode", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while shake / power-button SOS detection is running"
            },
            NotificationChannel(CHANNEL_SOS, "Active SOS", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Live status while an SOS is in progress"
                enableVibration(true)
            },
            NotificationChannel(CHANNEL_FAKE_CALL, "Fake call", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Fake incoming call to help you exit an uncomfortable situation"
            },
            NotificationChannel(CHANNEL_INFO, "Reminders", NotificationManager.IMPORTANCE_DEFAULT),
        ).forEach(nm::createNotificationChannel)
    }

    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
    )

    private fun serviceAction(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            context, requestCode,
            Intent(context, SafetyService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
        )

    fun guardian(context: Context, shake: Boolean, power: Boolean): Notification {
        val triggers = listOfNotNull("shake".takeIf { shake }, "power button x${SafetyService.POWER_PRESSES}".takeIf { power })
            .joinToString(" / ").ifEmpty { "SOS button" }
        return NotificationCompat.Builder(context, CHANNEL_GUARDIAN)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Guardian mode is ON")
            .setContentText("SOS via $triggers")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent(context))
            .addAction(0, "SEND SOS", serviceAction(context, SafetyService.ACTION_TRIGGER_SOS, 1))
            .addAction(0, "Turn off", serviceAction(context, SafetyService.ACTION_STOP, 2))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun sosActive(context: Context, text: String): Notification =
        NotificationCompat.Builder(context, CHANNEL_SOS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("SOS ACTIVE - sharing live location")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setColor(0xFFD32F2F.toInt())
            .setColorized(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent(context))
            .addAction(0, "I'M SAFE", serviceAction(context, SafetyService.ACTION_CANCEL_SOS, 3))
            .addAction(0, "Stop siren", serviceAction(context, SafetyService.ACTION_STOP_SIREN, 4))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    /** Posts a notification only if allowed (POST_NOTIFICATIONS is a runtime permission on 33+). */
    @SuppressLint("MissingPermission")
    fun notifyIfAllowed(context: Context, id: Int, notification: Notification) {
        val allowed = Build.VERSION.SDK_INT < 33 || context.hasPermission(PermissionPolicy.POST_NOTIFICATIONS)
        if (allowed) NotificationManagerCompat.from(context).notify(id, notification)
    }

    /** One tap -> share sheet (WhatsApp / MMS / email) with all photos and the video. */
    fun evidenceReady(context: Context, files: List<java.io.File>, contacts: List<Pair<String, String>>, text: String) {
        val photos = files.count { it.extension == "jpg" }
        val videos = files.count { it.extension == "mp4" }
        val share = PendingIntent.getActivity(
            context, 5,
            com.sheshield.sos.sos.EvidenceShare.shareIntent(context, files, text),
            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
        )
        notifyIfAllowed(
            context, ID_EVIDENCE,
            NotificationCompat.Builder(context, CHANNEL_SOS)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Evidence captured: $photos photo(s), $videos video")
                .setContentText("Saved in SOS History. Tap a contact to send on WhatsApp.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(share)
                .apply {
                    // One "WhatsApp <name>" button per contact (max 2 fit next to Share).
                    contacts.take(2).forEachIndexed { i, (name, phone) ->
                        val wa = PendingIntent.getActivity(
                            context, 20 + i,
                            com.sheshield.sos.sos.EvidenceShare.whatsAppIntent(context, files, phone, text),
                            PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag,
                        )
                        addAction(0, "WhatsApp ${name.take(12)}", wa)
                    }
                }
                .addAction(0, "SHARE", share)
                .setAutoCancel(true)
                .build(),
        )
    }

    /** High-priority "tap to send SOS SMS" when the app can't send SMS by itself. */
    fun smsFallback(context: Context, composer: Intent) = notifyIfAllowed(
        context, ID_SMS_FALLBACK,
        NotificationCompat.Builder(context, CHANNEL_SOS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Tap to send SOS SMS")
            .setContentText("SMS app is ready with all contacts and your location. Just tap Send.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, 41, composer, PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag))
            .build(),
    )

    fun info(context: Context, title: String, text: String) = notifyIfAllowed(
        context, ID_INFO,
        NotificationCompat.Builder(context, CHANNEL_INFO)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build(),
    )
}
