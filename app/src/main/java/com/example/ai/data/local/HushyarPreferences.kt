package com.example.ai.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray

enum class AiLangMode(val labelFa: String, val subtitleFa: String) {
  AUTO("خودکار", "هماهنگ با زبان آخرین پاسخ شخصیت"),
  ALWAYS_EN("همیشه انگلیسی", "ترجمه پیام شما به انگلیسی قبل از ارسال"),
  ONLY_FA("فقط فارسی", "ارسال مستقیم پیام شما بدون ترجمه"),
}

data class HushyarSettings(
  val translateEnabled: Boolean = true,
  val langMode: AiLangMode = AiLangMode.AUTO,
  val showOriginalDefault: Boolean = false,
  val recentSearches: List<String> = emptyList(),
)

private val Context.hushyarPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "hushyar_ai_prefs",
)

class HushyarPreferences(private val context: Context) {

  private val keyTranslateEnabled = booleanPreferencesKey("translate_enabled")
  private val keyLangMode = stringPreferencesKey("lang_mode")
  private val keyShowOriginalDefault = booleanPreferencesKey("show_original_default")
  private val keyRecentSearches = stringPreferencesKey("recent_searches_json")

  val settingsFlow: Flow<HushyarSettings> =
    context.hushyarPrefsDataStore.data.map { prefs ->
      val modeName = prefs[keyLangMode] ?: AiLangMode.AUTO.name
      val mode = runCatching { AiLangMode.valueOf(modeName) }.getOrDefault(AiLangMode.AUTO)
      val recent = parseRecentSearches(prefs[keyRecentSearches])
      HushyarSettings(
        translateEnabled = prefs[keyTranslateEnabled] ?: true,
        langMode = mode,
        showOriginalDefault = prefs[keyShowOriginalDefault] ?: false,
        recentSearches = recent,
      )
    }

  suspend fun getSettings(): HushyarSettings = settingsFlow.first()

  suspend fun setTranslateEnabled(enabled: Boolean) {
    context.hushyarPrefsDataStore.edit { it[keyTranslateEnabled] = enabled }
  }

  suspend fun setLangMode(mode: AiLangMode) {
    context.hushyarPrefsDataStore.edit { it[keyLangMode] = mode.name }
  }

  suspend fun setShowOriginalDefault(showOriginal: Boolean) {
    context.hushyarPrefsDataStore.edit { it[keyShowOriginalDefault] = showOriginal }
  }

  suspend fun addRecentSearch(query: String) {
    val clean = query.trim()
    if (clean.isEmpty()) return
    context.hushyarPrefsDataStore.edit { prefs ->
      val current = parseRecentSearches(prefs[keyRecentSearches])
      val updated = (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) })
        .take(MAX_RECENT_SEARCHES)
      val arr = JSONArray()
      updated.forEach { arr.put(it) }
      prefs[keyRecentSearches] = arr.toString()
    }
  }

  suspend fun removeRecentSearch(query: String) {
    context.hushyarPrefsDataStore.edit { prefs ->
      val current = parseRecentSearches(prefs[keyRecentSearches])
      val updated = current.filterNot { it.equals(query.trim(), ignoreCase = true) }
      val arr = JSONArray()
      updated.forEach { arr.put(it) }
      prefs[keyRecentSearches] = arr.toString()
    }
  }

  suspend fun clearRecentSearches() {
    context.hushyarPrefsDataStore.edit { it.remove(keyRecentSearches) }
  }

  private fun parseRecentSearches(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList<String> {
        for (i in 0 until arr.length()) {
          val s = arr.optString(i).trim()
          if (s.isNotEmpty() && none { it.equals(s, ignoreCase = true) }) {
            add(s)
          }
        }
      }.take(MAX_RECENT_SEARCHES)
    }.getOrDefault(emptyList())
  }

  companion object {
    const val MAX_RECENT_SEARCHES = 8
  }
}
