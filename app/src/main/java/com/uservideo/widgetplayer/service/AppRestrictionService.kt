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

    private var serviceJob = SupervisorJob()
    private var serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)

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

            if (!isWithinFocusTime) {
                serviceJob.cancel()
                serviceJob = SupervisorJob()
                serviceScope = CoroutineScope(Dispatchers.Default + serviceJob)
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
            val collection = withContext(Dispatchers.IO) { db.collectionDao().getById(collectionId) }
                ?: return@launch
            val restrictedApps = collection.restrictedApps.split(";").filter { it.isNotEmpty() }.toSet()

            withContext(Dispatchers.Main) {
                val notification = createNotification("Focus Mode is active", collection.name)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }

            var lastNotifiedMinute = -1
            val usageStatsManager = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager

            while (isActive && System.currentTimeMillis() < endTime) {
                val now = System.currentTimeMillis()
                val timeLeftMs = (endTime - now).coerceAtLeast(0L)

                _focusState.value = FocusState(
                    collectionId = collectionId,
                    collectionName = collection.name,
                    endTime = endTime,
                    remainingMillis = timeLeftMs
                )

                if (restrictedApps.isNotEmpty()) {
                    val currentApp = withContext(Dispatchers.IO) {
                        getForegroundApp(usageStatsManager, now)
                    }
                    if (currentApp != null && restrictedApps.contains(currentApp) && currentApp != packageName) {
                        withContext(Dispatchers.Main) {
                            blockApp(collection.name, endTime)
                        }
                    }
                }

                // Only refresh the system notification when the minute readout changes
                val mins = (timeLeftMs / 60_000L).toInt() + 1
                if (mins != lastNotifiedMinute) {
                    lastNotifiedMinute = mins
                    updateNotification("Focus: ${collection.name} ($mins min left)", collection.name)
                }

                delay(1000L)
            }

            stopSelf()
        }
    }

    private fun getForegroundApp(usageStatsManager: UsageStatsManager, now: Long): String? {
        return try {
            val stats = usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                now - 5_000L,
                now
            )
            stats?.maxByOrNull { it.lastTimeUsed }?.packageName
        } catch (_: Exception) {
            null
        }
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
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Focus Mode Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(text: String, collectionName: String): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Focus Mode: $collectionName")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_lock)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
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
