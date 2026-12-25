package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.CardinalApplication
import com.example.data.anime.AnimeSiteHelpers

/**
 * Shared poster/thumbnail loader for Cardinal Anime Hub.
 * Automatically routes Photon CDN URLs through a multi-stage fallback chain
 * (i0.wp.com -> i1.wp.com -> i2.wp.com -> raw origin) on error, and omits
 * Referer headers for AniList / WordPress Photon CDN hosts.
 */
@Composable
fun AnimePosterImage(
  url: String,
  siteBaseUrl: String,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
  widthPx: Int = 320,
  heightPx: Int = 480,
) {
  val context = LocalContext.current
  val lowRam = CardinalApplication.effectiveLowRam
  val chain = remember(url) {
    if (url.isBlank()) emptyList()
    else {
      // Ensure raw AniList / Anime-Ninja VOD URLs are also wrapped through Photon first
      val normalized = AnimeSiteHelpers.decodeAnimeNinjaPoster(url, width = widthPx.coerceAtLeast(320))
      AnimeSiteHelpers.posterFallbackChain(normalized)
    }
  }
  var attemptIdx by remember(url) { mutableIntStateOf(0) }
  val currentUrl = chain.getOrElse(attemptIdx) { "" }

  if (currentUrl.isBlank()) {
    AnimePosterPlaceholder(modifier = modifier)
    return
  }

  val referer = remember(currentUrl, siteBaseUrl) {
    AnimeSiteHelpers.refererForPoster(currentUrl, siteBaseUrl)
  }
  val request = remember(currentUrl, referer, widthPx, heightPx, lowRam) {
    ImageRequest.Builder(context)
      .data(currentUrl)
      .apply { referer?.let { addHeader("Referer", it) } }
      .size(widthPx, heightPx)
      .crossfade(0)
      .bitmapConfig(if (lowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
      .listener(
        onError = { _, _ ->
          if (attemptIdx + 1 < chain.size) {
            attemptIdx += 1
          }
        },
      )
      .build()
  }

  SubcomposeAsyncImage(
    model = request,
    contentDescription = contentDescription,
    contentScale = contentScale,
    modifier = modifier,
    loading = { AnimePosterPlaceholder(modifier = Modifier.fillMaxSize()) },
    error = { AnimePosterPlaceholder(modifier = Modifier.fillMaxSize()) },
  )
}

@Composable
private fun AnimePosterPlaceholder(modifier: Modifier = Modifier) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier.background(
      Brush.linearGradient(
        listOf(Color(0xFF1F2436), Color(0xFF141824))
      )
    ),
  ) {
    Icon(
      imageVector = Icons.Rounded.Movie,
      contentDescription = null,
      tint = Color.White.copy(alpha = 0.28f),
      modifier = Modifier.size(30.dp),
    )
  }
}
