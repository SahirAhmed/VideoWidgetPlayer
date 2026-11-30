package com.uservideo.widgetplayer.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** Standard boilerplate that connects the AppWidgetProvider system to our Glance widget */
class VideoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VideoWidget()
}
