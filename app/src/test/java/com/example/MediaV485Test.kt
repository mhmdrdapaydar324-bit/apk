package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.local.DownloadPreferences
import com.example.data.media.BlurredThumbBitmapCache
import com.example.data.model.MediaDto
import com.example.data.model.MediaThumbResponseDto
import com.example.data.remote.NetworkModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaV485Test {

  @Test
  fun defaultDownloadPreferencesKeepPhotosManual() {
    val prefs = DownloadPreferences()
    assertFalse(prefs.autoDownloadImagesWifi)
    assertFalse(prefs.autoDownloadMobileData)
  }

  @Test
  fun mediaThumbResponseDtoParsesFromMoshi() {
    val adapter = NetworkModule.moshi.adapter(MediaThumbResponseDto::class.java)
    val json =
      """{"msg_id":42,"thumb":"data:image/jpeg;base64,/9j/4AAQ","width":720,"height":1280}"""
    val parsed = adapter.fromJson(json)
    assertNotNull(parsed)
    assertEquals(42L, parsed!!.msgId)
    assertEquals("data:image/jpeg;base64,/9j/4AAQ", parsed.thumb)
    assertEquals(720, parsed.width)
    assertEquals(1280, parsed.height)
  }

  @Test
  fun mediaDtoSupportsOptionalThumbUrl() {
    val adapter = NetworkModule.moshi.adapter(MediaDto::class.java)
    val json = """{"url":"https://example.com/a.jpg","type":"image","thumb_url":"/api/v1/media/thumb?msg_id=10"}"""
    val dto = adapter.fromJson(json)
    assertNotNull(dto)
    assertEquals("/api/v1/media/thumb?msg_id=10", dto!!.thumbUrl)
  }

  @Test
  fun threePassBlurRunsSafelyOnSmallBitmap() {
    val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
    for (y in 0 until 16) {
      for (x in 0 until 16) {
        bmp.setPixel(x, y, if (x < 8) Color.BLACK else Color.WHITE)
      }
    }
    BlurredThumbBitmapCache.applyFastStackBlur(bmp, radius = 4)
    val leftEdge = Color.red(bmp.getPixel(7, 8))
    val rightEdge = Color.red(bmp.getPixel(8, 8))
    assertTrue("Expected soft blend across edge, got left=$leftEdge right=$rightEdge", leftEdge > 30 && rightEdge < 225)
    bmp.recycle()
  }
}
