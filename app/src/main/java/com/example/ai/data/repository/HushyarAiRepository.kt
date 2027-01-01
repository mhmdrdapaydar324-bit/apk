package com.example.ai.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.ai.data.local.AiCharacterEntity
import com.example.ai.data.local.AiChatEntity
import com.example.ai.data.local.AiChatListItem
import com.example.ai.data.local.AiLangMode
import com.example.ai.data.local.AiMessageEntity
import com.example.ai.data.local.AiSearchCacheEntity
import com.example.ai.data.local.HushyarAiDatabase
import com.example.ai.data.local.HushyarCredentials
import com.example.ai.data.local.HushyarPreferences
import com.example.ai.data.local.HushyarSecureTokenStore
import com.example.ai.data.local.HushyarSettings
import com.example.ai.data.remote.HushyarTokenExpiredException
import com.example.ai.data.remote.HushyarTranslator
import com.example.ai.data.remote.PolyBuzzApiClient
import com.example.ai.data.remote.PolyBuzzSearchResult
import com.example.ai.data.remote.TempMailClient
import com.example.ai.data.remote.TranslationResult
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed class HushyarAuthState {
  data object Checking : HushyarAuthState()
  data class SignedOut(val message: String? = null) : HushyarAuthState()
  data object SignedIn : HushyarAuthState()
}

sealed class AutoRegisterState {
  data object Idle : AutoRegisterState()
  data class Running(
    val phaseLabel: String,
    val elapsedSeconds: Int,
    val attempt: Int,
    val maxAttempts: Int = 3,
  ) : AutoRegisterState()
  data class Failed(val message: String) : AutoRegisterState()
  data class Succeeded(val isAccountSwitch: Boolean) : AutoRegisterState()
}

data class OutgoingTranslation(
  val textSent: String,
  val targetLang: String,
  val wasTranslated: Boolean,
  val translationFailed: Boolean,
)

