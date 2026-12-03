package com.readawake.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.readawake.app.R
import com.readawake.app.data.KeepAwakeController
import com.readawake.app.data.KeepAwakeState
import com.readawake.app.service.KeepAwakeService

/**
 * Home screen widget displaying ReadAwake's live ON/OFF status and toggling
 * [KeepAwakeService] directly without launching the app.
 */
class ReadAwakeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val state = KeepAwakeController.getInstance(context.applicationContext).state.value
        updateWidgets(context, appWidgetManager, appWidgetIds, state)
    }

    companion object {
        private const val REQUEST_CODE_WIDGET_START = 3001
        private const val REQUEST_CODE_WIDGET_STOP = 3002

        fun updateAllWidgets(context: Context, state: KeepAwakeState) {
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
            val componentName = ComponentName(context, ReadAwakeWidgetProvider::class.java)
            val widgetIds = appWidgetManager.getAppWidgetIds(componentName)
            if (widgetIds.isNotEmpty()) {
                updateWidgets(context, appWidgetManager, widgetIds, state)
            }
        }

        private fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
            state: KeepAwakeState
        ) {
            val remoteViews = buildRemoteViews(context, state)
            appWidgetIds.forEach { widgetId ->
                appWidgetManager.updateAppWidget(widgetId, remoteViews)
            }
        }

        private fun buildRemoteViews(
            context: Context,
            state: KeepAwakeState
        ): RemoteViews {
            val isActive = state.isActive
            val clickPendingIntent = if (isActive) {
                PendingIntent.getService(
                    context,
                    REQUEST_CODE_WIDGET_STOP,
                    KeepAwakeService.createStopIntent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else {
                PendingIntent.getForegroundService(
                    context,
                    REQUEST_CODE_WIDGET_START,
                    KeepAwakeService.createWidgetToggleIntent(context),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }

            val backgroundRes = if (isActive) {
                R.drawable.widget_background_on
            } else {
                R.drawable.widget_background_off
            }
            val iconRes = if (isActive) {
                R.drawable.ic_widget_bulb_on
            } else {
                R.drawable.ic_widget_bulb_off
            }
            val statusTextRes = if (isActive) {
                R.string.widget_status_on
            } else {
                R.string.widget_status_off
            }
            val statusColorRes = if (isActive) {
                R.color.widget_on_fg
            } else {
                R.color.widget_off_fg
            }
            val contentDescriptionRes = if (isActive) {
                R.string.screen_awake_on
            } else {
                R.string.screen_awake_off
            }

            return RemoteViews(context.packageName, R.layout.widget_read_awake).apply {
                setInt(R.id.widget_root, "setBackgroundResource", backgroundRes)
                setImageViewResource(R.id.widget_icon, iconRes)
                setTextViewText(R.id.widget_status, context.getString(statusTextRes))
                setTextColor(R.id.widget_status, ContextCompat.getColor(context, statusColorRes))
                setContentDescription(R.id.widget_root, context.getString(contentDescriptionRes))
                setOnClickPendingIntent(R.id.widget_root, clickPendingIntent)
            }
        }
    }
}
