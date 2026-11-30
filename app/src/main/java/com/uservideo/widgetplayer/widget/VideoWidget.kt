package com.uservideo.widgetplayer.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.uservideo.widgetplayer.MainActivity
import com.uservideo.widgetplayer.R
import com.uservideo.widgetplayer.data.AppDatabase
import com.uservideo.widgetplayer.player.PopupPlayerActivity
import com.uservideo.widgetplayer.util.IconRenderer

val COLLECTION_ID_KEY = longPreferencesKey("collection_id")

class VideoWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val collectionId = prefs[COLLECTION_ID_KEY] ?: -1L
            
            var name by remember { mutableStateOf(if (collectionId == -1L) "Setup" else "...") }
            var colorInt by remember { mutableStateOf(0xFF9E9E9E.toInt()) }
            var iconName by remember { mutableStateOf("Movie") }
            
            LaunchedEffect(collectionId) {
                if (collectionId != -1L) {
                    val db = AppDatabase.get(context)
                    val col = db.collectionDao().getById(collectionId)
                    col?.let {
                        name = it.name
                        colorInt = it.color
                        iconName = it.iconName
                    }
                }
            }

            WidgetContent(context, collectionId, name, colorInt, iconName)
        }
    }

    @Composable
    private fun WidgetContent(context: Context, collectionId: Long, name: String, colorInt: Int, iconName: String) {
        val intent = if (collectionId == -1L) {
            Intent(context, MainActivity::class.java)
        } else {
            Intent(context, PopupPlayerActivity::class.java).apply {
                putExtra(PopupPlayerActivity.EXTRA_COLLECTION_ID, collectionId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        }

        val iconColor = Color(colorInt)
        val drawableId = if (collectionId == -1L) R.drawable.ic_settings else IconRenderer.getDrawableIdForIcon(iconName)

        Column(
            modifier = GlanceModifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .size(54.dp)
                    .background(Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                // Circular background with collection color
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(ColorProvider(iconColor.copy(alpha = 0.15f)))
                        .cornerRadius(27.dp)
                ) {}
                
                // Centered icon from standard assets
                Image(
                    provider = ImageProvider(drawableId),
                    contentDescription = null,
                    modifier = GlanceModifier
                        .size(32.dp)
                        .clickable(actionStartActivity(intent)),
                    colorFilter = ColorFilter.tint(ColorProvider(iconColor))
                )
            }
            
            Spacer(modifier = GlanceModifier.height(4.dp))
            
            Text(
                text = name,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                ),
                maxLines = 1
            )
        }
    }
}
