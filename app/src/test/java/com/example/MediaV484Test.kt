package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.media.BlurredThumbBitmapCache
import com.example.data.media.MediaAspectRatioCache
import com.example.data.media.computeTelegramMediaBoxSize
import com.example.data.model.MediaDto
import com.example.data.model.SendMessageRequest
import com.example.data.remote.NetworkModule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaV484Test {

  @After
  fun tearDown() {
    MediaAspectRatioCache.clear()
    BlurredThumbBitmapCache.clear()
  }

  @Test
  fun mediaDtoBackwardCompatibilityAndDeclaredRatio() {
    val adapter = NetworkModule.moshi.adapter(MediaDto::class.java)
    val oldJson = """{"url":"https://example.com/a.jpg","type":"image"}"""
    val oldDto = adapter.fromJson(oldJson)
    assertNotNull(oldDto)
    assertNull(oldDto!!.thumb)
    assertNull(oldDto.width)
    assertNull(oldDto.height)
    assertNull(oldDto.declaredAspectRatio)

    val newJson =
      """{"url":"https://example.com/b.jpg","type":"image","thumb":"data:image/jpeg;base64,AAAA","width":1080,"height":1920}"""
    val newDto = adapter.fromJson(newJson)
    assertNotNull(newDto)
    assertEquals("data:image/jpeg;base64,AAAA", newDto!!.thumb)
    assertEquals(1080, newDto.width)
    assertEquals(1920, newDto.height)
    assertEquals(1080f / 1920f, newDto.declaredAspectRatio!!, 0.001f)
  }

  @Test
  fun sendMessageRequestSerializesPreviewMetaFields() {
    val adapter = NetworkModule.moshi.adapter(SendMessageRequest::class.java)
    val req =
      SendMessageRequest(
        messageType = "image_link",
        mediaUrl = "https://example.com/photo.jpg",
        mediaThumb = "data:image/jpeg;base64,TEST",
        mediaWidth = 800,
        mediaHeight = 600,
      )
    val json = adapter.toJson(req)
    assertTrue(json.contains("\"media_thumb\":\"data:image/jpeg;base64,TEST\""))
    assertTrue(json.contains("\"media_width\":800"))
    assertTrue(json.contains("\"media_height\":600"))
  }

  @Test
  fun computeTelegramMediaBoxSizePreservesRatioWithinBounds() {
    val landscape = computeTelegramMediaBoxSize(aspectRatio = 16f / 9f)
    assertEquals(264f, landscape.width.value, 0.01f)
    assertEquals(148.5f, landscape.height.value, 0.5f)

    val portrait = computeTelegramMediaBoxSize(aspectRatio = 9f / 16f)
    assertEquals(320f, portrait.height.value, 0.01f)
    assertEquals(180f, portrait.width.value, 0.5f)

    val ultraTall = computeTelegramMediaBoxSize(aspectRatio = 0.1f)
    assertEquals(320f, ultraTall.height.value, 0.01f)
    assertTrue(ultraTall.width.value >= 144f)

    val ultraWide = computeTelegramMediaBoxSize(aspectRatio = 10f)
    assertEquals(264f, ultraWide.width.value, 0.01f)
    assertTrue(ultraWide.height.value >= 112f)

    val fallback = computeTelegramMediaBoxSize(aspectRatio = null)
    assertEquals(264f, fallback.width.value, 0.01f)
    assertEquals(198f, fallback.height.value, 0.5f)
  }

  @Test
  fun mediaAspectRatioCachePrefersDeclaredAndNormalizesKeys() {
    val url = "  https://example.com/pic.jpg  "
    val dto = MediaDto(url = url, type = "image", width = 1000, height = 500)
    val resolved = MediaAspectRatioCache.resolveSyncRatio(url.trim(), dto, localFile = null, isVideo = false)
    assertEquals(2f, resolved!!, 0.001f)
    assertEquals(2f, MediaAspectRatioCache.get("https://example.com/pic.jpg")!!, 0.001f)
  }

  @Test
  fun fastStackBlurSoftensHardEdgeWithoutCrash() {
    val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
    for (y in 0 until 32) {
      for (x in 0 until 32) {
        bmp.setPixel(x, y, if (x < 16) Color.BLACK else Color.WHITE)
      }
    }
    BlurredThumbBitmapCache.applyFastStackBlur(bmp, radius = 4)
    val midLeft = Color.red(bmp.getPixel(15, 16))
    val midRight = Color.red(bmp.getPixel(16, 16))
    assertTrue("Expected edge pixel to blend above pure black, got $midLeft", midLeft > 20)
    assertTrue("Expected edge pixel to blend below pure white, got $midRight", midRight < 235)
    bmp.recycle()
  }
}
