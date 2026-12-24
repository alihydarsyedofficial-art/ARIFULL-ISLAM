package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

/**
 * #49 Lightweight Android Home Screen Widget with instant launcher shortcuts.
 */
class TubeQuickWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_tube)

            fun launchIntent(requestCode: Int, targetTab: String): PendingIntent {
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_WIDGET_TAB, targetTab)
                }
                return PendingIntent.getActivity(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

            views.setOnClickPendingIntent(R.id.widget_btn_home, launchIntent(101, "EXPLORE"))
            views.setOnClickPendingIntent(R.id.widget_btn_queue, launchIntent(102, "QUEUE"))
            views.setOnClickPendingIntent(R.id.widget_btn_offline, launchIntent(103, "OFFLINE"))

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    companion object {
        const val EXTRA_WIDGET_TAB = "com.example.extra.WIDGET_TAB"
    }
}
