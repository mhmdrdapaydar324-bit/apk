package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserDto
import com.example.data.remote.NetworkModule
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "cardinal_session")

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

data class DownloadPreferences(
  val autoDownloadImagesWifi: Boolean = false,
  val autoDownloadVoiceWifi: Boolean = true,
  val autoDownloadMobileData: Boolean = false,
  val autoDownloadMaxMb: Int = 5,
  val retentionDays: Int = 0, // 0 = forever
  val autoPlayGifs: Boolean = true,
)

class SessionPreferences(private val context: Context) {
  private val tokenKey = stringPreferencesKey("auth_token")
  private val userIdKey = longPreferencesKey("user_id")
  private val userJsonKey = stringPreferencesKey("user_json")
  private val sinceMessageIdKey = longPreferencesKey("since_message_id")
  private val sinceEditedAtKey = stringPreferencesKey("since_edited_at")
  private val themeModeKey = stringPreferencesKey("theme_mode")
  private val wallpaperKey = stringPreferencesKey("chat_wallpaper")
  private val messageFontSizeKey = floatPreferencesKey("message_font_size")
  private val recentEmojisKey = stringPreferencesKey("recent_emojis_v1")
  private val downloadedHeavyAvatarsKey = stringSetPreferencesKey("downloaded_heavy_avatars_v1")
  private val backgroundSyncEnabledKey = booleanPreferencesKey("background_sync_enabled_v1")
  private val imeHeightPxKey = intPreferencesKey("ime_height_px_v1")
  private val hiddenDefaultTabsKey = stringSetPreferencesKey("hidden_default_tabs_v1")
  private val homeTabOrderKey = stringPreferencesKey("home_tab_order_v1")
  private val autoDownloadImagesWifiKey = booleanPreferencesKey("auto_download_images_wifi_v2")
  private val autoDownloadVoiceWifiKey = booleanPreferencesKey("auto_download_voice_wifi_v1")
  private val autoDownloadMobileDataKey = booleanPreferencesKey("auto_download_mobile_data_v1")
  private val autoDownloadMaxMbKey = intPreferencesKey("auto_download_max_mb_v1")
  private val downloadRetentionDaysKey = intPreferencesKey("download_retention_days_v1")
  private val autoPlayGifsKey = booleanPreferencesKey("auto_play_gifs_v1")
  private val emojiTrayModeKey = stringPreferencesKey("emoji_tray_mode_v1")
  private val ultraLiteModeKey = stringPreferencesKey("ultra_lite_mode_v1")

  @Volatile private var cachedToken: String? = null
  @Volatile private var cachedUserId: Long? = null
  @Volatile private var cachedSinceMessageId: Long = 0L
  @Volatile private var cachedSinceEditedAt: String? = null
  @Volatile private var syncCursorHydrated: Boolean = false
  @Volatile private var lastCursorPersistMs: Long = 0L
  @Volatile private var cursorDirty: Boolean = false
  private val cursorLock = Any()
  private val sessionGeneration = AtomicLong(0L)

  private val userAdapter = NetworkModule.moshi.adapter(UserDto::class.java)

  private val safeDataFlow: Flow<Preferences> =
    context.dataStore.data.catch { e ->
      if (e is IOException) emit(emptyPreferences()) else throw e
    }

  val tokenFlow: Flow<String?> =
    safeDataFlow.map { prefs ->
      prefs[tokenKey].also { cachedToken = it }
    }.distinctUntilChanged()

  val currentUserFlow: Flow<UserDto?> =
    safeDataFlow
      .map { prefs ->
        cachedUserId = prefs[userIdKey]
        prefs[userJsonKey]
      }
      .distinctUntilChanged()
      .map { json -> json?.let { runCatching { userAdapter.fromJson(it) }.getOrNull() } }
      .distinctUntilChanged()
      .flowOn(Dispatchers.Default)

  val themeModeFlow: Flow<ThemeMode> =
    safeDataFlow
      .map { prefs ->
        when (prefs[themeModeKey]) {
          ThemeMode.LIGHT.name -> ThemeMode.LIGHT
          ThemeMode.SYSTEM.name -> ThemeMode.SYSTEM
          else -> ThemeMode.DARK
        }
      }
      .distinctUntilChanged()

