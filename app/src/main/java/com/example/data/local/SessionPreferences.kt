package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserDto
import com.example.data.remote.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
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

  private val userAdapter = NetworkModule.moshi.adapter(UserDto::class.java)

  val tokenFlow: Flow<String?> =
    context.dataStore.data.map { it[tokenKey] }.distinctUntilChanged()

  val currentUserFlow: Flow<UserDto?> =
    context.dataStore.data
      .map { it[userJsonKey] }
      .distinctUntilChanged()
      .map { json -> json?.let { runCatching { userAdapter.fromJson(it) }.getOrNull() } }
      .distinctUntilChanged()
      .flowOn(Dispatchers.Default)

  val themeModeFlow: Flow<ThemeMode> =
    context.dataStore.data
      .map { prefs ->
        when (prefs[themeModeKey]) {
          ThemeMode.LIGHT.name -> ThemeMode.LIGHT
          ThemeMode.SYSTEM.name -> ThemeMode.SYSTEM
          else -> ThemeMode.DARK
        }
      }
      .distinctUntilChanged()

  val wallpaperFlow: Flow<String> =
    context.dataStore.data
      .map { prefs -> prefs[wallpaperKey] ?: "default" }
      .distinctUntilChanged()

  val messageFontSizeFlow: Flow<Float> =
    context.dataStore.data
      .map { prefs -> (prefs[messageFontSizeKey] ?: 14.5f).coerceIn(12f, 20f) }
      .distinctUntilChanged()

  val recentEmojisFlow: Flow<List<String>> =
    context.dataStore.data
      .map { prefs ->
        val raw = prefs[recentEmojisKey].orEmpty()
        if (raw.isBlank()) emptyList()
        else raw.split("\u001F").filter { it.isNotBlank() }.take(24)
      }
      .distinctUntilChanged()

  val downloadedHeavyAvatarsFlow: Flow<Set<String>> =
    context.dataStore.data
      .map { prefs -> prefs[downloadedHeavyAvatarsKey] ?: emptySet() }
      .distinctUntilChanged()

  val backgroundSyncEnabledFlow: Flow<Boolean> =
    context.dataStore.data
      .map { prefs -> prefs[backgroundSyncEnabledKey] ?: false }
      .distinctUntilChanged()

  val imeHeightPxFlow: Flow<Int> =
    context.dataStore.data
      .map { prefs -> prefs[imeHeightPxKey] ?: 0 }
      .distinctUntilChanged()

  suspend fun getToken(): String? = context.dataStore.data.first()[tokenKey]

  suspend fun getUserId(): Long? = context.dataStore.data.first()[userIdKey]

  suspend fun getSinceMessageId(): Long = context.dataStore.data.first()[sinceMessageIdKey] ?: 0L

  suspend fun getSinceEditedAt(): String? = context.dataStore.data.first()[sinceEditedAtKey]

  suspend fun saveSession(token: String, user: UserDto) {
    context.dataStore.edit { prefs ->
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
    context.dataStore.edit { prefs ->
      val current = prefs[sinceMessageIdKey] ?: 0L
      if (latestMessageId > current) {
        prefs[sinceMessageIdKey] = latestMessageId
      }
      if (!syncTime.isNullOrBlank() && prefs[sinceEditedAtKey] != syncTime) {
        prefs[sinceEditedAtKey] = syncTime
      }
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
    context.dataStore.data.first()[backgroundSyncEnabledKey] ?: false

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
    context.dataStore.edit { prefs ->
      val savedTheme = prefs[themeModeKey]
      val savedWallpaper = prefs[wallpaperKey]
      val savedFontSize = prefs[messageFontSizeKey]
      val savedRecentEmojis = prefs[recentEmojisKey]
      val savedImeHeight = prefs[imeHeightPxKey]
      val savedBgSync = prefs[backgroundSyncEnabledKey]
      prefs.clear()
      if (savedTheme != null) prefs[themeModeKey] = savedTheme
      if (savedWallpaper != null) prefs[wallpaperKey] = savedWallpaper
      if (savedFontSize != null) prefs[messageFontSizeKey] = savedFontSize
      if (savedRecentEmojis != null) prefs[recentEmojisKey] = savedRecentEmojis
      if (savedImeHeight != null) prefs[imeHeightPxKey] = savedImeHeight
      if (savedBgSync != null) prefs[backgroundSyncEnabledKey] = savedBgSync
    }
  }
}

