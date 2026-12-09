package com.sheshield.sos.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.sheshield.sos.R
import com.sheshield.sos.core.immutableFlag
import com.sheshield.sos.ui.MainActivity

/**
 * 1x1 home-screen SOS widget. Tapping it opens the app straight into the SOS
 * countdown (an activity is in the foreground, so location + mic access are allowed).
 */
class SosWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_TRIGGER_SOS)
            .putExtra(MainActivity.EXTRA_FROM_WIDGET, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(context, 42, intent, PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_sos).apply {
                setOnClickPendingIntent(R.id.widget_sos_button, pi)
            }
            manager.updateAppWidget(id, views)
        }
    }
}