  val wallpaperFlow: Flow<String> =
    safeDataFlow
      .map { prefs -> prefs[wallpaperKey] ?: "default" }
      .distinctUntilChanged()

  val messageFontSizeFlow: Flow<Float> =
    safeDataFlow
      .map { prefs -> (prefs[messageFontSizeKey] ?: 14.5f).coerceIn(12f, 20f) }
      .distinctUntilChanged()

  val recentEmojisFlow: Flow<List<String>> =
    safeDataFlow
      .map { prefs ->
        val raw = prefs[recentEmojisKey].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split("\u001F").filter { it.isNotBlank() }.take(24)
      }
      .distinctUntilChanged()

  val downloadedHeavyAvatarsFlow: Flow<Set<String>> =
    safeDataFlow
      .map { prefs -> prefs[downloadedHeavyAvatarsKey] ?: emptySet() }
      .distinctUntilChanged()

  val backgroundSyncEnabledFlow: Flow<Boolean> =
    safeDataFlow
      .map { prefs -> prefs[backgroundSyncEnabledKey] ?: false }
      .distinctUntilChanged()

  val imeHeightPxFlow: Flow<Int> =
    safeDataFlow
      .map { prefs -> prefs[imeHeightPxKey] ?: 0 }
      .distinctUntilChanged()

  val hiddenDefaultTabsFlow: Flow<Set<String>> =
    safeDataFlow
      .map { prefs -> (prefs[hiddenDefaultTabsKey] ?: emptySet()).filterTo(mutableSetOf()) { it != "ALL" } }
      .distinctUntilChanged()

  val homeTabOrderFlow: Flow<List<String>> =
    safeDataFlow
      .map { prefs ->
        val raw = prefs[homeTabOrderKey].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split("\u001F").filter { it.isNotBlank() }.distinct()
      }
      .distinctUntilChanged()

  val downloadPreferencesFlow: Flow<DownloadPreferences> =
    safeDataFlow
      .map { prefs ->
        DownloadPreferences(
          autoDownloadImagesWifi = prefs[autoDownloadImagesWifiKey] ?: false,
          autoDownloadVoiceWifi = prefs[autoDownloadVoiceWifiKey] ?: true,
          autoDownloadMobileData = prefs[autoDownloadMobileDataKey] ?: false,
          autoDownloadMaxMb = (prefs[autoDownloadMaxMbKey] ?: 5).coerceIn(1, 200),
          retentionDays = prefs[downloadRetentionDaysKey] ?: 0,
          autoPlayGifs = prefs[autoPlayGifsKey] ?: true,
        )
      }
      .distinctUntilChanged()

  val emojiTrayModeFlow: Flow<String> =
    safeDataFlow
      .map { prefs -> if (prefs[emojiTrayModeKey] == "gif") "gif" else "emoji" }
      .distinctUntilChanged()

  val ultraLiteModeFlow: Flow<String> =
    safeDataFlow
      .map { prefs -> normalizeUltraLiteMode(prefs[ultraLiteModeKey]) }
      .distinctUntilChanged()

  suspend fun getUltraLiteMode(): String =
    normalizeUltraLiteMode(safeDataFlow.first()[ultraLiteModeKey])

  fun readDownloadPreferencesMirror(): DownloadPreferences {
    return runCatching {
      val sp = context.getSharedPreferences(DL_PREFS_MIRROR_NAME, Context.MODE_PRIVATE)
      DownloadPreferences(
        autoDownloadImagesWifi = sp.getBoolean("auto_img_wifi_v2", false),
        autoDownloadVoiceWifi = sp.getBoolean("auto_voice_wifi", true),
        autoDownloadMobileData = sp.getBoolean("auto_mobile", false),
        autoDownloadMaxMb = sp.getInt("auto_max_mb", 5).coerceIn(1, 200),
        retentionDays = sp.getInt("retention_days", 0).coerceAtLeast(0),
        autoPlayGifs = sp.getBoolean("auto_play_gifs", true),
      )
    }.getOrDefault(DownloadPreferences())
  }

