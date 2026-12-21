package com.example.sync

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.CardinalApplication
import com.example.MainActivity
import com.example.R
import com.example.util.CardinalNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class CardinalSyncService : Service() {
  private val errorHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w(TAG, "Recovered service coroutine error: ${throwable.message}", throwable)
  }
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + errorHandler)
  private var pollingJob: Job? = null
  @Volatile private var promotedToForeground = false

  override fun onCreate() {
    super.onCreate()
    // NEVER call startForeground() blindly in onCreate() — on Android 14+/Samsung One UI
    // background restarts throw ForegroundServiceStartNotAllowedException.
    runCatching { CardinalNotificationHelper.ensureChannels(this) }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    // OS background restart after process kill/OOM/deep-sleep: exit immediately with START_NOT_STICKY
    // to eliminate endless "App keeps stopping" crash loops on Android 14-16 / One UI 6.1.
    if (intent == null) {
      stopSyncAndSelf(startId)
      return START_NOT_STICKY
    }
    if (intent.action == ACTION_STOP) {
      stopSyncAndSelf(startId)
      return START_NOT_STICKY
    }
    if (!promoteToForeground()) {
      stopSyncAndSelf(startId)
      return START_NOT_STICKY
    }
    val app = applicationContext as? CardinalApplication
    if (app == null || app.syncEngine.isForeground.value) {
      stopSyncAndSelf(startId)
      return START_NOT_STICKY
    }
    startBackgroundLoop(app, startId)
    return START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onTimeout(startId: Int, fgsType: Int) {
    Log.w(TAG, "FGS timeout reached (fgsType=$fgsType); stopping cleanly.")
    stopSyncAndSelf(startId)
  }

  override fun onDestroy() {
    pollingJob?.cancel()
    pollingJob = null
    if (promotedToForeground) {
      promotedToForeground = false
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
          stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
          @Suppress("DEPRECATION")
          stopForeground(true)
        }
      }
    }
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun promoteToForeground(): Boolean {
    if (!CardinalNotificationHelper.hasNotificationPermission(this)) {
      Log.w(TAG, "Notification permission not granted; skipping dataSync FGS promotion.")
      return false
    }
    return try {
      CardinalNotificationHelper.ensureChannels(this)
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
      promotedToForeground = true
      true
    } catch (t: Throwable) {
      Log.w(TAG, "startForeground failed safely: ${t.javaClass.simpleName}: ${t.message}", t)
      promotedToForeground = false
      false
    }
  }

  private fun stopSyncAndSelf(startId: Int? = null) {
    pollingJob?.cancel()
    pollingJob = null
    if (promotedToForeground) {
      promotedToForeground = false
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
          stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
          @Suppress("DEPRECATION")
          stopForeground(true)
        }
      }
    }
    runCatching {
      if (startId != null) stopSelf(startId) else stopSelf()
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

  private fun startBackgroundLoop(app: CardinalApplication, startId: Int) {
    if (pollingJob?.isActive == true) return
    val repo = app.repository
    val syncEngine = app.syncEngine

    pollingJob =
      serviceScope.launch {
        try {
          repo.hydrateTokenFromStorage()
          while (isActive) {
            val token = runCatching { repo.prefs.getToken() }.getOrNull()
            val bgEnabled = runCatching { repo.prefs.backgroundSyncEnabledFlow.first() }.getOrDefault(true)
            if (token.isNullOrBlank() || !bgEnabled) {
              stopSyncAndSelf(startId)
              break
            }
            if (!syncEngine.isForeground.value) {
              try {
                syncEngine.performSyncTick()
              } catch (ce: CancellationException) {
                throw ce
              } catch (t: Throwable) {
                Log.w(TAG, "Background sync tick error ignored: ${t.message}")
              }
            }
            delay(syncEngine.nextDelayMs(baseMs = 4000L, maxMs = 60_000L))
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (t: Throwable) {
          Log.w(TAG, "Background loop exited safely: ${t.message}", t)
          stopSyncAndSelf(startId)
        }
      }
  }

  companion object {
    const val ACTION_STOP = "com.example.sync.ACTION_STOP"
    private const val NOTIFICATION_ID_SYNC = 91001
    private const val TAG = "CardinalSyncService"
  }
}
