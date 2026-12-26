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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.CardinalApplication
import com.example.data.anime.AnimeSiteHelpers

/**
 * Shared lightweight poster/thumbnail loader for Cardinal Anime Hub & Chat Share Cards.
 * - Preserves Anime-Ninja native Iranian proxy (/media/...) FIRST, then falls back through
 *   WordPress Photon CDN shards (i0/i1/i2.wp.com) and finally raw origin URL.
 * - Uses key(currentUrl) + rememberUpdatedState inside a plain Box + AsyncImage so LazyRow
 *   recycling never drops fallback transitions.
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
  val effectiveW = if (lowRam) widthPx.coerceAtMost(240) else widthPx
  val effectiveH = if (lowRam) heightPx.coerceAtMost(360) else heightPx
  val chain = remember(url, effectiveW) {
    if (url.isBlank()) emptyList()
    else AnimeSiteHelpers.posterFallbackChain(url, width = effectiveW.coerceAtLeast(240))
  }
  var attemptIdx by remember(url) { mutableIntStateOf(0) }
  val latestAttemptIdx by rememberUpdatedState(attemptIdx)
  val currentUrl = chain.getOrElse(attemptIdx) { "" }

  Box(
    modifier =
      if (lowRam) modifier.background(Color(0xFF1A1F2E))
      else modifier.background(POSTER_PLACEHOLDER_BRUSH),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.Rounded.Movie,
      contentDescription = null,
      tint = Color.White.copy(alpha = 0.24f),
      modifier = Modifier.size(28.dp),
    )
    if (currentUrl.isNotBlank()) {
      key(currentUrl) {
        val referer = remember(currentUrl, siteBaseUrl) {
          AnimeSiteHelpers.refererForPoster(currentUrl, siteBaseUrl)
        }
        val request = remember(currentUrl, referer, effectiveW, effectiveH, lowRam) {
          ImageRequest.Builder(context)
            .data(currentUrl)
            .apply { referer?.let { addHeader("Referer", it) } }
            .size(effectiveW, effectiveH)
            .crossfade(0)
            .bitmapConfig(if (lowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
            .build()
        }
        AsyncImage(
          model = request,
          contentDescription = contentDescription,
          contentScale = contentScale,
          onError = {
            val next = latestAttemptIdx + 1
            if (next < chain.size) {
              attemptIdx = next
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

private val POSTER_PLACEHOLDER_BRUSH =
  Brush.linearGradient(listOf(Color(0xFF1F2436), Color(0xFF141824)))