  fun writeDownloadPreferencesMirror(prefs: DownloadPreferences) {
    runCatching {
      context
        .getSharedPreferences(DL_PREFS_MIRROR_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean("auto_img_wifi_v2", prefs.autoDownloadImagesWifi)
        .putBoolean("auto_voice_wifi", prefs.autoDownloadVoiceWifi)
        .putBoolean("auto_mobile", prefs.autoDownloadMobileData)
        .putInt("auto_max_mb", prefs.autoDownloadMaxMb.coerceIn(1, 200))
        .putInt("retention_days", prefs.retentionDays.coerceAtLeast(0))
        .putBoolean("auto_play_gifs", prefs.autoPlayGifs)
        .apply()
    }
  }

  suspend fun getToken(): String? =
    cachedToken ?: safeDataFlow.first()[tokenKey].also { cachedToken = it }

  suspend fun getUserId(): Long? =
    cachedUserId ?: safeDataFlow.first()[userIdKey].also { cachedUserId = it }

  private suspend fun ensureSyncCursorHydrated() {
    if (syncCursorHydrated) return
    val prefs = safeDataFlow.first()
    cachedSinceMessageId = prefs[sinceMessageIdKey] ?: 0L
    cachedSinceEditedAt = prefs[sinceEditedAtKey]
    syncCursorHydrated = true
  }

  suspend fun getSinceMessageId(): Long {
    ensureSyncCursorHydrated()
    return cachedSinceMessageId
  }

  suspend fun getSinceEditedAt(): String? {
    ensureSyncCursorHydrated()
    return cachedSinceEditedAt
  }

  suspend fun saveSession(token: String, user: UserDto) {
    cachedToken = token
    cachedUserId = user.id
    context.dataStore.edit { prefs ->
      val previousUserId = prefs[userIdKey]
      if (previousUserId != null && previousUserId != user.id) {
        prefs.remove(sinceMessageIdKey)
        prefs.remove(sinceEditedAtKey)
        cachedSinceMessageId = 0L
        cachedSinceEditedAt = null
        syncCursorHydrated = false
        cursorDirty = false
        lastCursorPersistMs = 0L
      }
      prefs[tokenKey] = token
      prefs[userIdKey] = user.id
      prefs[userJsonKey] = userAdapter.toJson(user)
    }
  }

  suspend fun updateUser(user: UserDto) {
    cachedUserId = user.id
    context.dataStore.edit { prefs ->
      prefs[userIdKey] = user.id
      prefs[userJsonKey] = userAdapter.toJson(user)
    }
  }

  suspend fun updateSyncCursor(latestMessageId: Long, syncTime: String?) {
    ensureSyncCursorHydrated()
    val shouldFlush =
      synchronized(cursorLock) {
        var messageIdAdvanced = false
        if (latestMessageId > cachedSinceMessageId) {
          cachedSinceMessageId = latestMessageId
          messageIdAdvanced = true
          cursorDirty = true
        }
        if (!syncTime.isNullOrBlank() && cachedSinceEditedAt != syncTime) {
          cachedSinceEditedAt = syncTime
          cursorDirty = true
        }
        val now = android.os.SystemClock.elapsedRealtime()
        cursorDirty && (messageIdAdvanced || now - lastCursorPersistMs >= 30_000L)
      }
    if (shouldFlush) {
      flushSyncCursor()
    }
  }

  suspend fun flushSyncCursor() {
    val gen: Long
    val idToSave: Long
    val editedToSave: String?
    synchronized(cursorLock) {
      if (!syncCursorHydrated || !cursorDirty) return
      gen = sessionGeneration.get()
      idToSave = cachedSinceMessageId
      editedToSave = cachedSinceEditedAt
      cursorDirty = false
      lastCursorPersistMs = android.os.SystemClock.elapsedRealtime()
    }
    context.dataStore.edit { prefs ->
      if (sessionGeneration.get() != gen) return@edit
      val current = prefs[sinceMessageIdKey] ?: 0L
      if (idToSave > current) {
        prefs[sinceMessageIdKey] = idToSave
      }
      if (!editedToSave.isNullOrBlank() && prefs[sinceEditedAtKey] != editedToSave) {
        prefs[sinceEditedAtKey] = editedToSave
      }
    }
  }

  suspend fun setDefaultTabVisible(tabName: String, visible: Boolean) {
    if (tabName == "ALL") return
    context.dataStore.edit { prefs ->
      val current = (prefs[hiddenDefaultTabsKey] ?: emptySet()).toMutableSet()
      current.remove("ALL")
      if (visible) {
        current.remove(tabName)
      } else {
        current.add(tabName)
      }
      prefs[hiddenDefaultTabsKey] = current
    }
  }

  suspend fun saveHomeTabOrder(ids: List<String>) {
    val clean = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    context.dataStore.edit { prefs ->
      if (clean.isEmpty()) prefs.remove(homeTabOrderKey)
      else prefs[homeTabOrderKey] = clean.joinToString("\u001F")
    }
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.dataStore.edit { prefs -> prefs[themeModeKey] = mode.name }
  }

  suspend fun setWallpaper(wallpaper: String) {
    context.dataStore.edit { prefs -> prefs[wallpaperKey] = wallpaper }
  }

  suspend fun setMessageFontSize(sizeSp: Float) {
    context.dataStore.edit { prefs -> prefs[messageFontSizeKey] = sizeSp.coerceIn(12f, 20f) }
  }

  suspend fun recordRecentEmoji(emoji: String) {
    val clean = emoji.trim()
    if (clean.isEmpty()) return
    context.dataStore.edit { prefs ->
      val existing =
        prefs[recentEmojisKey].orEmpty()
          .split("\u001F")
          .filter { it.isNotBlank() && it != clean }
      val updated = (listOf(clean) + existing).take(24)
      prefs[recentEmojisKey] = updated.joinToString("\u001F")
    }
  }

  suspend fun markHeavyAvatarDownloaded(url: String) {
    val clean = url.trim()
    if (clean.isEmpty()) return
    context.dataStore.edit { prefs ->
      val current = prefs[downloadedHeavyAvatarsKey] ?: emptySet()
      if (clean !in current) {
        prefs[downloadedHeavyAvatarsKey] = current + clean
      }
    }
  }

  suspend fun clearDownloadedHeavyAvatars() {
    context.dataStore.edit { prefs ->
      prefs.remove(downloadedHeavyAvatarsKey)
    }
  }

  suspend fun isBackgroundSyncEnabled(): Boolean =
    safeDataFlow.first()[backgroundSyncEnabledKey] ?: false

  suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
    context.dataStore.edit { prefs ->
      prefs[backgroundSyncEnabledKey] = enabled
    }
  }

