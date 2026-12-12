package com.retro.minimallauncher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

class RetroClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        // TextClock updates in the host and needs no scheduled update from this provider.
        val clock = RemoteViews(context.packageName, R.layout.retro_clock_widget)
        manager.updateAppWidget(appWidgetIds, clock)
    }
}
