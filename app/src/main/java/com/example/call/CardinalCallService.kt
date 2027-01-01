package com.example.call

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.CardinalApplication
import com.example.MainActivity
import com.example.R

class CardinalCallService : Service() {
  companion object {
    const val CHANNEL_ID = "cardinal_calls"
    const val NOTIFICATION_ID = 7401
    const val ACTION_START = "com.example.call.START"
    const val ACTION_UPDATE = "com.example.call.UPDATE"
    const val ACTION_STOP = "com.example.call.STOP"
    const val ACTION_HANGUP = "com.example.call.HANGUP"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_SUBTITLE = "extra_subtitle"
    const val EXTRA_VIDEO_ON = "extra_video_on"

    fun startOrUpdate(context: Context, title: String, subtitle: String, isVideoOn: Boolean) {
      val intent =
        Intent(context, CardinalCallService::class.java).apply {
          action = ACTION_START
          putExtra(EXTRA_TITLE, title)
          putExtra(EXTRA_SUBTITLE, subtitle)
          putExtra(EXTRA_VIDEO_ON, isVideoOn)
        }
      runCatching {
        ContextCompat.startForegroundService(context, intent)
      }.onFailure {
        runCatching { context.startService(intent) }
      }
    }

    fun stop(context: Context) {
      val intent =
        Intent(context, CardinalCallService::class.java).apply {
          action = ACTION_STOP
        }
      runCatching { context.stopService(intent) }
    }
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    ensureChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent == null) {
      stopForegroundCompat()
      stopSelf(startId)
      return START_NOT_STICKY
    }
    when (intent.action) {
      ACTION_STOP -> {
        stopForegroundCompat()
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_HANGUP -> {
        (application as? CardinalApplication)?.callManager?.leaveCall(endForAll = false)
        stopForegroundCompat()
        stopSelf()
        return START_NOT_STICKY
      }
      else -> {
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "تماس کاردینال" }
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty().ifBlank { "تماس در حال انجام" }
        val isVideoOn = intent.getBooleanExtra(EXTRA_VIDEO_ON, false)
        val notification = buildNotification(title, subtitle)
        val serviceType = resolveServiceType(isVideoOn)
        runCatching {
          ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        }.onFailure {
          runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
              )
            } else {
              startForeground(NOTIFICATION_ID, notification)
            }
          }
        }
      }
    }
    return START_NOT_STICKY
  }

  private fun resolveServiceType(isVideoOn: Boolean): Int {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
    val hasMic =
      ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val hasCamera =
      isVideoOn &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      var type = 0
      if (hasMic) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
      if (hasCamera) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
      if (type != 0) return type
    }
    return 0
  }

  private fun ensureChannel() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        "تماس‌های صوتی و تصویری",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "نمایش وضعیت تماس‌های در حال انجام کاردینال"
        setSound(null, null)
        enableVibration(false)
      }
    manager.createNotificationChannel(channel)
  }

  private fun buildNotification(title: String, subtitle: String): Notification {
    val openIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openPending =
      PendingIntent.getActivity(
        this,
        7401,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val hangupIntent =
      Intent(this, CardinalCallService::class.java).apply {
        action = ACTION_HANGUP
      }
    val hangupPending =
      PendingIntent.getService(
        this,
        7402,
        hangupIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notification_cardinal)
      .setContentTitle(title)
      .setContentText(subtitle)
      .setOngoing(true)
      .setCategory(NotificationCompat.CATEGORY_CALL)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setContentIntent(openPending)
      .addAction(android.R.drawable.ic_menu_close_clear_cancel, "قطع تماس", hangupPending)
      .build()
  }

  private fun stopForegroundCompat() {
    runCatching {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }
  }

  override fun onDestroy() {
    stopForegroundCompat()
    super.onDestroy()
  }
}