  suspend fun saveImeHeightPx(heightPx: Int) {
    if (heightPx <= 0) return
    context.dataStore.edit { prefs ->
      if (prefs[imeHeightPxKey] != heightPx) {
        prefs[imeHeightPxKey] = heightPx
      }
    }
  }

  suspend fun setAutoDownloadImagesWifi(enabled: Boolean) {
    context.dataStore.edit { it[autoDownloadImagesWifiKey] = enabled }
    runCatching {
      context.getSharedPreferences(DL_PREFS_MIRROR_NAME, Context.MODE_PRIVATE)
        .edit().putBoolean("auto_img_wifi_v2", enabled).apply()
    }
  }

  suspend fun setAutoDownloadVoiceWifi(enabled: Boolean) {
    context.dataStore.edit { it[autoDownloadVoiceWifiKey] = enabled }
    runCatching {
      context.getSharedPreferences(DL_PREFS_MIRROR_NAME, Context.MODE_PRIVATE)
        .edit().putBoolean("auto_voice_wifi", enabled).apply()
    }
  }

  suspend fun setAutoDownloadMobileData(enabled: Boolean) {
    context.dataStore.edit { it[autoDownloadMobileDataKey] = enabled }
    runCatching {
      context.getSharedPreferences(DL_PREFS_MIRROR_NAME, Context.MODE_PRIVATE)
        .edit().putBoolean("auto_mobile", enabled).apply()
    }
  }

  suspend fun setAutoDownloadMaxMb(maxMb: Int) {
    val safe = maxMb.coerceIn(1, 200)
    context.dataStore.edit { it[autoDownloadMaxMbKey] = safe }
    runCatching {
      context.getSharedPreferences(DL_PREFS_MIRROR_NAME, Context.MODE_PRIVATE)
        .edit().putInt("auto_max_mb", safe).apply()
    }
  }

  suspend fun setDownloadRetentionDays(days: Int) {
    val safe = days.coerceAtLeast(0)
    context.dataStore.edit { it[downloadRetentionDaysKey] = safe }
    runCatching {
      context.getSharedPreferences(DL_PREFS_MIRROR_NAME, Context.MODE_PRIVATE)
        .edit().putInt("retention_days", safe).apply()
    }
  }