class HushyarAiRepository(
  private val context: Context,
  private val appScope: CoroutineScope,
) {

  private val db: HushyarAiDatabase = HushyarAiDatabase.getInstance(context)
  val dao = db.dao()
  val prefs = HushyarPreferences(context)
  val tokenStore = HushyarSecureTokenStore(context)
  val api = PolyBuzzApiClient()
  val tempMail = TempMailClient()
  val translator = HushyarTranslator(dao)

  private val _authState = MutableStateFlow<HushyarAuthState>(HushyarAuthState.Checking)
  val authState: StateFlow<HushyarAuthState> = _authState.asStateFlow()

  private val _autoRegisterState = MutableStateFlow<AutoRegisterState>(AutoRegisterState.Idle)
  val autoRegisterState: StateFlow<AutoRegisterState> = _autoRegisterState.asStateFlow()

  private var autoRegisterJob: Job? = null
  private var autoRegisterTimerJob: Job? = null

  // Temporary tourist ID kept stable across sendemailcode -> emaillogin for real email flow
  @Volatile private var pendingRealEmailTourist: String? = null

  val settingsFlow: Flow<HushyarSettings> = prefs.settingsFlow
  val favoriteCharactersFlow: Flow<List<AiCharacterEntity>> = dao.observeFavoriteCharacters()
  val allCharactersFlow: Flow<List<AiCharacterEntity>> = dao.observeAllCharacters()
  val chatsCountFlow: Flow<Int> = dao.observeChatsCount()

  val chatListItemsFlow: Flow<List<AiChatListItem>> =
    combine(dao.observeChats(), dao.observeAllCharacters()) { chats, chars ->
      val byId = chars.associateBy { it.secretSceneId }
      chats.map { chat -> AiChatListItem(chat = chat, character = byId[chat.characterId]) }
    }

  // --- Auth Lifecycle ---

  fun checkStoredAuth() {
    if (tokenStore.hasCredentials()) {
      _authState.value = HushyarAuthState.SignedIn
    } else {
      _authState.value = HushyarAuthState.SignedOut(null)
    }
  }

  fun currentCredentials(): HushyarCredentials? = tokenStore.load()

  fun handleTokenExpired() {
    tokenStore.clear()
    _authState.value = HushyarAuthState.SignedOut("نشست منقضی شد. دوباره وارد شوید")
  }

  fun logoutPreservingHistory() {
    cancelAutoRegister()
    tokenStore.clear()
    pendingRealEmailTourist = null
    _authState.value = HushyarAuthState.SignedOut(null)
  }

  fun acknowledgeAutoRegisterResult() {
    if (_autoRegisterState.value !is AutoRegisterState.Running) {
      _autoRegisterState.value = AutoRegisterState.Idle
    }
  }

  /**
   * Starts 3-domain parallel temp-mail registration on [appScope] so rotating
   * the screen or temporarily leaving the AI screen does not interrupt progress.
   */
  fun startAutoRegister(isAccountSwitch: Boolean = false) {
    if (autoRegisterJob?.isActive == true) return
    val startedAtMs = System.currentTimeMillis()
    val phaseHolder = MutableStateFlow("در حال ساخت حساب...")
    val attemptHolder = MutableStateFlow(1)

    _autoRegisterState.value =
      AutoRegisterState.Running(
        phaseLabel = phaseHolder.value,
        elapsedSeconds = 0,
        attempt = 1,
      )

    autoRegisterTimerJob?.cancel()
    autoRegisterTimerJob =
      appScope.launch {
        while (isActive) {
          val elapsed = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(0)
          _autoRegisterState.value =
            AutoRegisterState.Running(
              phaseLabel = phaseHolder.value,
              elapsedSeconds = elapsed,
              attempt = attemptHolder.value,
            )
          delay(1_000L)
        }
      }

    autoRegisterJob =
      appScope.launch {
        var successCreds: HushyarCredentials? = null
        try {
          for (attempt in 1..MAX_AUTO_REGISTER_ATTEMPTS) {
            attemptHolder.value = attempt
            phaseHolder.value = "در حال ساخت حساب..."
            val tourist = PolyBuzzApiClient.generateTouristId()

            val domains =
              runCatching { tempMail.fetchPublicDomains(limit = 3) }
                .getOrDefault(emptyList())
            if (domains.isEmpty()) {
              if (attempt < MAX_AUTO_REGISTER_ATTEMPTS) delay(2_000L)
              continue
            }

            val mailboxes = coroutineScope {
              domains.map { domain ->
                async { runCatching { tempMail.createMailbox(domain) }.getOrNull() }
              }.awaitAll().filterNotNull().distinct()
            }
            if (mailboxes.isEmpty()) {
              if (attempt < MAX_AUTO_REGISTER_ATTEMPTS) delay(2_000L)
              continue
            }

            val activeEmails = coroutineScope {
              mailboxes.map { email ->
                async {
                  val sent = api.sendEmailCode(tourist, email).isSuccess
                  if (sent) email else null
                }
              }.awaitAll().filterNotNull()
            }
            if (activeEmails.isEmpty()) {
              if (attempt < MAX_AUTO_REGISTER_ATTEMPTS) delay(2_000L)
              continue
            }

            phaseHolder.value = "منتظر ایمیل تأیید..."
            val pollDeadline = System.currentTimeMillis() + TempMailClient.POLL_TIMEOUT_MS
            val seenMessageIds = mutableSetOf<String>()
            while (isActive && System.currentTimeMillis() < pollDeadline && successCreds == null) {
              val foundPair = coroutineScope {
                activeEmails.map { email ->
                  async {
                    val msgs = runCatching { tempMail.fetchMessages(email) }.getOrDefault(emptyList())
                    for (m in msgs) {
                      val msgKey = "$email:${m.id}"
                      if (m.id.isNotBlank() && !seenMessageIds.add(msgKey)) continue
                      val code = m.extractCode()
                      if (!code.isNullOrBlank()) return@async (email to code)
                    }
                    null
                  }
                }.awaitAll().firstOrNull { it != null }
              }

              if (foundPair != null) {
                val (email, code) = foundPair
                val loginRes = api.emailLogin(tourist = tourist, email = email, code = code)
                val creds = loginRes.getOrNull()
                if (creds != null) {
                  successCreds = creds
                  break
                }
              }
              if (successCreds == null) delay(TempMailClient.POLL_INTERVAL_MS)
            }
            if (successCreds != null) break
          }

          autoRegisterTimerJob?.cancel()
          val creds = successCreds
          if (creds != null && tokenStore.save(creds)) {
            _authState.value = HushyarAuthState.SignedIn
            _autoRegisterState.value = AutoRegisterState.Succeeded(isAccountSwitch = isAccountSwitch)
          } else {
            _autoRegisterState.value =
              AutoRegisterState.Failed("ایمیل تأیید نرسید. با ایمیل خودتان ثبت‌نام کنید")
          }
        } catch (_: CancellationException) {
          autoRegisterTimerJob?.cancel()
          _autoRegisterState.value = AutoRegisterState.Idle
        } catch (_: Throwable) {
          autoRegisterTimerJob?.cancel()
          _autoRegisterState.value =
            AutoRegisterState.Failed("ایمیل تأیید نرسید. با ایمیل خودتان ثبت‌نام کنید")
        } finally {
          autoRegisterTimerJob?.cancel()
          autoRegisterJob = null
        }
      }
  }

  fun cancelAutoRegister() {
    autoRegisterJob?.cancel()
    autoRegisterJob = null
    autoRegisterTimerJob?.cancel()
    autoRegisterTimerJob = null
    _autoRegisterState.value = AutoRegisterState.Idle
  }

  // --- Real Email Auth ---

  fun resetRealEmailFlow() {
    pendingRealEmailTourist = PolyBuzzApiClient.generateTouristId()
  }

  suspend fun sendRealEmailCode(email: String): Result<Unit> {
    val cleanEmail = email.trim()
    if (cleanEmail.isEmpty() || !cleanEmail.contains('@')) {
      return Result.failure(IllegalArgumentException("ایمیل معتبر نیست"))
    }
    val tourist = pendingRealEmailTourist ?: PolyBuzzApiClient.generateTouristId().also {
      pendingRealEmailTourist = it
    }
    return api.sendEmailCode(tourist, cleanEmail)
  }

  suspend fun verifyRealEmailCode(email: String, code: String): Result<Unit> {
    val cleanEmail = email.trim()
    val cleanCode = code.trim()
    if (cleanCode.length !in 4..8) {
      return Result.failure(IllegalArgumentException("کد تأیید معتبر نیست"))
    }
    val tourist = pendingRealEmailTourist ?: PolyBuzzApiClient.generateTouristId().also {
      pendingRealEmailTourist = it
    }
    val loginRes = api.emailLogin(tourist = tourist, email = cleanEmail, code = cleanCode)
    return loginRes.mapCatching { creds ->
      if (!tokenStore.save(creds)) throw IllegalStateException("ذخیره امن نشست ناموفق بود")
      pendingRealEmailTourist = null
      _authState.value = HushyarAuthState.SignedIn
    }
  }

  // --- JSON Token Import Auth ---

  suspend fun loginWithJsonToken(rawJson: String): Result<Unit> = withContext(Dispatchers.IO) {
    val parsed = runCatching {
      val obj = JSONObject(rawJson.trim())
      val session = obj.optString("session").trim()
      val tourist = obj.optString("tourist").trim()
      if (session.isEmpty() || tourist.isEmpty()) {
        throw IllegalArgumentException("فیلدهای session و tourist در JSON الزامی هستند")
      }
      HushyarCredentials(
        session = session,
        tourist = tourist,
        createdAt = System.currentTimeMillis(),
      )
    }
    val creds = parsed.getOrElse { return@withContext Result.failure(it) }
    val validateRes = api.validateToken(creds)
    if (validateRes.isFailure) {
      val err = validateRes.exceptionOrNull()
      return@withContext Result.failure(
        if (err is HushyarTokenExpiredException) {
          HushyarTokenExpiredException("توکن واردشده نامعتبر یا منقضی است")
        } else {
          err ?: IllegalStateException("اعتبارسنجی توکن ناموفق بود")
        },
      )
    }
    if (!tokenStore.save(creds)) {
      return@withContext Result.failure(IllegalStateException("ذخیره امن نشست ناموفق بود"))
    }
    _authState.value = HushyarAuthState.SignedIn
    Result.success(Unit)
  }

  // --- Discover & Search ---

  suspend fun fetchFeedByKeyword(keyword: String): PolyBuzzSearchResult {
    val creds = currentCredentials() ?: throw HushyarTokenExpiredException()
    val result = api.search(credentials = creds, query = keyword, page = 1, pageSize = 12)
    if (result is PolyBuzzSearchResult.Success && result.characters.isNotEmpty()) {
      dao.mergeAndUpsertCharacters(result.characters)
    }
    return result
  }

  suspend fun searchCharacters(
    rawInput: String,
    forceRefresh: Boolean = false,
  ): PolyBuzzSearchResult {
    val clean = rawInput.trim()
    if (clean.isEmpty()) return PolyBuzzSearchResult.Success(emptyList())
    val creds = currentCredentials() ?: throw HushyarTokenExpiredException()

    // Support pasting a PolyBuzz character URL directly
    val extractedId = PolyBuzzApiClient.extractSecretSceneIdFromInput(clean)
    if (!extractedId.isNullOrBlank()) {
      val detail = api.detailGuest(creds, extractedId)
      val merged = dao.mergeAndUpsertCharacter(detail)
      prefs.addRecentSearch(clean)
      return PolyBuzzSearchResult.Success(listOf(merged))
    }

    prefs.addRecentSearch(clean)
    val queryKey = clean.lowercase(Locale.ROOT)
    val now = System.currentTimeMillis()
    dao.pruneExpiredSearchCache(now - SEARCH_CACHE_TTL_MS)

    if (!forceRefresh) {
      val cached = dao.getSearchCache(queryKey)
      if (cached != null && now - cached.cachedAt <= SEARCH_CACHE_TTL_MS) {
        val ids = parseIdsJson(cached.resultIdsJson)
        if (ids.isNotEmpty()) {
          val byId = dao.getCharactersByIds(ids).associateBy { it.secretSceneId }
          val ordered = ids.mapNotNull { byId[it] }
          if (ordered.isNotEmpty()) {
            return PolyBuzzSearchResult.Success(ordered)
          }
        }
      }
    }

    val result = api.search(credentials = creds, query = clean, page = 1, pageSize = 20)
    if (result is PolyBuzzSearchResult.Success) {
      dao.mergeAndUpsertCharacters(result.characters)
      val idsArr = JSONArray()
      result.characters.forEach { idsArr.put(it.secretSceneId) }
      dao.putSearchCache(
        AiSearchCacheEntity(
          queryKey = queryKey,
          resultIdsJson = idsArr.toString(),
          cachedAt = now,
        ),
      )
    }
    return result
  }

  suspend fun getCachedCharacters(): List<AiCharacterEntity> = dao.getAllCharacters()

  // --- Character Profile ---

  fun observeCharacter(secretSceneId: String): Flow<AiCharacterEntity?> =
    dao.observeCharacterById(secretSceneId)

  suspend fun getCharacter(secretSceneId: String): AiCharacterEntity? =
    dao.getCharacterById(secretSceneId)

  suspend fun refreshCharacterDetail(secretSceneId: String): AiCharacterEntity {
    val creds = currentCredentials() ?: throw HushyarTokenExpiredException()
    val remote = api.detailGuest(creds, secretSceneId)
    return dao.mergeAndUpsertCharacter(remote)
  }

  suspend fun translateBriefIfNeeded(character: AiCharacterEntity): String? {
    val rawBrief = character.brief?.trim().orEmpty()
    if (rawBrief.isEmpty()) return null
    if (!character.briefFa.isNullOrBlank()) return character.briefFa
    val src = HushyarTranslator.detectLang(rawBrief, fallbackLang = "en")
    if (src == "fa") {
      dao.updateBriefFa(character.secretSceneId, rawBrief)
      return rawBrief
    }
    val res = translator.translate(rawBrief, fromLang = src, toLang = "fa")
    if (!res.failed && res.text.isNotBlank()) {
      dao.updateBriefFa(character.secretSceneId, res.text)
      return res.text
    }
    return null
  }

  suspend fun toggleFavorite(secretSceneId: String, favorite: Boolean) {
    dao.setFavorite(secretSceneId, favorite)
  }

  // --- Chat & Translation Pipeline ---

  fun observeMessages(chatId: String): Flow<List<AiMessageEntity>> = dao.observeMessages(chatId)

  fun observeChat(chatId: String): Flow<AiChatEntity?> = dao.observeChatById(chatId)

  suspend fun ensureChatExists(character: AiCharacterEntity): AiChatEntity {
    val now = System.currentTimeMillis()
    dao.setLastOpenedAt(character.secretSceneId, now)
    val existing = dao.getChatById(character.secretSceneId)
    if (existing != null) return existing
    val initialLang =
      character.speechText?.let { HushyarTranslator.detectLang(it, fallbackLang = "en") } ?: "en"
    val created =
      AiChatEntity(
        id = character.secretSceneId,
        characterId = character.secretSceneId,
        conversationLang = initialLang,
        lastMessagePreview = null,
        updatedAt = now,
        createdAt = now,
      )
    dao.upsertChat(created)
    return created
  }

  suspend fun prepareOutgoingTranslation(
    conversationLang: String,
    userText: String,
    settings: HushyarSettings,
  ): OutgoingTranslation {
    if (!settings.translateEnabled || settings.langMode == AiLangMode.ONLY_FA) {
      return OutgoingTranslation(
        textSent = userText,
        targetLang = conversationLang.ifBlank { "en" },
        wasTranslated = false,
        translationFailed = false,
      )
    }
    val targetLang =
      when (settings.langMode) {
        AiLangMode.ALWAYS_EN -> "en"
        AiLangMode.AUTO -> conversationLang.ifBlank { "en" }
        AiLangMode.ONLY_FA -> return OutgoingTranslation(userText, "fa", false, false)
      }
    val srcLang = HushyarTranslator.detectLang(userText, fallbackLang = targetLang)
    if (srcLang == targetLang) {
      return OutgoingTranslation(
        textSent = userText,
        targetLang = targetLang,
        wasTranslated = false,
        translationFailed = false,
      )
    }
    val result = translator.translate(userText, fromLang = srcLang, toLang = targetLang)
    return OutgoingTranslation(
      textSent = result.text,
      targetLang = targetLang,
      wasTranslated = !result.failed,
      translationFailed = result.failed,
    )
  }

  suspend fun translateIncomingToFa(rawText: String, detectedLang: String): TranslationResult {
    if (rawText.isBlank()) return TranslationResult(text = rawText, failed = false)
    if (detectedLang == "fa") return TranslationResult(text = rawText, failed = false)
    return translator.translate(rawText, fromLang = detectedLang, toLang = "fa")
  }

  fun sendMessageStream(
    secretSceneId: String,
    speechText: String,
    currentChatStyleId: Int,
  ): Flow<String> {
    val creds = currentCredentials() ?: throw HushyarTokenExpiredException()
    return api.sendMessageStream(
      credentials = creds,
      secretSceneId = secretSceneId,
      speechText = speechText,
      currentChatStyleId = currentChatStyleId,
    )
  }

  // --- Export (.txt via FileProvider) ---

  suspend fun exportChatToTxt(chatId: String): Uri? = withContext(Dispatchers.IO) {
    runCatching {
      val character = dao.getCharacterById(chatId)
      val messages = dao.getActiveMessages(chatId)
      val content = formatChatExport(character?.sceneName ?: chatId, messages)
      val safeId = sanitizeFileSegment(chatId)
      writeExportFile("chat-$safeId.txt", content)
    }.getOrNull()
  }

  suspend fun exportAllChatsToTxt(): Uri? = withContext(Dispatchers.IO) {
    runCatching {
      val chats = dao.getAllChats()
      val chars = dao.getAllCharacters().associateBy { it.secretSceneId }
      val sb = StringBuilder()
      sb.appendLine("خروجی تمام گفتگوهای هوشیار (کاردینال)")
      sb.appendLine("تاریخ: ${formatExportDate(System.currentTimeMillis())}")
      sb.appendLine("========================================")
      sb.appendLine()
      if (chats.isEmpty()) {
        sb.appendLine("هیچ گفتگویی ثبت نشده است.")
      } else {
        for (chat in chats) {
          val charName = chars[chat.characterId]?.sceneName ?: chat.characterId
          val messages = dao.getActiveMessages(chat.id)
          sb.append(formatChatExport(charName, messages))
          sb.appendLine()
          sb.appendLine("----------------------------------------")
          sb.appendLine()
        }
      }
      writeExportFile("hushyar-all-chats.txt", sb.toString())
    }.getOrNull()
  }

  private fun writeExportFile(fileName: String, content: String): Uri {
    val exportDir = File(context.cacheDir, EXPORT_SUBDIR).apply { mkdirs() }
    val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
    val outFile = File(exportDir, safeName)
    check(outFile.canonicalFile.parentFile == exportDir.canonicalFile) {
      "مسیر خروجی نامعتبر است"
    }
    outFile.writeText(content, Charsets.UTF_8)
    val authority = "${context.packageName}.fileprovider"
    return FileProvider.getUriForFile(context, authority, outFile)
  }

  private fun formatChatExport(characterName: String, messages: List<AiMessageEntity>): String {
    val sb = StringBuilder()
    sb.appendLine("گفتگو با: $characterName")
    sb.appendLine("تعداد پیام‌ها: ${messages.size}")
    sb.appendLine()
    for (msg in messages) {
      val speaker =
        when (msg.role) {
          "user" -> "شما"
          "bot" -> characterName
          else -> "سیستم"
        }
      sb.appendLine("[$speaker • ${formatExportDate(msg.createdAt)}]")
      sb.appendLine(msg.textShown)
      if (!msg.textRaw.isNullOrBlank() && msg.textRaw != msg.textShown) {
        sb.appendLine("  (متن اصلی): ${msg.textRaw}")
      }
      if (msg.isIncomplete) {
        sb.appendLine("  [ناقص]")
      }
      sb.appendLine()
    }
    return sb.toString()
  }

  private fun formatExportDate(timeMs: Long): String =
    runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(timeMs)) }
      .getOrDefault("")

  private fun sanitizeFileSegment(raw: String): String =
    raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48).ifEmpty { "export" }

  fun hasNetworkConnection(): Boolean {
    return runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return true
      val network = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(network) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
  }

  private fun parseIdsJson(raw: String): List<String> = runCatching {
    val arr = JSONArray(raw)
    buildList {
      for (i in 0 until arr.length()) {
        val id = arr.optString(i).trim()
        if (id.isNotEmpty()) add(id)
      }
    }
  }.getOrDefault(emptyList())

  companion object {
    const val SEARCH_CACHE_TTL_MS = 600_000L // 10 minutes
    const val EXPORT_SUBDIR = "hushyar_exports"
    private const val MAX_AUTO_REGISTER_ATTEMPTS = 3
  }
}
