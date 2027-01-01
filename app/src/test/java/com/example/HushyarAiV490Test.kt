package com.example

import com.example.ai.data.local.AiCharacterEntity
import com.example.ai.data.remote.HushyarTranslator
import com.example.ai.data.remote.PolyBuzzApiClient
import com.example.ai.data.remote.TempMailClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HushyarAiV490Test {

  @Test
  fun detectLang_identifiesScriptsAndShortFallback() {
    assertEquals("fa", HushyarTranslator.detectLang("سلام خوبی؟ امروز هوا خیلی عالی است و می‌خواهم با تو حرف بزنم."))
    assertEquals("en", HushyarTranslator.detectLang("Hello there! How are you doing today my dear friend?"))
    assertEquals("ja", HushyarTranslator.detectLang("こんにちは、今日はとてもいい天気ですね。"))
    assertEquals("ru", HushyarTranslator.detectLang("Привет, как у тебя дела сегодня мой друг?"))
    assertEquals("ko", HushyarTranslator.detectLang("안녕하세요 오늘 기분이 어때요?"))
    assertEquals("zh", HushyarTranslator.detectLang("你好世界今天天气非常好"))
    assertEquals("th", HushyarTranslator.detectLang("สวัสดีครับ วันนี้อากาศดีมาก"))
    assertEquals("hi", HushyarTranslator.detectLang("नमस्ते आप आज कैसे हैं मेरे दोस्त"))
    assertEquals("he", HushyarTranslator.detectLang("שלום מה שלומך היום חבר יקר"))

    // Very short neutral/latin text falls back to conversationLang
    assertEquals("ja", HushyarTranslator.detectLang("ok!", fallbackLang = "ja"))
    assertEquals("fa", HushyarTranslator.detectLang("...", fallbackLang = "fa"))
  }

  @Test
  fun extractVerificationCode_parsesFourToSixDigits() {
    val subjectAndText = "Your verification code\nUse code 482913 to sign in to PolyBuzz."
    assertEquals("482913", TempMailClient.extractVerificationCode(subjectAndText))

    val fourDigit = "Code: 7391 expires soon"
    assertEquals("7391", TempMailClient.extractVerificationCode(fourDigit))

    val htmlOnly = "<html><body><div>Your PIN is <strong>55201</strong></div></body></html>"
    assertEquals("55201", TempMailClient.extractVerificationCode(htmlOnly))

    assertNull(TempMailClient.extractVerificationCode("No digits here at all"))
    assertNull(TempMailClient.extractVerificationCode("Order ID 1234567890 is too long"))
  }

  @Test
  fun extractSecretSceneIdFromPolyBuzzUrl_handlesSlugAndQuery() {
    assertEquals(
      "Yh6Y3",
      PolyBuzzApiClient.extractSecretSceneIdFromInput("https://www.polybuzz.ai/character/chat/damyan-moretti-Yh6Y3"),
    )
    assertEquals(
      "Ab91X",
      PolyBuzzApiClient.extractSecretSceneIdFromInput("https://www.polybuzz.ai/character/chat/sakura-chan-Ab91X?ref=share"),
    )
    assertNull(PolyBuzzApiClient.extractSecretSceneIdFromInput("anime girl"))
    assertNull(PolyBuzzApiClient.extractSecretSceneIdFromInput(""))
  }

  @Test
  fun ndjsonParser_handlesMultilineIncompleteAndTokenExpired() {
    val buffer = StringBuilder()

    // Partial line 1
    val step1 = PolyBuzzApiClient.feedNdjsonLine(buffer, "{\"errNo\":0,\"con")
    assertFalse(step1.isCompleteObject)

    // Completion line 2
    val step2 = PolyBuzzApiClient.feedNdjsonLine(buffer, "tent\":\"Hello \"}")
    assertTrue(step2.isCompleteObject)
    assertEquals(0, step2.errNo)
    assertEquals("Hello ", step2.content)
    assertEquals(0, buffer.length)

    // Second complete line
    val step3 = PolyBuzzApiClient.feedNdjsonLine(buffer, "{\"errNo\":0,\"content\":\"world!\"}")
    assertTrue(step3.isCompleteObject)
    assertEquals("world!", step3.content)

    // Token expired errNo detection
    val expired = PolyBuzzApiClient.feedNdjsonLine(buffer, "{\"errNo\":300000,\"errMsg\":\"expired\"}")
    assertTrue(expired.isCompleteObject)
    assertTrue(PolyBuzzApiClient.isTokenExpiredErrNo(expired.errNo))
    assertTrue(PolyBuzzApiClient.isTokenExpiredErrNo(310000))
    assertFalse(PolyBuzzApiClient.isTokenExpiredErrNo(0))
  }

  @Test
  fun feedDeduplication_dedupesStrictlyBySecretSceneIdAndKeepsSameNameCharacters() {
    val sinon1 = AiCharacterEntity(secretSceneId = "scene_sinon_1", sceneName = "Sinon", avatarUrl = "https://cdn.example/1.jpg")
    val sinon2 = AiCharacterEntity(secretSceneId = "scene_sinon_2", sceneName = "Sinon", avatarUrl = "https://cdn.example/2.jpg")
    val sinon1Duplicate = AiCharacterEntity(secretSceneId = "scene_sinon_1", sceneName = "Sinon Updated", avatarUrl = "https://cdn.example/3.jpg")

    val merged = PolyBuzzApiClient.deduplicateCharactersById(
      existing = listOf(sinon1),
      incoming = listOf(sinon2, sinon1Duplicate),
    )

    assertEquals(2, merged.size)
    assertEquals("scene_sinon_1", merged[0].secretSceneId)
    assertEquals("scene_sinon_2", merged[1].secretSceneId)
    assertEquals("Sinon", merged[0].sceneName)
    assertEquals("Sinon", merged[1].sceneName)
    assertEquals(46, PolyBuzzApiClient.FEED_KEYWORD_POOL.size)
    assertNotNull(PolyBuzzApiClient.FEED_KEYWORD_POOL.firstOrNull { it == "anime" })
  }
}
