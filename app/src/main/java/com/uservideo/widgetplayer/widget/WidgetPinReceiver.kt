package com.uservideo.widgetplayer.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives the callback from the launcher after the user confirms pinning a widget via
 * AppWidgetManager.requestPinAppWidget(), and automatically binds that new widget instance
 * to the chosen collection so it works immediately.
 */
class WidgetPinReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_COLLECTION_ID = "extra_pin_collection_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )
        val collectionId = intent.getLongExtra(EXTRA_COLLECTION_ID, -1L)

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || collectionId < 0L) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
                updateAppWidgetState(appContext, glanceId) { prefs ->
                    prefs[COLLECTION_ID_KEY] = collectionId
                }
                VideoWidget().update(appContext, glanceId)
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
