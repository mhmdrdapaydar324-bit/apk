package com.example

import androidx.compose.ui.unit.dp
import com.example.data.media.computeTelegramMediaBoxSize
import com.example.data.model.SaveMediaThumbRequest
import com.example.data.model.SavedGifDto
import com.example.data.remote.NetworkModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaV486Test {

  @Test
  fun portraitPhotoWithCaptionMaintainsTelegramMinWidth() {
    val box =
      computeTelegramMediaBoxSize(
        aspectRatio = 9f / 16f,
        maxWidth = 276.dp,
        maxHeight = 320.dp,
        minWidth = 144.dp,
        minHeight = 112.dp,
        hasCaptionOrHeader = true,
      )
    assertTrue("Expected width >= 224.dp for portrait photo with caption, got ${box.width}", box.width >= 224.dp)
    assertTrue("Expected height <= 320.dp, got ${box.height}", box.height <= 320.dp)
  }

  @Test
  fun saveMediaThumbRequestRoundTripsWithMoshi() {
    val adapter = NetworkModule.moshi.adapter(SaveMediaThumbRequest::class.java)
    val req =
      SaveMediaThumbRequest(
        msgId = 99L,
        thumb = "data:image/jpeg;base64,/9j/4AAQ",
        width = 1280,
        height = 720,
      )
    val json = adapter.toJson(req)
    val parsed = adapter.fromJson(json)
    assertNotNull(parsed)
    assertEquals(99L, parsed!!.msgId)
    assertEquals("data:image/jpeg;base64,/9j/4AAQ", parsed.thumb)
    assertEquals(1280, parsed.width)
    assertEquals(720, parsed.height)
  }

  @Test
  fun savedGifDtoParsesThumbAndDimensions() {
    val adapter = NetworkModule.moshi.adapter(SavedGifDto::class.java)
    val json =
      """{"id":7,"url":"https://example.com/a.mp4","type":"video","is_video":true,"thumb":"data:image/jpeg;base64,AAAA","width":480,"height":360}"""
    val dto = adapter.fromJson(json)
    assertNotNull(dto)
    assertEquals(7L, dto!!.id)
    assertEquals("data:image/jpeg;base64,AAAA", dto.thumb)
    assertEquals(480, dto.width)
    assertEquals(360, dto.height)
    assertTrue(dto.effectiveIsVideo)
  }
}