  suspend fun setAutoPlayGifs(enabled: Boolean) {
    context.dataStore.edit { it[autoPlayGifsKey] = enabled }
    runCatching {
      context.getSharedPreferences(DL_PREFS_MIRROR_NAME, Context.MODE_PRIVATE)
        .edit().putBoolean("auto_play_gifs", enabled).apply()
    }
  }

  suspend fun setEmojiTrayMode(mode: String) {
    val normalized = if (mode == "gif") "gif" else "emoji"
    context.dataStore.edit { it[emojiTrayModeKey] = normalized }
  }

  suspend fun setUltraLiteMode(mode: String) {
    val normalized = normalizeUltraLiteMode(mode)
    context.dataStore.edit { it[ultraLiteModeKey] = normalized }
  }

  private fun normalizeUltraLiteMode(raw: String?): String =
    when (raw) {
      "on", "off" -> raw
      else -> "auto"
    }

  suspend fun clearSession() {
    synchronized(cursorLock) {
      sessionGeneration.incrementAndGet()
      cachedToken = null
      cachedUserId = null
      cachedSinceMessageId = 0L
      cachedSinceEditedAt = null
      syncCursorHydrated = false
      cursorDirty = false
      lastCursorPersistMs = 0L
    }
    context.dataStore.edit { prefs ->
      val savedTheme = prefs[themeModeKey]
      val savedWallpaper = prefs[wallpaperKey]
      val savedFontSize = prefs[messageFontSizeKey]
      val savedRecentEmojis = prefs[recentEmojisKey]
      val savedImeHeight = prefs[imeHeightPxKey]
      val savedBgSync = prefs[backgroundSyncEnabledKey]
      val savedHiddenTabs = prefs[hiddenDefaultTabsKey]
      val savedTabOrder = prefs[homeTabOrderKey]
      val savedAutoImgWifi = prefs[autoDownloadImagesWifiKey]
      val savedAutoVoiceWifi = prefs[autoDownloadVoiceWifiKey]
      val savedAutoMobile = prefs[autoDownloadMobileDataKey]
      val savedAutoMaxMb = prefs[autoDownloadMaxMbKey]
      val savedRetention = prefs[downloadRetentionDaysKey]
      val savedAutoPlayGifs = prefs[autoPlayGifsKey]
      val savedEmojiTrayMode = prefs[emojiTrayModeKey]
      val savedUltraLiteMode = prefs[ultraLiteModeKey]
      prefs.clear()
      if (savedTheme != null) prefs[themeModeKey] = savedTheme
      if (savedWallpaper != null) prefs[wallpaperKey] = savedWallpaper
      if (savedFontSize != null) prefs[messageFontSizeKey] = savedFontSize
      if (savedRecentEmojis != null) prefs[recentEmojisKey] = savedRecentEmojis
      if (savedImeHeight != null) prefs[imeHeightPxKey] = savedImeHeight
      if (savedBgSync != null) prefs[backgroundSyncEnabledKey] = savedBgSync
      if (savedHiddenTabs != null) prefs[hiddenDefaultTabsKey] = savedHiddenTabs
      if (savedTabOrder != null) prefs[homeTabOrderKey] = savedTabOrder
      if (savedAutoImgWifi != null) prefs[autoDownloadImagesWifiKey] = savedAutoImgWifi
      if (savedAutoVoiceWifi != null) prefs[autoDownloadVoiceWifiKey] = savedAutoVoiceWifi
      if (savedAutoMobile != null) prefs[autoDownloadMobileDataKey] = savedAutoMobile
      if (savedAutoMaxMb != null) prefs[autoDownloadMaxMbKey] = savedAutoMaxMb
      if (savedRetention != null) prefs[downloadRetentionDaysKey] = savedRetention
      if (savedAutoPlayGifs != null) prefs[autoPlayGifsKey] = savedAutoPlayGifs
      if (savedEmojiTrayMode != null) prefs[emojiTrayModeKey] = savedEmojiTrayMode
      if (savedUltraLiteMode != null) prefs[ultraLiteModeKey] = savedUltraLiteMode
    }
  }

  companion object {
    private const val DL_PREFS_MIRROR_NAME = "cardinal_dl_prefs_mirror"
  }
}

