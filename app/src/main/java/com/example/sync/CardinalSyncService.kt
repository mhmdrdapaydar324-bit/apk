package com.example.sync

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.CardinalApplication
import com.example.MainActivity
import com.example.R
import com.example.util.CardinalNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class CardinalSyncService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var pollingJob: Job? = null

  override fun onCreate() {
    super.onCreate()
    CardinalNotificationHelper.ensureChannels(this)
    promoteToForeground()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    promoteToForeground()
    startBackgroundLoop()
    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onTimeout(startId: Int, fgsType: Int) {
    stopSelf()
  }

  override fun onDestroy() {
    pollingJob?.cancel()
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun promoteToForeground() {
    val notification = buildSilentStatusNotification()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID_SYNC,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
      )
    } else {
      startForeground(NOTIFICATION_ID_SYNC, notification)
    }
  }

  private fun buildSilentStatusNotification(): Notification {
    val openIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    return NotificationCompat.Builder(this, CardinalNotificationHelper.CHANNEL_SYNC_STATUS)
      .setSmallIcon(R.drawable.ic_notification_cardinal)
      .setContentTitle("کاردینال")
      .setContentText("دریافت اعلان پیام‌های جدید فعال است")
      .setPriority(NotificationCompat.PRIORITY_MIN)
      .setSilent(true)
      .setOngoing(true)
      .setShowWhen(false)
      .setContentIntent(pendingIntent)
      .build()
  }

  private fun startBackgroundLoop() {
    if (pollingJob?.isActive == true) return
    val app = applicationContext as? CardinalApplication ?: return
    val repo = app.repository
    val syncEngine = app.syncEngine

    pollingJob =
      serviceScope.launch {
        repo.hydrateTokenFromStorage()
        while (isActive) {
          val token = repo.prefs.getToken()
          if (token.isNullOrBlank()) {
            stopSelf()
            break
          }
          if (!syncEngine.isForeground.value) {
            syncEngine.performSyncTick()
          }
          delay(4000L)
        }
      }
  }

  companion object {
    private const val NOTIFICATION_ID_SYNC = 91001
  }
}
