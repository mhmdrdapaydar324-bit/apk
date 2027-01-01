package com.example.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ChatDto
import com.example.data.model.MessageDto

object CardinalNotificationHelper {
  const val CHANNEL_MESSAGES = "cardinal_messages"
  const val CHANNEL_SYNC_STATUS = "cardinal_sync_status"
  const val EXTRA_OPEN_CHAT_ID = "open_chat_id"
  const val EXTRA_JUMP_MESSAGE_ID = "jump_message_id"

  @Volatile private var channelsEnsured = false

  fun ensureChannels(context: Context) {
    if (channelsEnsured) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
          ?: return

        if (manager.getNotificationChannel(CHANNEL_MESSAGES) == null) {
          val channel =
            NotificationChannel(
                CHANNEL_MESSAGES,
                "پیام‌های جدید کاردینال",
                NotificationManager.IMPORTANCE_HIGH,
              )
              .apply {
                description = "اعلان دریافت پیام‌های جدید در گفت‌وگوهای دارای اعلان فعال"
                enableVibration(true)
                enableLights(true)
              }
          manager.createNotificationChannel(channel)
        }

        if (manager.getNotificationChannel(CHANNEL_SYNC_STATUS) == null) {
          val syncChannel =
            NotificationChannel(
                CHANNEL_SYNC_STATUS,
                "همگام‌سازی پس‌زمینه کاردینال",
                NotificationManager.IMPORTANCE_MIN,
              )
              .apply {
                description = "نمایشگر بی‌صدا برای دریافت آنی پیام‌ها خارج از برنامه"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
              }
          manager.createNotificationChannel(syncChannel)
        }
        channelsEnsured = true
      }.onFailure { t ->
        Log.w("CardinalNotif", "ensureChannels failed safely: ${t.message}")
      }
    } else {
      channelsEnsured = true
    }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
  }

  private fun safeNotificationId(raw: Int): Int =
    when (raw) {
      91001 -> 91002
      7401 -> 7403
      else -> raw
    }

  private fun notificationIdForChat(chatId: Long): Int = safeNotificationId(chatId.toInt())

  fun cancelChatNotification(context: Context, chatId: Long) {
    runCatching { NotificationManagerCompat.from(context).cancel(notificationIdForChat(chatId)) }
  }

  fun cancelAllNotifications(context: Context) {
    runCatching { NotificationManagerCompat.from(context).cancelAll() }
  }

  fun showNewMessageNotification(
    context: Context,
    chat: ChatDto?,
    message: MessageDto,
    overrideText: String? = null,
  ) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)

    val chatId = message.chatId
    val chatTitle =
      if (chat != null) Formatters.chatDisplayTitle(chat)
      else message.sender?.fullName ?: "پیام جدید در کاردینال"

    val formattedBody = message.body?.let { GlassButtonParser.formatPreview(it) }?.ifBlank { null }
    val rawPreview =
      when (message.messageType) {
        "image_link" ->
          if (formattedBody != null) "تصویر: $formattedBody" else "لینک تصویر جدید"
        "video_link" ->
          if (formattedBody != null) "ویدیو: $formattedBody" else "لینک ویدیوی جدید"
        "voice_link" -> Formatters.formatVoicePreview(message.media?.durationSec)
        "audio_link" ->
          if (message.media?.isVoice == true) Formatters.formatVoicePreview(message.media.durationSec)
          else if (formattedBody != null) "🎵 پیام صوتی: $formattedBody" else "🎵 پیام صوتی"
        "file_link" ->
          if (message.media?.isVoice == true) Formatters.formatVoicePreview(message.media.durationSec)
          else if (formattedBody != null) "فایل: $formattedBody"
          else "فایل: ${message.media?.filename ?: "پیوست"}"
        "poll" -> {
          val q = message.poll?.question?.trim().orEmpty()
          if (q.isNotEmpty()) "📊 نظرسنجی: $q" else "📊 نظرسنجی"
        }
        "sticker" -> "استیکر"
        "deleted" -> "پیام حذف شده"
        "contact" -> "مخاطب: ${message.contact?.fullName ?: formattedBody ?: "کارت مخاطب"}"
        else -> formattedBody ?: "پیام جدید"
      }

    val senderName = message.sender?.fullName
    val senderPrefix =
      if (chat?.type == "group" && !senderName.isNullOrBlank()) {
        "$senderName: "
      } else {
        ""
      }

    val contentText = overrideText ?: "$senderPrefix$rawPreview"

    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_OPEN_CHAT_ID, chatId)
      }

    val notificationId = notificationIdForChat(chatId)
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_MESSAGES)
        .setSmallIcon(R.drawable.ic_notification_cardinal)
        .setContentTitle(chatTitle)
        .setContentText(contentText)
        .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setDefaults(Notification.DEFAULT_ALL)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    try {
      NotificationManagerCompat.from(context).notify(notificationId, notification)
    } catch (t: Throwable) {
      Log.w("CardinalNotif", "showNewMessageNotification failed safely: ${t.message}")
    }
  }

  fun showNewReactionNotification(
    context: Context,
    chat: ChatDto?,
    chatId: Long,
    messageId: Long,
    emoji: String,
    reactorName: String,
  ) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)

    val chatTitle = if (chat != null) Formatters.chatDisplayTitle(chat) else "کاردینال"
    val safeName = reactorName.ifBlank { "کاربر" }
    val contentText = "$emoji $safeName به پیام شما واکنش نشان داد"

    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        if (messageId > 0L) {
          putExtra(EXTRA_JUMP_MESSAGE_ID, messageId)
        }
      }

    val notificationId = safeNotificationId((chatId * 31L + 70000L).toInt())
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_MESSAGES)
        .setSmallIcon(R.drawable.ic_notification_cardinal)
        .setContentTitle(chatTitle)
        .setContentText(contentText)
        .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setDefaults(Notification.DEFAULT_ALL)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    try {
      NotificationManagerCompat.from(context).notify(notificationId, notification)
    } catch (t: Throwable) {
      Log.w("CardinalNotif", "showNewReactionNotification failed safely: ${t.message}")
    }
  }
}
