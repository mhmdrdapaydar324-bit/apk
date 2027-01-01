package com.example.util

import android.util.LruCache
import androidx.compose.ui.graphics.Color
import com.example.data.model.ChatDto
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil

object Formatters {
  private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
  private val TEHRAN_TZ: TimeZone = TimeZone.getTimeZone("Asia/Tehran")
  private val UTC_TZ: TimeZone = TimeZone.getTimeZone("UTC")
  private val isoMillisCache = LruCache<String, Long>(2048)
  private val messageTimeCache = LruCache<String, String>(1024)
  private val shortDateTimeCache = LruCache<String, String>(512)
  private val dayKeyCache = LruCache<String, String>(2048)
  private val dayHeaderCache = LruCache<String, String>(512)
  private val hexColorCache = LruCache<String, Int>(64)
  private val mediaUrlCache = LruCache<String, String>(256)
  private val initialsCache = LruCache<String, String>(256)

  private val localCal = object : ThreadLocal<Calendar>() {
    override fun initialValue() = Calendar.getInstance()
  }
  private val utcCal = object : ThreadLocal<Calendar>() {
    override fun initialValue() = Calendar.getInstance(UTC_TZ)
  }

  private val tehranCal = object : ThreadLocal<Calendar>() {
    override fun initialValue() = Calendar.getInstance(TEHRAN_TZ)
  }

  @Volatile private var cachedBucketMinute: Long = Long.MIN_VALUE
  @Volatile private var cachedTzId: String = ""
  @Volatile private var cachedDayBucket: String = ""

  private fun refreshClockBucket(): String {
    val nowMillis = System.currentTimeMillis()
    val minute = nowMillis / 60_000L
    if (minute == cachedBucketMinute && cachedTzId.isNotEmpty()) {
      return cachedDayBucket
    }
    val tz = TimeZone.getDefault()
    val tzId = tz.id
    if (cachedTzId.isNotEmpty() && cachedTzId != tzId) {
      messageTimeCache.evictAll()
      shortDateTimeCache.evictAll()
      dayKeyCache.evictAll()
      dayHeaderCache.evictAll()
    }
    val cal = localCal.get() ?: Calendar.getInstance()
    cal.timeZone = tz
    cal.timeInMillis = nowMillis
    val bucket = "${tzId}|${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    cachedTzId = tzId
    cachedDayBucket = bucket
    cachedBucketMinute = minute
    return bucket
  }

