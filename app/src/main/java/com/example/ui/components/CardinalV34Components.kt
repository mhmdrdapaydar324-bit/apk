package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.theme.CardinalChatThemes
import com.example.ui.theme.LocalCardinalColors
import com.example.util.Formatters
import com.example.util.hasVipOrOfficialBadge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VipGateCard(
  title: String,
  description: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth().padding(20.dp),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, Color(0x66F5C451)),
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(
            Brush.linearGradient(listOf(Color(0x33F5C451), Color(0x332AABEE)))
          )
          .border(1.5.dp, Color(0x88F5C451), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Star,
          contentDescription = null,
          tint = Color(0xFFF5C451),
          modifier = Modifier.size(34.dp),
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )
      Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      VipChip()
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiStatusSheet(
  currentEmoji: String?,
  hasVipAccess: Boolean,
  onSelectEmoji: (emoji: String?, durationMinutes: Int?) -> Unit,
  onLockedTap: () -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedDuration by remember { mutableStateOf<Int?>(null) }
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("✨ وضعیت ایموجی", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (!hasVipAccess) VipChip()
      }
      if (!currentEmoji.isNullOrBlank()) {
        OutlinedButton(
          onClick = { onSelectEmoji(null, null) },
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("clear_emoji_status_button"),
        ) {
          Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("حذف وضعیت ایموجی", fontWeight = FontWeight.SemiBold)
        }
      }

      if (!hasVipAccess) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0x1FF5C451),
          border = BorderStroke(1.dp, Color(0x66F5C451)),
        ) {
          Text(
            text = "🔒 ویژه دارندگان تیک طلایی (VIP) یا تیک آبی رسمی — برای تنظیم ایموجی وضعیت کنار نام خود نیاز به اشتراک تیک طلایی یا نشان تأیید آبی رسمی دارید.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(12.dp),
          )
        }
      } else {
        Text(
          text = "مدت نمایش:",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val durations = listOf(null to "دائمی", 60 to "۱ ساعت", 1440 to "۱ روز", 10080 to "۱ هفته")
          items(durations) { (mins, label) ->
            FilterChip(
              selected = selectedDuration == mins,
              onClick = { selectedDuration = mins },
              label = { Text(label) },
            )
          }
        }
      }

      Column(
        modifier = Modifier.fillMaxWidth().alpha(if (hasVipAccess) 1f else 0.45f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CardinalConstants.EMOJI_STATUS_PRESETS.chunked(6).forEach { rowEmojis ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            rowEmojis.forEach { emoji ->
              val isSelected = emoji == currentEmoji
              Surface(
                onClick = {
                  if (hasVipAccess) onSelectEmoji(emoji, selectedDuration)
                  else onLockedTap()
                },
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = if (isSelected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.size(48.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(text = emoji, fontSize = 22.sp)
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThemePickerSheet(
  currentTheme: String,
  onSelectTheme: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("تم رنگی این گفت‌وگو", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      CardinalChatThemes.all.chunked(2).forEach { pair ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          pair.forEach { spec ->
            val selected = spec.key == currentTheme
            Surface(
              onClick = {
                onSelectTheme(spec.key)
                onDismiss()
              },
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              border = BorderStroke(
                if (selected) 2.dp else 0.75.dp,
                if (selected) spec.sendFab else extColors.divider,
              ),
              modifier = Modifier.weight(1f).heightIn(min = 58.dp),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(CardinalChatThemes.outgoingBrush(spec.key, extColors.isDark)),
                  contentAlignment = Alignment.Center,
                ) {
                  if (selected) {
                    Icon(
                      imageVector = Icons.Default.Check,
                      contentDescription = null,
                      tint = if (extColors.isDark) Color.White else spec.lightText,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                }
                Text(
                  text = spec.labelFa,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun AutoDeleteDialog(
  currentSeconds: Int,
  onSelectSeconds: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("تایمر حذف خودکار پیام‌ها") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CardinalConstants.AUTO_DELETE_OPTIONS.forEach { secs ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable {
                onSelectSeconds(secs)
                onDismiss()
              }
              .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = currentSeconds == secs, onClick = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(Formatters.formatAutoDelete(secs), style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("بستن") }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledMessagesSheet(
  items: List<ScheduledMessageDto>,
  isLoading: Boolean,
  onSendNow: (Long) -> Unit,
  onDelete: (Long) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "📅 پیام‌های زمان‌بندی‌شده",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
      if (isLoading) {
        Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else if (items.isEmpty()) {
        Text(
          text = "پیام زمان‌بندی‌شده‌ای در صف ارسال نیست.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(12.dp),
        )
      } else {
        val uniqueItems = remember(items) { items.distinctBy { it.id } }
        LazyColumn(
          modifier = Modifier.weight(1f, fill = false).heightIn(max = 360.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(uniqueItems, key = { it.id }) { item ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.body?.ifBlank { null } ?: item.mediaUrl ?: "پیام",
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                  )
                  Text(
                    text = Formatters.formatScheduleDisplay(item.scheduledAt) +
                      if (item.isSilent) " • 🔕 بی‌صدا" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                IconButton(onClick = { onSendNow(item.id) }) {
                  Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "ارسال همین الان", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { onDelete(item.id) }) {
                  Icon(Icons.Default.DeleteOutline, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }
      }
    }
  }
}

private val scheduleUtcIsoFormatter =
  object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
      SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
      }
  }

@Composable
fun ScheduleTimePickerDialog(
  onConfirmIso: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val options = remember {
    listOf(
      "۱۰ دقیقه دیگر" to 10L * 60_000L,
      "۳۰ دقیقه دیگر" to 30L * 60_000L,
      "۱ ساعت دیگر" to 60L * 60_000L,
      "۳ ساعت دیگر" to 3L * 60 * 60_000L,
      "فردا همین ساعت" to 24L * 60 * 60_000L,
    )
  }
  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("زمان‌بندی ارسال پیام") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        options.forEach { (label, offsetMs) ->
          Surface(
            onClick = {
              onConfirmIso(scheduleUtcIsoFormatter.get()!!.format(Date(System.currentTimeMillis() + offsetMs)))
              onDismiss()
            },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
              Text(label, style = MaterialTheme.typography.bodyMedium)
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("انصراف") }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeenBySheet(
  readers: List<MessageReaderDto>,
  isLoading: Boolean,
  onReaderClick: (Long) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "دیده‌شده توسط (${Formatters.formatInt(readers.size)})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      if (isLoading) {
        Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      } else if (readers.isEmpty()) {
        Text(
          text = "هنوز بازدیدی ثبت نشده است.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 12.dp),
        )
      } else {
        val uniqueReaders =
          remember(readers) {
            readers.distinctBy { if (it.effectiveId > 0L) it.effectiveId else it.hashCode().toLong() }
          }
        LazyColumn(
          modifier = Modifier.weight(1f, fill = false).heightIn(max = 360.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          itemsIndexed(uniqueReaders, key = { idx, r -> "${r.effectiveId}_$idx" }) { _, reader ->
            val yellowActive = Formatters.isYellowBadgeActive(reader.isPremiumYellow, reader.yellowBadgeExpiresAt)
            val redActive = Formatters.isRedBadgeActive(reader.isPremiumRed, reader.redBadgeExpiresAt)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                  if (reader.effectiveId > 0L) onReaderClick(reader.effectiveId)
                }
                .padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              CardinalAvatar(
                title = reader.fullName,
                avatarUrl = reader.avatarUrl,
                avatarColor = reader.avatarColor,
                avatarIsHeavy = reader.avatarIsHeavy,
                ringStyle = resolveAvatarRingStyle(reader.isVerifiedBlue, yellowActive),
                size = 40.dp,
              )
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(reader.fullName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  VerifiedBadgesRow(reader.isVerifiedBlue, yellowActive, badgeSize = 14.dp, isPremiumRed = redActive)
                  if (reader.hasVipOrOfficialBadge() && !reader.statusEmoji.isNullOrBlank()) {
                    Text(reader.statusEmoji, fontSize = 13.sp)
                  }
                }
                val sub = listOfNotNull(
                  reader.customTitle?.ifBlank { null },
                  Formatters.formatShortDateTime(reader.seenAt).ifBlank { null },
                ).joinToString(" • ")
                if (sub.isNotBlank()) {
                  Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun CreatePollDialog(
  onCreate: (CreatePollRequest) -> Unit,
  onDismiss: () -> Unit,
) {
  var question by remember { mutableStateOf("") }
  val options = remember { mutableStateListOf("", "") }
  var isAnonymous by remember { mutableStateOf(true) }
  var allowsMultiple by remember { mutableStateOf(false) }
  var isQuiz by remember { mutableStateOf(false) }
  var correctIndex by remember { mutableIntStateOf(0) }
  var explanation by remember { mutableStateOf("") }

  CardinalAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("ساخت نظرسنجی / آزمون") },
    text = {
      LazyColumn(
        modifier = Modifier.heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        item {
          CardinalTextField(
            value = question,
            onValueChange = { question = it },
            label = { Text("سؤال نظرسنجی") },
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        items(options.size) { idx ->
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (isQuiz) {
              RadioButton(
                selected = correctIndex == idx,
                onClick = { correctIndex = idx },
              )
            }
            CardinalTextField(
              value = options[idx],
              onValueChange = { options[idx] = it },
              label = { Text("گزینه ${Formatters.formatInt(idx + 1)}") },
              modifier = Modifier.weight(1f),
            )
            if (options.size > 2) {
              IconButton(onClick = {
                options.removeAt(idx)
                if (correctIndex >= options.size) correctIndex = 0
              }) {
                Icon(Icons.Default.Close, contentDescription = "حذف گزینه")
              }
            }
          }
        }
        if (options.size < 10) {
          item {
            TextButton(onClick = { options.add("") }) {
              Icon(Icons.Default.Add, contentDescription = null)
              Spacer(Modifier.width(4.dp))
              Text("افزودن گزینه")
            }
          }
        }
        item {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ناشناس")
            Switch(checked = isAnonymous, onCheckedChange = { isAnonymous = it })
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("چندگزینه‌ای")
            Switch(checked = allowsMultiple && !isQuiz, onCheckedChange = {
              allowsMultiple = it
              if (it) isQuiz = false
            })
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("حالت آزمون (Quiz)")
            Switch(checked = isQuiz, onCheckedChange = {
              isQuiz = it
              if (it) allowsMultiple = false
            })
          }
        }
        if (isQuiz) {
          item {
            CardinalTextField(
              value = explanation,
              onValueChange = { explanation = it },
              label = { Text("توضیح پاسخ صحیح (اختیاری)") },
              singleLine = false,
              maxLines = 3,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }
    },
    confirmButton = {
      val indexedClean =
        options.mapIndexedNotNull { idx, raw ->
          raw.trim().takeIf { it.isNotEmpty() }?.let { idx to it }
        }
      val cleanOpts = indexedClean.map { it.second }
      val mappedCorrect = indexedClean.indexOfFirst { it.first == correctIndex }.takeIf { it >= 0 } ?: 0
      Button(
        enabled = question.isNotBlank() && cleanOpts.size >= 2,
        onClick = {
          onCreate(
            CreatePollRequest(
              question = question.trim(),
              options = cleanOpts,
              isAnonymous = isAnonymous,
              allowsMultiple = allowsMultiple && !isQuiz,
              isQuiz = isQuiz,
              correctOptionIndex = if (isQuiz) mappedCorrect else null,
              explanation = if (isQuiz) explanation.trim().ifBlank { null } else null,
            )
          )
          onDismiss()
        },
      ) {
        Text("ارسال")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("انصراف") }
    },
  )
}

@Composable
fun PollBubbleCard(
  poll: PollDto,
  textColor: Color,
  metaColor: Color,
  accentColor: Color,
  canClose: Boolean,
  onVote: (List<Int>) -> Unit,
  onViewVoters: () -> Unit,
  onClosePoll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showResults by remember(poll.myVotes, poll.isClosed) {
    mutableStateOf(poll.isClosed || poll.myVotes.isNotEmpty() || poll.options.any { it.votedByMe })
  }
  val votedSet = remember(poll) {
    (poll.myVotes + poll.options.filter { it.votedByMe }.map { it.index }).toSet()
  }

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      text = poll.question,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
      color = textColor,
    )
    Text(
      text = buildString {
        append(if (poll.isQuiz) "آزمون" else "نظرسنجی")
        append(if (poll.isAnonymous) " ناشناس" else " عمومی")
        if (poll.isClosed) append(" • بسته‌شده")
      },
      style = MaterialTheme.typography.labelSmall,
      color = metaColor,
    )
    poll.options.forEach { opt ->
      val isMine = opt.index in votedSet
      val isCorrect = poll.isQuiz && showResults && poll.correctOptionIndex == opt.index
      val isWrongMine = poll.isQuiz && showResults && isMine && poll.correctOptionIndex != opt.index
      val barColor = when {
        isCorrect -> Color(0xFF10B981).copy(alpha = 0.35f)
        isWrongMine -> Color(0xFFEF4444).copy(alpha = 0.35f)
        isMine -> accentColor.copy(alpha = 0.32f)
        else -> textColor.copy(alpha = 0.12f)
      }
      val pct = opt.percent.coerceIn(0, 100)
      Surface(
        onClick = {
          if (poll.isClosed || (poll.isQuiz && votedSet.isNotEmpty())) return@Surface
          val next = if (poll.allowsMultiple) {
            if (isMine) (votedSet - opt.index).sorted() else (votedSet + opt.index).sorted()
          } else {
            if (isMine && !poll.isQuiz) emptyList() else listOf(opt.index)
          }
          onVote(next)
          showResults = next.isNotEmpty() || poll.isClosed
        },
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        border = BorderStroke(
          if (isMine || isCorrect) 1.2.dp else 0.7.dp,
          when {
            isCorrect -> Color(0xFF10B981)
            isWrongMine -> Color(0xFFEF4444)
            isMine -> accentColor
            else -> textColor.copy(alpha = 0.22f)
          },
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        Box(modifier = Modifier.fillMaxWidth()) {
          if (showResults) {
            Box(
              modifier = Modifier
                .matchParentSize()
                .fillMaxWidth(pct / 100f)
                .background(barColor),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = opt.text,
              color = textColor,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = if (isMine || isCorrect) FontWeight.SemiBold else FontWeight.Normal,
              modifier = Modifier.weight(1f),
            )
            if (showResults) {
              Text(
                text = "${Formatters.formatInt(pct)}٪",
                color = textColor,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
    }
    if (poll.isQuiz && showResults && !poll.explanation.isNullOrBlank()) {
      Text(
        text = "💡 ${poll.explanation}",
        style = MaterialTheme.typography.bodySmall,
        color = metaColor,
      )
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "${Formatters.formatInt(poll.effectiveTotalVoters)} رأی",
        style = MaterialTheme.typography.labelSmall,
        color = metaColor,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!poll.isAnonymous && poll.effectiveTotalVoters > 0) {
          TextButton(onClick = onViewVoters, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
            Text("مشاهده آرا", style = MaterialTheme.typography.labelSmall, color = accentColor)
          }
        }
        if (canClose && !poll.isClosed) {
          TextButton(onClick = onClosePoll, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
            Text("بستن", style = MaterialTheme.typography.labelSmall, color = textColor.copy(alpha = 0.85f))
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersManagerSheet(
  folders: List<ChatFolderDto>,
  chats: List<ChatDto>,
  hiddenDefaultTabs: Set<String> = emptySet(),
  orderedTabs: List<com.example.ui.viewmodel.HomeTabItem> = emptyList(),
  onMoveTab: (String, Int) -> Unit = { _, _ -> },
  onToggleDefaultTab: (com.example.ui.viewmodel.ChatFilterTab, Boolean) -> Unit = { _, _ -> },
  onSaveFolder: (SaveFolderRequest) -> Unit,
  onDeleteFolder: (Long) -> Unit,
  onDismiss: () -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  var editingFolder by remember { mutableStateOf<ChatFolderDto?>(null) }
  var creatingNew by remember { mutableStateOf(false) }

  if (creatingNew || editingFolder != null) {
    val existing = editingFolder
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var icon by remember(existing) { mutableStateOf(existing?.icon ?: "📁") }
    val selectedIds = remember(existing) {
      mutableStateListOf<Long>().apply { addAll(existing?.chatIds.orEmpty()) }
    }
    CardinalAlertDialog(
      onDismissRequest = {
        creatingNew = false
        editingFolder = null
      },
      title = { Text(if (existing == null) "ساخت پوشه جدید" else "ویرایش پوشه") },
      text = {
        LazyColumn(
          modifier = Modifier.heightIn(max = 380.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          item {
            CardinalTextField(
              value = title,
              onValueChange = { title = it },
              label = { Text("نام پوشه") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(CardinalConstants.FOLDER_ICONS) { ic ->
                Surface(
                  onClick = { icon = ic },
                  shape = RoundedCornerShape(10.dp),
                  color = if (icon == ic) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                  modifier = Modifier.size(48.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) { Text(ic, fontSize = 20.sp) }
                }
              }
            }
          }
          item {
            Text("انتخاب گفت‌وگوها:", style = MaterialTheme.typography.labelMedium)
          }
          items(chats, key = { it.id }) { chat ->
            val checked = chat.id in selectedIds
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { if (checked) selectedIds.remove(chat.id) else selectedIds.add(chat.id) },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(checked = checked, onCheckedChange = null)
              Spacer(Modifier.width(8.dp))
              Text(Formatters.chatDisplayTitle(chat), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      },
      confirmButton = {
        Button(
          enabled = title.isNotBlank(),
          onClick = {
            onSaveFolder(
              SaveFolderRequest(
                id = existing?.id,
                title = title.trim(),
                icon = icon,
                chatIds = selectedIds.toList(),
              )
            )
            creatingNew = false
            editingFolder = null
          },
        ) { Text("ذخیره") }
      },
      dismissButton = {
        TextButton(onClick = {
          creatingNew = false
          editingFolder = null
        }) { Text("انصراف") }
      },
    )
  }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 16.dp)
        .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          "مدیریت تب‌ها و پوشه‌ها",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        if (folders.size < 10) {
          FilledTonalButton(onClick = { creatingNew = true }) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("پوشه جدید")
          }
        }
      }

      Text(
        "تب‌های اصلی",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
      )

      com.example.ui.viewmodel.ChatFilterTab.entries.forEach { tab ->
        val isAll = tab == com.example.ui.viewmodel.ChatFilterTab.ALL
        val isVisible = isAll || tab.name !in hiddenDefaultTabs
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 52.dp)
              .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(tab.label, fontWeight = FontWeight.Medium)
              if (isAll) {
                Text(
                  "تب اصلی (غیرقابل حذف)",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Switch(
              checked = isVisible,
              enabled = !isAll,
              onCheckedChange = { checked ->
                if (!isAll) onToggleDefaultTab(tab, checked)
              },
            )
          }
        }
      }

      if (orderedTabs.size >= 2) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text(
          "ترتیب نمایش تب‌های فعال",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          "با دکمه‌های بالا و پایین ترتیب تب‌ها و پوشه‌ها را تغییر دهید.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        orderedTabs.forEachIndexed { idx, tabItem ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.testTag("tab_order_item_${tabItem.stableId}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${Formatters.formatInt(idx + 1)}. ${tabItem.label}",
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                enabled = idx > 0,
                onClick = {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onMoveTab(tabItem.stableId, -1)
                },
                modifier = Modifier.testTag("tab_move_up_${tabItem.stableId}"),
              ) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "بالا بردن")
              }
              IconButton(
                enabled = idx < orderedTabs.lastIndex,
                onClick = {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onMoveTab(tabItem.stableId, 1)
                },
                modifier = Modifier.testTag("tab_move_down_${tabItem.stableId}"),
              ) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "پایین آوردن")
              }
            }
          }
        }
      }

      HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

      Text(
        "پوشه‌های سفارشی (${Formatters.formatInt(folders.size)}/۱۰)",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
      )

      if (folders.isEmpty()) {
        Text(
          "هنوز پوشه سفارشی نساخته‌اید.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(12.dp),
        )
      } else {
        folders.forEach { folder ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(folder.icon, fontSize = 20.sp)
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(folder.title, fontWeight = FontWeight.SemiBold)
                Text(
                  "${Formatters.formatInt(folder.chatIds.size)} گفت‌وگو",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              IconButton(onClick = { editingFolder = folder }) {
                Icon(Icons.Default.Edit, contentDescription = "ویرایش")
              }
              IconButton(onClick = { onDeleteFolder(folder.id) }) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
              }
            }
          }
        }
      }
    }
  }
}
