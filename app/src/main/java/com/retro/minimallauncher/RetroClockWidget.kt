package com.retro.minimallauncher

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import kotlin.math.roundToInt

class RetroClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) { appWidgetIds.forEach { update(context,manager,it) } }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) { update(context,manager,id) }
    companion object {
        fun refresh(context: Context) { val manager = AppWidgetManager.getInstance(context); manager.getAppWidgetIds(ComponentName(context,RetroClockWidget::class.java)).forEach { update(context,manager,it) } }
        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val prefs = context.getSharedPreferences("retro_launcher_prefs",Context.MODE_PRIVATE)
            val options = manager.getAppWidgetOptions(id)
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180).coerceAtLeast(1).toFloat()
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 390).coerceAtLeast(1).toFloat()
            val views = RemoteViews(context.packageName,R.layout.retro_clock_widget)
            val imageWidth = minOf(width,height*720f/1560f); val imageHeight = imageWidth*1560f/720f
            val x = (width-imageWidth)/2; val y = (height-imageHeight)/2
            val density = context.resources.displayMetrics.density
            fun px(dp: Float) = (dp*density).roundToInt().coerceAtLeast(0)
            views.setViewPadding(R.id.retro_widget_overlay,px(x+imageWidth*.075f),px(y+imageHeight*.09f),px(x+imageWidth*.075f),px(y+imageHeight*.49f))
            val mode = prefs.getString("widget_mode","Clock only")
            val multiplier = when(prefs.getString("clock_size","Normal")) { "Large" -> 1.2f; "Small" -> .75f; else -> 1f }
            views.setTextViewTextSize(R.id.retro_clock_time,TypedValue.COMPLEX_UNIT_SP,(imageWidth*.18f*multiplier).coerceIn(10f,90f))
            views.setTextViewTextSize(R.id.retro_clock_standard,TypedValue.COMPLEX_UNIT_SP,(imageWidth*.18f*multiplier).coerceIn(10f,90f))
            val standard = prefs.getString("clock_font","Pixel") == "Standard"
            views.setViewVisibility(R.id.retro_clock_standard,if(standard) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.retro_clock_time,if(standard) View.GONE else View.VISIBLE)
            views.setTextViewTextSize(R.id.retro_clock_date,TypedValue.COMPLEX_UNIT_SP,(imageWidth*.065f).coerceIn(8f,24f))
            val color = RetroExtras.color(prefs.getString("clock_color","White")); views.setTextColor(R.id.retro_clock_time,color); views.setTextColor(R.id.retro_clock_date,color); views.setTextColor(R.id.retro_clock_standard,color)
            views.setViewVisibility(R.id.retro_clock_date,if(mode == "Clock only") View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.retro_widget_status,if(mode == "Classic display") View.VISIBLE else View.GONE)
            val summary = NotificationSummaryStore.summary
            val status = if(prefs.getBoolean("indicators",false) && summary.connected) "Messages ${summary.messageCount} · Missed ${summary.missedCallCount}" else "RETRO"
            views.setTextViewText(R.id.retro_widget_status,status)
            views.setOnClickPendingIntent(R.id.retro_widget_root,PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            manager.updateAppWidget(id,views)
        }
    }
}