  private val timeLocalFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("HH:mm", Locale.US)
  }
  private val timeTehranFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() =
      SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TEHRAN_TZ }
  }
  private val scheduleFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("yyyy/MM/dd • HH:mm", Locale.US)
  }
  private val dateSlashFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("yyyy/MM/dd", Locale.US)
  }
  private val fallbackIsoFmts = object : ThreadLocal<List<Pair<String, SimpleDateFormat>>>() {
    override fun initialValue() = listOf(
      "yyyy-MM-dd'T'HH:mm:ssZZZZZ" to SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZZZZZ", Locale.US),
      "yyyy-MM-dd'T'HH:mm:ss'Z'" to
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = UTC_TZ },
      "yyyy-MM-dd HH:mm:ss" to SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US),
    )
  }

  private val isoRegex =
    Regex(
      """^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2}):(\d{2})(?:\.\d+)?(Z|[+-]\d{2}:?\d{2})?$"""
    )

  fun toPersianDigits(input: String): String {
    var hasAsciiDigit = false
    for (ch in input) {
      if (ch in '0'..'9') {
        hasAsciiDigit = true
        break
      }
    }
    if (!hasAsciiDigit) return input
    val sb = StringBuilder(input.length)
    for (ch in input) {
      if (ch in '0'..'9') {
        sb.append(persianDigits[ch - '0'])
      } else {
        sb.append(ch)
      }
    }
    return sb.toString()
  }

  private val persianIntCache: Array<String> = Array(257) { n -> toPersianDigits(n.toString()) }

  fun formatInt(value: Int): String =
    if (value in 0..256) persianIntCache[value] else toPersianDigits(value.toString())

  fun parseHexColor(hex: String?, fallback: Color = Color(0xFF0284C7)): Color {
    if (hex.isNullOrBlank()) return fallback
    hexColorCache.get(hex)?.let { return Color(it) }
    return try {
      val clean = hex.trim().removePrefix("#")
      val colorInt =
        when (clean.length) {
          6 -> (0xFF000000L or clean.toLong(16)).toInt()
          8 -> clean.toLong(16).toInt()
          else -> return fallback
        }
      hexColorCache.put(hex, colorInt)
      Color(colorInt)
    } catch (_: Exception) {
      fallback
    }
  }

  fun parseIsoMillis(iso: String?): Long? {
    if (iso.isNullOrBlank()) return null
    isoMillisCache.get(iso)?.let { return it }
    val key = iso.trim()
    if (key !== iso) {
      isoMillisCache.get(key)?.let { return it }
    }
    val parsed = parseIsoMillisUncached(key)
    if (parsed != null) {
      isoMillisCache.put(key, parsed)
      if (key !== iso) isoMillisCache.put(iso, parsed)
    }
    return parsed
  }

  private fun parseIsoMillisUncached(iso: String): Long? {
    val match = isoRegex.matchEntire(iso)
    if (match != null) {
      return try {
        val year = match.groupValues[1].toInt()
        val month = match.groupValues[2].toInt() - 1
        val day = match.groupValues[3].toInt()
        val hour = match.groupValues[4].toInt()
        val minute = match.groupValues[5].toInt()
        val second = match.groupValues[6].toInt()
        val tzRaw = match.groupValues[7]

        val cal =
          if (tzRaw == "Z") {
            (utcCal.get() ?: Calendar.getInstance(UTC_TZ)).apply { timeZone = UTC_TZ }
          } else {
            val tz =
              if (tzRaw.isEmpty()) TimeZone.getDefault()
              else {
                val normalized =
                  if (tzRaw.contains(":")) "GMT$tzRaw"
                  else "GMT${tzRaw.substring(0, 3)}:${tzRaw.substring(3)}"
                TimeZone.getTimeZone(normalized)
              }
            (localCal.get() ?: Calendar.getInstance()).apply { timeZone = tz }
          }
        cal.set(year, month, day, hour, minute, second)
        cal.set(Calendar.MILLISECOND, 0)
        cal.timeInMillis
      } catch (_: Exception) {
        null
      }
    }
    val formats = fallbackIsoFmts.get().orEmpty()
    for ((_, sdf) in formats) {
      try {
        val date = sdf.parse(iso)
        if (date != null) return date.time
      } catch (_: Exception) {
      }
    }
    return null
  }

  private fun formatJalaliDate(msgYear: Int, msgMonth: Int, msgDay: Int, nowYear: Int, nowMonth: Int, nowDay: Int): String {
    val (jy, jm, jd) = gregorianToJalali(msgYear, msgMonth, msgDay)
    val (nowJy, _, _) = gregorianToJalali(nowYear, nowMonth, nowDay)
    val monthName = persianMonths.getOrElse(jm - 1) { "" }
    return if (jy == nowJy) {
      "${formatInt(jd)} $monthName"
    } else {
      "${formatInt(jd)} $monthName ${formatInt(jy)}"
    }
  }

  fun formatMessageTime(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    refreshClockBucket()
    messageTimeCache.get(iso)?.let { return it }
    val millis = parseIsoMillis(iso) ?: return ""
    val fmt = timeLocalFmt.get() ?: return ""
    fmt.timeZone = TimeZone.getDefault()
    val formatted = toPersianDigits(fmt.format(millis))
    messageTimeCache.put(iso, formatted)
    return formatted
  }

  fun formatShortDateTime(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    val bucket = refreshClockBucket()
    val cacheKey = "$bucket|$iso"
    shortDateTimeCache.get(cacheKey)?.let { return it }
    val millis = parseIsoMillis(iso) ?: return ""
    val tz = TimeZone.getDefault()
    val cal = localCal.get() ?: Calendar.getInstance()
    cal.timeZone = tz
    cal.timeInMillis = System.currentTimeMillis()
    val nowYear = cal.get(Calendar.YEAR)
    val nowDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    val nowMonth = cal.get(Calendar.MONTH) + 1
    val nowDay = cal.get(Calendar.DAY_OF_MONTH)
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yestYear = cal.get(Calendar.YEAR)
    val yestDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    cal.timeInMillis = millis
    val msgYear = cal.get(Calendar.YEAR)
    val msgDayOfYear = cal.get(Calendar.DAY_OF_YEAR)

    val formatted = when {
      nowYear == msgYear && nowDayOfYear == msgDayOfYear -> formatMessageTime(iso)
      yestYear == msgYear && yestDayOfYear == msgDayOfYear -> "دیروز"
      else -> formatJalaliDate(msgYear, cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH), nowYear, nowMonth, nowDay)
    }
    shortDateTimeCache.put(cacheKey, formatted)
    return formatted
  }

  fun formatDayKey(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    refreshClockBucket()
    dayKeyCache.get(iso)?.let { return it }
    val millis = parseIsoMillis(iso) ?: return ""
    val cal = localCal.get() ?: Calendar.getInstance()
    cal.timeZone = TimeZone.getDefault()
    cal.timeInMillis = millis
    val key = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    dayKeyCache.put(iso, key)
    return key
  }

  fun formatDayHeader(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    val bucket = refreshClockBucket()
    val cacheKey = "$bucket|$iso"
    dayHeaderCache.get(cacheKey)?.let { return it }
    val millis = parseIsoMillis(iso) ?: return ""
    val tz = TimeZone.getDefault()
    val cal = localCal.get() ?: Calendar.getInstance()
    cal.timeZone = tz
    cal.timeInMillis = System.currentTimeMillis()
    val nowYear = cal.get(Calendar.YEAR)
    val nowDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    val nowMonth = cal.get(Calendar.MONTH) + 1
    val nowDay = cal.get(Calendar.DAY_OF_MONTH)
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yestYear = cal.get(Calendar.YEAR)
    val yestDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    cal.timeInMillis = millis
    val msgYear = cal.get(Calendar.YEAR)
    val msgDayOfYear = cal.get(Calendar.DAY_OF_YEAR)

    val formatted = when {
      nowYear == msgYear && nowDayOfYear == msgDayOfYear -> "امروز"
      yestYear == msgYear && yestDayOfYear == msgDayOfYear -> "دیروز"
      else -> formatJalaliDate(msgYear, cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH), nowYear, nowMonth, nowDay)
    }
    dayHeaderCache.put(cacheKey, formatted)
    return formatted
  }

  fun resolveMediaUrl(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim().trim('"', '\'').ifBlank { return null }
    if (trimmed.equals("null", ignoreCase = true) || trimmed.equals("undefined", ignoreCase = true)) {
      return null
    }
    if (trimmed.startsWith("data:image/", ignoreCase = true)) {
      return trimmed
    }
    mediaUrlCache.get(trimmed)?.let { return it }
    val needsReplace =
      trimmed.indexOf('&') >= 0 || trimmed.indexOf('\\') >= 0 || trimmed.indexOf(' ') >= 0
    val normalized =
      if (needsReplace) {
        trimmed.replace("&amp;", "&").replace("\\/", "/").replace(" ", "%20")
      } else {
        trimmed
      }
    val absolute =
      when {
        normalized.startsWith("https://", ignoreCase = true) ||
          normalized.startsWith("http://", ignoreCase = true) -> normalized
        normalized.startsWith("//") -> "https:$normalized"
        normalized.startsWith("www.", ignoreCase = true) -> "https://$normalized"
        normalized.startsWith("/") -> "https://best-zone.ir$normalized"
        else -> "https://best-zone.ir/messenger/$normalized"
      }
    val encoded = encodeNonAsciiUrlChars(absolute)
    mediaUrlCache.put(trimmed, encoded)
    return encoded
  }

  private fun encodeNonAsciiUrlChars(url: String): String {
    if (url.all { it.code < 128 }) return url
    val sb = StringBuilder(url.length + 16)
    val hex = "0123456789ABCDEF"
    for (ch in url) {
      if (ch.code < 128) {
        sb.append(ch)
      } else {
        for (byte in ch.toString().toByteArray(Charsets.UTF_8)) {
          val v = byte.toInt() and 0xFF
          sb.append('%').append(hex[v ushr 4]).append(hex[v and 0x0F])
        }
      }
    }
    return sb.toString()
  }

  fun formatRemainingDays(expiresAtIso: String?): Int? {
    val millis = parseIsoMillis(expiresAtIso) ?: return null
    val diff = millis - System.currentTimeMillis()
    if (diff <= 0) return 0
    return ceil(diff / (1000.0 * 60.0 * 60.0 * 24.0)).toInt()
  }

  fun formatBytes(bytes: Long?): String {
    if (bytes == null || bytes <= 0L) return ""
    val kb = bytes / 1024.0
    if (kb < 1024.0) return toPersianDigits(String.format(Locale.US, "%.0f KB", kb))
    val mb = kb / 1024.0
    if (mb < 1024.0) return toPersianDigits(String.format(Locale.US, "%.1f MB", mb))
    val gb = mb / 1024.0
    return toPersianDigits(String.format(Locale.US, "%.2f GB", gb))
  }

  fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "۰ بایت"
    if (bytes < 1024L) return "${formatInt(bytes.toInt())} بایت"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return toPersianDigits(String.format(Locale.US, "%.0f کیلوبایت", kb))
    val mb = kb / 1024.0
    if (mb < 1024.0) return toPersianDigits(String.format(Locale.US, "%.1f مگابایت", mb))
    val gb = mb / 1024.0
    return toPersianDigits(String.format(Locale.US, "%.2f گیگابایت", gb))
  }

  fun formatDuration(seconds: Int?): String {
    val safe = (seconds ?: 0).coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return toPersianDigits(String.format(Locale.US, "%d:%02d", mins, secs))
  }

  fun formatDurationMs(millis: Int): String = formatDuration((millis.coerceAtLeast(0)) / 1000)

  fun formatVoicePreview(durationSec: Int?): String {
    return if (durationSec != null && durationSec > 0) {
      "🎤 پیام صوتی (${formatDuration(durationSec)})"
    } else {
      "🎤 پیام صوتی"
    }
  }

  fun formatSlowMode(seconds: Int): String =
    when (seconds) {
      0 -> "غیرفعال"
      10 -> "۱۰ ثانیه"
      30 -> "۳۰ ثانیه"
      60 -> "۱ دقیقه"
      300 -> "۵ دقیقه"
      900 -> "۱۵ دقیقه"
      3600 -> "۱ ساعت"
      else -> "${formatInt(seconds)} ثانیه"
    }

  fun privacyLabel(value: String?): String =
    when (value) {
      "everybody" -> "همه"
      "contacts" -> "مخاطبین من"
      "nobody" -> "هیچ‌کس"
      else -> "مخاطبین من"
    }

  fun adminPermissionLabel(key: String): String =
    when (key) {
      "can_change_info" -> "تغییر اطلاعات چت"
      "can_view_members" -> "مشاهده فهرست اعضا"
      "can_view_admins" -> "مشاهده فهرست مدیران"
      "can_pin_messages" -> "سنجاق پیام‌ها"
      "can_post_messages" -> "انتشار پست در کانال"
      "can_edit_messages" -> "ویرایش پیام‌های دیگران"
      "can_delete_messages" -> "حذف پیام‌های دیگران"
      "can_invite_users" -> "افزودن عضو جدید"
      "can_invite_via_link" -> "مدیریت لینک دعوت"
      "can_restrict_members" -> "اخراج و مسدود کردن اعضا"
      "can_promote_members" -> "افزودن و عزل مدیران"
      "can_manage_voice_chats" -> "مدیریت تماس صوتی و تصویری"
      else -> key
    }

  fun chatDisplayTitle(chat: ChatDto): String =
    when (chat.type) {
      "saved" -> "پیام‌های ذخیره‌شده"
      "private" ->
        chat.peer?.customName?.ifBlank { null } ?: chat.peer?.fullName ?: chat.title ?: "کاربر"
      else -> chat.title ?: "گفت‌وگو"
    }

  private fun isZeroWidthControl(ch: Char): Boolean {
    val c = ch.code
    return c in 0x200B..0x200F || c in 0x202A..0x202E || c in 0x2066..0x2069 || c == 0xFEFF
  }

  fun chatInitials(title: String): String {
    if (title.isEmpty()) return "؟"
    initialsCache.get(title)?.let { return it }
    var firstCp = -1
    var secondCp = -1
    var inWord = false
    var i = 0
    val len = title.length
    while (i < len) {
      val ch = title[i]
      if (isZeroWidthControl(ch)) {
        i++
        continue
      }
      if (ch.isWhitespace()) {
        inWord = false
        i++
        continue
      }
      if (!inWord) {
        inWord = true
        val cp = Character.codePointAt(title, i)
        if (firstCp == -1) {
          firstCp = cp
        } else {
          secondCp = cp
          break
        }
        i += Character.charCount(cp)
      } else {
        i++
      }
    }
    val result =
      when {
        firstCp == -1 -> "؟"
        secondCp == -1 -> String(Character.toChars(firstCp))
        else -> {
          val sb = StringBuilder(4)
          sb.appendCodePoint(firstCp).append(' ').appendCodePoint(secondCp)
          sb.toString()
        }
      }
    initialsCache.put(title, result)
    return result
  }

  private val persianMonths = arrayOf(
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
  )

  private val GREGORIAN_DAYS_BEFORE_MONTH = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)

  private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
    val gy2 = if (gm > 2) gy + 1 else gy
    var days =
      355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + GREGORIAN_DAYS_BEFORE_MONTH[gm - 1]
    var jy = -1595 + (33 * (days / 12053))
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
      jy += (days - 1) / 365
      days = (days - 1) % 365
    }
    val jm = if (days < 186) 1 + (days / 31) else 7 + ((days - 186) / 30)
    val jd = 1 + (if (days < 186) days % 31 else (days - 186) % 30)
    return Triple(jy, jm, jd)
  }

  /**
   * Formats active session timestamps in Asia/Tehran timezone using Persian relative/Jalali style:
   * "امروز، ۱۱:۵۳", "دیروز، ۲۲:۱۰", or "۲۵ آذر، ۱۴:۲۰".
   */
  fun formatSessionDateTime(lastUsedIso: String?, fallbackIso: String? = null): String {
    val millis = parseIsoMillis(lastUsedIso) ?: parseIsoMillis(fallbackIso) ?: return ""
    val cal = tehranCal.get() ?: Calendar.getInstance(TEHRAN_TZ)
    cal.timeZone = TEHRAN_TZ
    cal.timeInMillis = System.currentTimeMillis()
    val nowYear = cal.get(Calendar.YEAR)
    val nowDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    val nowMonth = cal.get(Calendar.MONTH) + 1
    val nowDay = cal.get(Calendar.DAY_OF_MONTH)
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yestYear = cal.get(Calendar.YEAR)
    val yestDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    cal.timeInMillis = millis
    val msgYear = cal.get(Calendar.YEAR)
    val msgDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    val timeStr = toPersianDigits(timeTehranFmt.get()?.format(millis).orEmpty())

    if (nowYear == msgYear && nowDayOfYear == msgDayOfYear) return "امروز، $timeStr"
    if (yestYear == msgYear && yestDayOfYear == msgDayOfYear) return "دیروز، $timeStr"

    return "${formatJalaliDate(
      msgYear,
      cal.get(Calendar.MONTH) + 1,
      cal.get(Calendar.DAY_OF_MONTH),
      nowYear,
      nowMonth,
      nowDay,
    )}، $timeStr"
  }

  /** Forces LTR rendering for handles (@username), phone numbers (+98...), and Latin tokens inside RTL text. */
  fun ltrIsolate(text: String): String = "\u2066$text\u2069"

  /** Isolates bidirectional text (e.g., mixed Persian/Latin sender names) so surrounding punctuation stays aligned. */
  fun bidiIsolate(text: String): String = "\u2068$text\u2069"

  private val VALID_HANDLE_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9_]{1,31}$""")

  fun isValidAsciiHandle(raw: String): Boolean =
    VALID_HANDLE_REGEX.matches(raw.trim().removePrefix("@"))

  fun formatHandle(username: String): String = ltrIsolate("@${username.trim().removePrefix("@")}")

  fun formatPhone(phone: String): String = ltrIsolate(phone.trim())

  private val yellowBadgeActiveCache =
    java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Boolean>>()
  private const val YELLOW_BADGE_CACHE_TTL_MS = 30_000L

  fun isYellowBadgeActive(isPremiumYellow: Boolean, expiresAtIso: String?): Boolean {
    if (!isPremiumYellow) return false
    val key = expiresAtIso?.trim().orEmpty()
    if (key.isEmpty()) return true
    val nowMs = System.currentTimeMillis()
    yellowBadgeActiveCache[key]?.let { (ts, cachedActive) ->
      if (nowMs - ts < YELLOW_BADGE_CACHE_TTL_MS) return cachedActive
    }
    val remaining = formatRemainingDays(key) ?: return true
    val active = remaining > 0
    if (yellowBadgeActiveCache.size >= 256) yellowBadgeActiveCache.clear()
    yellowBadgeActiveCache[key] = nowMs to active
    return active
  }

  private val redBadgeActiveCache =
    java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Boolean>>()
  private const val RED_BADGE_CACHE_TTL_MS = 30_000L

  fun isRedBadgeActive(isPremiumRed: Boolean, expiresAtIso: String?): Boolean {
    if (!isPremiumRed) return false
    val key = expiresAtIso?.trim().orEmpty()
    if (key.isEmpty()) return true
    val nowMs = System.currentTimeMillis()
    redBadgeActiveCache[key]?.let { (ts, cachedActive) ->
      if (nowMs - ts < RED_BADGE_CACHE_TTL_MS) return cachedActive
    }
    val remaining = formatRemainingDays(key) ?: return true
    val active = remaining > 0
    if (redBadgeActiveCache.size >= 256) redBadgeActiveCache.clear()
    redBadgeActiveCache[key] = nowMs to active
    return active
  }

  fun formatDeviceName(raw: String?, platform: String?): String {
    val cleaned = raw?.trim().orEmpty()
    val looksLikeUa =
      cleaned.startsWith("Mozilla/", ignoreCase = true) ||
        cleaned.contains("AppleWebKit", ignoreCase = true) ||
        cleaned.contains("Gecko", ignoreCase = true) ||
        (cleaned.contains("(") && cleaned.contains(")"))

    if (looksLikeUa) {
      val lower = cleaned.lowercase(Locale.US)
      val browser =
        when {
          "edg/" in lower || "edge/" in lower -> "Edge"
          "opr/" in lower || "opera" in lower -> "Opera"
          "chrome/" in lower || "crios/" in lower -> "Chrome"
          "firefox/" in lower || "fxios/" in lower -> "Firefox"
          "safari/" in lower -> "Safari"
          else -> null
        }
      val os =
        when {
          "windows" in lower -> "Windows"
          "android" in lower -> "Android"
          "iphone" in lower || "ipad" in lower || "ios" in lower -> "iOS"
          "mac os x" in lower || "macintosh" in lower || "macos" in lower -> "macOS"
          "linux" in lower -> "Linux"
          else -> null
        }
      return when {
        browser != null && os != null -> "مرورگر ${ltrIsolate(browser)} • ${ltrIsolate(os)}"
        browser != null -> "مرورگر ${ltrIsolate(browser)}"
        os != null -> "وب‌اپ کاردینال • ${ltrIsolate(os)}"
        else -> "مرورگر وب"
      }
    }

    if (cleaned.isNotBlank()) return cleaned

    return when (platform?.lowercase(Locale.US)) {
      "android" -> "اپ اندروید کاردینال"
      "ios" -> "اپ آیفون کاردینال"
      "web" -> "وب‌اپ کاردینال"
      else -> "دستگاه"
    }
  }

  fun formatAutoDelete(seconds: Int): String =
    when (seconds) {
      0 -> "غیرفعال"
      3600 -> "۱ ساعت"
      86400 -> "۱ روز"
      604800 -> "۱ هفته"
      2592000 -> "۱ ماه"
      else -> "${formatInt(seconds)} ثانیه"
    }

  fun formatAutoDeleteShort(seconds: Int): String =
    when (seconds) {
      3600 -> "۱س"
      86400 -> "۱ر"
      604800 -> "۱ه"
      2592000 -> "۱م"
      else -> if (seconds > 0) "${formatInt(seconds)}ث" else ""
    }

  fun formatScheduleDisplay(iso: String?): String {
    val millis = parseIsoMillis(iso) ?: return iso.orEmpty()
    val calNow = Calendar.getInstance()
    val calMsg = Calendar.getInstance().apply { timeInMillis = millis }
    val timeStr = toPersianDigits(timeLocalFmt.get()?.apply { timeZone = TimeZone.getDefault() }?.format(Date(millis)).orEmpty())
    return "${formatJalaliDate(
      calMsg.get(Calendar.YEAR),
      calMsg.get(Calendar.MONTH) + 1,
      calMsg.get(Calendar.DAY_OF_MONTH),
      calNow.get(Calendar.YEAR),
      calNow.get(Calendar.MONTH) + 1,
      calNow.get(Calendar.DAY_OF_MONTH),
    )} • $timeStr"
  }

  /**
   * Trims trailing punctuation from detected URLs while keeping balanced parentheses
   * (e.g. Wikipedia links like https://en.wikipedia.org/wiki/Foo_(bar)).
   */
  fun trimTrailingUrlPunctuation(rawUrl: String): String {
    var url = rawUrl
    val simpleTrailing = setOf('.', ',', '!', '?', ';', ':', '،', '؛', '؟', ']', '}', '>', '"', '\'')
    while (url.isNotEmpty()) {
      val last = url.last()
      if (last in simpleTrailing) {
        url = url.dropLast(1)
      } else if (last == ')') {
        val openCount = url.count { it == '(' }
        val closeCount = url.count { it == ')' }
        if (closeCount > openCount) {
          url = url.dropLast(1)
        } else {
          break
        }
      } else {
        break
      }
    }
    return url
  }

  /**
   * Checks if text consists purely of 1..3 emojis (for Jumbo Emoji display).
   */
  fun isJumboEmoji(raw: String?): Boolean {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty() || text.length > 24) return false
    var i = 0
    var emojiCount = 0
    while (i < text.length) {
      val cp = text.codePointAt(i)
      val charCount = Character.charCount(cp)
      when {
        cp == 0x200D || cp == 0xFE0F || cp == 0xFE0E -> Unit // ZWJ / variation selector
        cp in 0x1F3FB..0x1F3FF -> Unit // skin tone modifier
        cp.isWhitespace() -> Unit
        isEmojiCodePoint(cp) -> emojiCount++
        else -> return false
      }
      i += charCount
    }
    return emojiCount in 1..3
  }

  private fun isEmojiCodePoint(cp: Int): Boolean =
    cp in 0x1F300..0x1FAFF ||
      cp in 0x2600..0x27BF ||
      cp in 0x2300..0x23FF ||
      cp in 0x1F1E6..0x1F1FF ||
      cp in 0x2B00..0x2BFF ||
      cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139 ||
      cp == 0x2194 || cp == 0x2195 || cp == 0x21A9 || cp == 0x21AA ||
      cp == 0x231A || cp == 0x231B || cp == 0x2934 || cp == 0x2935 ||
      cp == 0x2B05 || cp == 0x2B06 || cp == 0x2B07 || cp == 0x2B1B ||
      cp == 0x2B1C || cp == 0x2B50 || cp == 0x2B55 || cp == 0x3030 ||
      cp == 0x303D || cp == 0x3297 || cp == 0x3299

  fun processSlashCommand(input: String): String {
    val trimmed = input.trim()
    return when (trimmed.lowercase(Locale.US)) {
      "/shrug" -> "¯\\_(ツ)_/¯"
      "/time" -> {
        val fmt = timeLocalFmt.get()?.apply { timeZone = TimeZone.getDefault() }
        "🕒 ساعت اکنون: ${toPersianDigits(fmt?.format(Date()).orEmpty())}"
      }
      "/date" -> {
        val calNow = Calendar.getInstance()
        val nowY = calNow.get(Calendar.YEAR)
        val nowM = calNow.get(Calendar.MONTH) + 1
        val nowD = calNow.get(Calendar.DAY_OF_MONTH)
        "📅 تاریخ امروز: ${formatJalaliDate(nowY, nowM, nowD, nowY, nowM, nowD)}"
      }
      "/flip" -> if (kotlin.random.Random.nextBoolean()) "🪙 شیر" else "🪙 خط"
      "/roll" -> "🎲 عدد تاس: ${formatInt(kotlin.random.Random.nextInt(1, 7))}"
      else -> input
    }
  }

  fun toEnglishDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      when (ch) {
        in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
        in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }

  private val PHONE_CLEANUP_REGEX = Regex("[\\s\\-()\\u200C\\u200E\\u200F]+")

  fun normalizePhoneInput(input: String): String =
    toEnglishDigits(input).replace(PHONE_CLEANUP_REGEX, "").trim()
}

fun ChatDto.isSupportBotChat(): Boolean =
  isSupportBot ||
    (type == "private" &&
      peer != null &&
      (peer.isSupportBot || peer.username.equals("support", ignoreCase = true)))

fun ChatDto.isSavedChat(): Boolean = type == "saved"

fun ChatDto.effectiveIsVerifiedBlue(): Boolean =
  isSavedChat() || isSupportBotChat() || isVerifiedBlue || (peer?.isVerifiedBlue == true)

fun com.example.data.model.UserDto.hasActiveRedBadge(): Boolean =
  Formatters.isRedBadgeActive(isPremiumRed || canAccessAnimeHome, redBadgeExpiresAt)

fun ChatDto.hasActivePeerRedBadge(): Boolean =
  type == "private" &&
    !isSavedChat() &&
    !isSupportBotChat() &&
    Formatters.isRedBadgeActive(
      isPremiumRed || (peer?.isPremiumRed == true),
      redBadgeExpiresAt ?: peer?.redBadgeExpiresAt,
    )

fun com.example.data.model.UserDto.hasVipOrOfficialBadge(): Boolean =
  isVerifiedBlue ||
    isSupportBot ||
    Formatters.isYellowBadgeActive(isPremiumYellow, yellowBadgeExpiresAt) ||
    hasActiveRedBadge()

fun com.example.data.model.MessageSenderDto.hasVipOrOfficialBadge(): Boolean =
  isVerifiedBlue ||
    isSupportBot ||
    Formatters.isYellowBadgeActive(isPremiumYellow, yellowBadgeExpiresAt) ||
    Formatters.isRedBadgeActive(isPremiumRed || canAccessAnimeHome, redBadgeExpiresAt)

fun com.example.data.model.BadgeStatusDto.hasVipOrOfficialBadge(): Boolean =
  isVerifiedBlue ||
    Formatters.isYellowBadgeActive(isPremiumYellow, yellowBadgeExpiresAt) ||
    Formatters.isRedBadgeActive((isPremiumRed == true) || (canAccessAnimeHome == true), redBadgeExpiresAt)

fun com.example.data.model.OnlineUserStatusDto.hasVipOrOfficialBadge(): Boolean =
  (isVerifiedBlue == true) ||
    Formatters.isYellowBadgeActive(isPremiumYellow == true, yellowBadgeExpiresAt) ||
    Formatters.isRedBadgeActive((isPremiumRed == true) || (canAccessAnimeHome == true), redBadgeExpiresAt)

fun com.example.data.model.MessageReaderDto.hasVipOrOfficialBadge(): Boolean =
  isVerifiedBlue ||
    Formatters.isYellowBadgeActive(isPremiumYellow, yellowBadgeExpiresAt) ||
    Formatters.isRedBadgeActive(isPremiumRed, redBadgeExpiresAt)

fun com.example.data.model.PollVoterDto.hasVipOrOfficialBadge(): Boolean =
  isVerifiedBlue ||
    Formatters.isYellowBadgeActive(isPremiumYellow, yellowBadgeExpiresAt) ||
    Formatters.isRedBadgeActive(isPremiumRed, redBadgeExpiresAt)

private fun Int.isWhitespace(): Boolean = Character.isWhitespace(this)

data class GlassButton(val label: String, val url: String)

data class ParsedGlassBody(
  val cleanText: String,
  val buttons: List<GlassButton>,
)

object GlassButtonParser {
  private val GLASS_LINK_REGEX = Regex("""\[([^\]\n]{1,80})\]\((https?://[^\s\)\n]+)\)""")
  private val MULTI_NEWLINE_REGEX = Regex("\n{3,}")
  private val MULTI_WHITESPACE_REGEX = Regex("\\s+")

  /**
   * Parses markdown-style glass buttons `[Label](https://url)` out of message body text
   * and returns cleaned body text (stripped of matched tokens) alongside extracted buttons.
   */
  fun parse(raw: String): ParsedGlassBody {
    if (raw.isEmpty() || !raw.contains("](")) {
      return ParsedGlassBody(cleanText = raw.trim(), buttons = emptyList())
    }
    val buttons = mutableListOf<GlassButton>()
    val stripped = GLASS_LINK_REGEX.replace(raw) { match ->
      val label = match.groupValues[1].trim()
      val url = match.groupValues[2].trim()
      if (label.isNotEmpty() && url.isNotEmpty()) {
        buttons.add(GlassButton(label = label, url = url))
      }
      ""
    }
    val cleanLines =
      stripped.lines()
        .map { it.trimEnd() }
        .joinToString("\n")
        .replace(MULTI_NEWLINE_REGEX, "\n\n")
        .trim()
    return ParsedGlassBody(cleanText = cleanLines, buttons = buttons)
  }

  private val previewCache = android.util.LruCache<String, String>(400)

  /** Formats message previews (Chat List & Reply quotes) by replacing `[label](url)` with `🔗 label`. */
  fun formatPreview(raw: String): String {
    if (raw.isEmpty()) return raw
    com.example.data.anime.AnimeShareCodec.previewLabel(raw)?.let { return it }
    if (!raw.contains("](")) return raw
    previewCache.get(raw)?.let { return it }
    val formatted = GLASS_LINK_REGEX.replace(raw) { match ->
      "🔗 ${match.groupValues[1].trim()}"
    }.replace(MULTI_WHITESPACE_REGEX, " ").trim()
    previewCache.put(raw, formatted)
    return formatted
  }
}


