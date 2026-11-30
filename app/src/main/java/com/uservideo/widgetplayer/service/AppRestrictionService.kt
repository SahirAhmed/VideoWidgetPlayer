package com.uservideo.widgetplayer.service

import android.app.*
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import androidx.core.app.NotificationCompat
import com.uservideo.widgetplayer.MainActivity
import com.uservideo.widgetplayer.R
import com.uservideo.widgetplayer.data.AppDatabase
import com.uservideo.widgetplayer.player.AccessDeniedActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class AppRestrictionService : Service() {

    private var serviceJob = Job()
    private var serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    
    private val CHANNEL_ID = "restriction_service_channel"
    private val NOTIFICATION_ID = 888

    companion object {
        private val _focusState = MutableStateFlow<FocusState?>(null)
        val focusState: StateFlow<FocusState?> = _focusState

        fun stopFocusMode(context: Context) {
            val intent = Intent(context, AppRestrictionService::class.java)
            context.stopService(intent)
        }
    }

    data class FocusState(
        val collectionId: Long,
        val collectionName: String,
        val endTime: Long,
        val remainingMillis: Long
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val collectionId = intent?.getLongExtra("collection_id", -1L) ?: -1L
        val durationMins = intent?.getIntExtra("duration_mins", 10) ?: 10
        
        if (collectionId != -1L) {
            val now = System.currentTimeMillis()
            val currentState = _focusState.value
            val isWithinFocusTime = currentState != null && currentState.endTime > now

            if (isWithinFocusTime) {
                // Within time frame of the first click: do not start another timer, wait for the first to finish.
            } else {
                // Outside focus time: restart timer
                serviceJob.cancel()
                serviceJob = Job()
                serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
                val endTime = now + (durationMins * 60 * 1000L)
                startRestrictionTimer(collectionId, endTime)
            }
        } else {
            stopSelf()
        }
        
        return START_NOT_STICKY
    }

    private fun startRestrictionTimer(collectionId: Long, endTime: Long) {
        serviceScope.launch {
            val db = AppDatabase.get(this@AppRestrictionService)
            val collection = db.collectionDao().getById(collectionId) ?: return@launch
            val restrictedApps = collection.restrictedApps.split(";").filter { it.isNotEmpty() }.toSet()
            
            val notification = createNotification("Focus Mode is active", collection.name)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            while (System.currentTimeMillis() < endTime) {
                val currentApp = getForegroundApp()
                val timeLeftMs = endTime - System.currentTimeMillis()
                
                _focusState.value = FocusState(
                    collectionId = collectionId,
                    collectionName = collection.name,
                    endTime = endTime,
                    remainingMillis = timeLeftMs
                )

                if (restrictedApps.contains(currentApp) && currentApp != packageName) {
                    blockApp(collection.name, endTime)
                }
                
                val mins = (timeLeftMs / (60 * 1000L)).toInt() + 1
                updateNotification("Focus: ${collection.name} ($mins mins left)", collection.name)
                delay(700) 
            }
            
            stopSelf()
        }
    }

    private fun getForegroundApp(): String? {
        val usageStatsManager = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val time = System.currentTimeMillis()
        val stats = usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, time - 1000 * 5, time)
        return stats?.maxByOrNull { it.lastTimeUsed }?.packageName
    }

    private fun blockApp(collectionName: String, endTime: Long) {
        val intent = Intent(this, AccessDeniedActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("collection_name", collectionName)
            putExtra("end_time", endTime)
        }
        startActivity(intent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(CHANNEL_ID, "Focus Mode Service", NotificationManager.IMPORTANCE_LOW)
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(text: String, collectionName: String): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Focus Mode: $collectionName")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_lock)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateNotification(text: String, collectionName: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, createNotification(text, collectionName))
    }

    override fun onDestroy() {
        super.onDestroy()
        _focusState.value = null
        serviceJob.cancel()
    }
}
