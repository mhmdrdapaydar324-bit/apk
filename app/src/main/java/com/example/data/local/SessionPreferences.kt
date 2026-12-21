package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserDto
import com.example.data.remote.NetworkModule
import java.io.IOException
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

  @Volatile private var cachedSinceMessageId: Long = 0L
  @Volatile private var cachedSinceEditedAt: String? = null
  @Volatile private var syncCursorHydrated: Boolean = false
  @Volatile private var lastCursorPersistMs: Long = 0L
  @Volatile private var cursorDirty: Boolean = false

  private val userAdapter = NetworkModule.moshi.adapter(UserDto::class.java)

  private val safeDataFlow: Flow<Preferences> =
    context.dataStore.data.catch { e ->
      if (e is IOException) emit(emptyPreferences()) else throw e
    }

  val tokenFlow: Flow<String?> =
    safeDataFlow.map { it[tokenKey] }.distinctUntilChanged()

  val currentUserFlow: Flow<UserDto?> =
    safeDataFlow
      .map { it[userJsonKey] }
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

  suspend fun getToken(): String? = safeDataFlow.first()[tokenKey]

  suspend fun getUserId(): Long? = safeDataFlow.first()[userIdKey]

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
    context.dataStore.edit { prefs ->
      prefs[userIdKey] = user.id
      prefs[userJsonKey] = userAdapter.toJson(user)
    }
  }

  suspend fun updateSyncCursor(latestMessageId: Long, syncTime: String?) {
    ensureSyncCursorHydrated()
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
    if (cursorDirty && (messageIdAdvanced || now - lastCursorPersistMs >= 30_000L)) {
      flushSyncCursor()
    }
  }

  suspend fun flushSyncCursor() {
    if (!syncCursorHydrated || !cursorDirty) return
    val idToSave = cachedSinceMessageId
    val editedToSave = cachedSinceEditedAt
    cursorDirty = false
    lastCursorPersistMs = android.os.SystemClock.elapsedRealtime()
    context.dataStore.edit { prefs ->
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

  suspend fun clearSession() {
    cachedSinceMessageId = 0L
    cachedSinceEditedAt = null
    syncCursorHydrated = false
    cursorDirty = false
    lastCursorPersistMs = 0L
    context.dataStore.edit { prefs ->
      val savedTheme = prefs[themeModeKey]
      val savedWallpaper = prefs[wallpaperKey]
      val savedFontSize = prefs[messageFontSizeKey]
      val savedRecentEmojis = prefs[recentEmojisKey]
      val savedImeHeight = prefs[imeHeightPxKey]
      val savedBgSync = prefs[backgroundSyncEnabledKey]
      val savedHiddenTabs = prefs[hiddenDefaultTabsKey]
      val savedTabOrder = prefs[homeTabOrderKey]
      prefs.clear()
      if (savedTheme != null) prefs[themeModeKey] = savedTheme
      if (savedWallpaper != null) prefs[wallpaperKey] = savedWallpaper
      if (savedFontSize != null) prefs[messageFontSizeKey] = savedFontSize
      if (savedRecentEmojis != null) prefs[recentEmojisKey] = savedRecentEmojis
      if (savedImeHeight != null) prefs[imeHeightPxKey] = savedImeHeight
      if (savedBgSync != null) prefs[backgroundSyncEnabledKey] = savedBgSync
      if (savedHiddenTabs != null) prefs[hiddenDefaultTabsKey] = savedHiddenTabs
      if (savedTabOrder != null) prefs[homeTabOrderKey] = savedTabOrder
    }
  }
}

