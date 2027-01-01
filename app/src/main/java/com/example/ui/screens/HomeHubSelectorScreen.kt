package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.ui.components.PremiumRedBadge
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.PremiumRedEnd
import com.example.ui.theme.PremiumRedMid
import com.example.ui.theme.PremiumRedStart
import com.example.ui.viewmodel.MainViewModel
import com.example.util.Formatters
import kotlinx.coroutines.launch

private object RedHomeAccessCache {
  @Volatile var lastCheckMs: Long = 0L
  @Volatile var cachedAllowed: Boolean? = null
  @Volatile var cachedDays: Int = 0
  @Volatile var cachedLockMsg: String? = null
  const val TTL_MS = 5L * 60L * 1000L
}

@Composable
fun HomeHubSelectorScreen(
  repo: CardinalRepository,
  mainViewModel: MainViewModel,
  onBack: () -> Unit,
  onOpenAiHub: () -> Unit,
  onOpenAnimeHome: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val currentUser by mainViewModel.currentUserFlow.collectAsStateWithLifecycle()
  val meBadges by mainViewModel.meBadgesFlow.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()

  val localRedActive =
    Formatters.isRedBadgeActive(
      (currentUser?.isPremiumRed == true) ||
        (currentUser?.canAccessAnimeHome == true) ||
        (meBadges?.isPremiumRed == true) ||
        (meBadges?.canAccessAnimeHome == true),
      meBadges?.redBadgeExpiresAt ?: currentUser?.redBadgeExpiresAt,
    )
  val localDays =
    Formatters.formatRemainingDays(meBadges?.redBadgeExpiresAt ?: currentUser?.redBadgeExpiresAt) ?: 0

  var isChecking by remember {
    mutableStateOf(
      !localRedActive && RedHomeAccessCache.cachedAllowed == null,
    )
  }
  var hasAccess by remember(localRedActive) {
    mutableStateOf(localRedActive || (RedHomeAccessCache.cachedAllowed == true))
  }
  var remainingDays by remember(localDays) {
    mutableIntStateOf(if (localDays > 0) localDays else RedHomeAccessCache.cachedDays)
  }
  var lockMessage by remember { mutableStateOf<String?>(RedHomeAccessCache.cachedLockMsg) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  fun checkAccess(force: Boolean) {
    val now = System.currentTimeMillis()
    if (!force &&
      RedHomeAccessCache.cachedAllowed != null &&
      now - RedHomeAccessCache.lastCheckMs < RedHomeAccessCache.TTL_MS
    ) {
      hasAccess = RedHomeAccessCache.cachedAllowed == true || localRedActive
      remainingDays = if (RedHomeAccessCache.cachedDays > 0) RedHomeAccessCache.cachedDays else localDays
      lockMessage = RedHomeAccessCache.cachedLockMsg
      isChecking = false
      return
    }
    scope.launch {
      isChecking = true
      errorMessage = null
      when (val res = repo.getAnimeAccess()) {
        is ApiResult.Success -> {
          val dto = res.data
          val allowed = dto.hasAccess || dto.isPremiumRed || dto.canAccessAnimeHome
          val days =
            if (dto.redBadgeRemainingDays > 0) dto.redBadgeRemainingDays
            else Formatters.formatRemainingDays(dto.redBadgeExpiresAt) ?: 0
          RedHomeAccessCache.lastCheckMs = System.currentTimeMillis()
          RedHomeAccessCache.cachedAllowed = allowed
          RedHomeAccessCache.cachedDays = days.coerceAtLeast(0)
          RedHomeAccessCache.cachedLockMsg = if (allowed) null else dto.lockMessage
          hasAccess = allowed
          remainingDays = days.coerceAtLeast(0)
          lockMessage = if (allowed) null else dto.lockMessage
          isChecking = false
        }
        is ApiResult.Error -> {
          val denied = res.httpCode == 403 ||
            res.errorCode?.contains("RED", ignoreCase = true) == true ||
            res.errorCode?.contains("ANIME_ACCESS", ignoreCase = true) == true ||
            res.errorCode?.contains("PREMIUM", ignoreCase = true) == true
          if (denied) {
            RedHomeAccessCache.lastCheckMs = System.currentTimeMillis()
            RedHomeAccessCache.cachedAllowed = false
            RedHomeAccessCache.cachedLockMsg = res.message
            hasAccess = false
            lockMessage = res.message
          } else {
            // Keep locally verified Red Badge access gracefully when offline
            if (localRedActive) {
              hasAccess = true
            } else {
              errorMessage = res.message
            }
          }
          isChecking = false
        }
      }
    }
  }

  LaunchedEffect(Unit) {
    checkAccess(force = false)
  }

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(extColors.listBackground)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 640.dp)
          .align(Alignment.TopCenter),
      ) {
        // Top bar
        Surface(
          color = extColors.topBarBackground,
          shadowElevation = 1.dp,
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = onBack,
              modifier = Modifier.testTag("red_home_back_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "بازگشت",
                tint = extColors.textPrimary,
              )
            }
            Spacer(modifier = Modifier.size(4.dp))
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                  Brush.linearGradient(listOf(PremiumRedStart, PremiumRedEnd)),
                ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Home,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(modifier = Modifier.size(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "خانه کاردینال",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = extColors.textPrimary,
              )
              if (hasAccess) {
                Text(
                  text =
                    if (remainingDays > 0) "تیک قرمز فعال • ${Formatters.formatInt(remainingDays)} روز باقی‌مانده"
                    else "تیک قرمز فعال • دسترسی نامحدود",
                  style = MaterialTheme.typography.labelSmall,
                  color = OnlineEmerald,
                )
              } else {
                Text(
                  text = "ویژه دارندگان اشتراک تیک قرمز",
                  style = MaterialTheme.typography.labelSmall,
                  color = PremiumRedStart,
                )
              }
            }
            if (hasAccess) {
              PremiumRedBadge(size = 24.dp)
              Spacer(modifier = Modifier.size(8.dp))
            }
          }
        }

        Column(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          when {
            isChecking && !hasAccess -> {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 80.dp),
                contentAlignment = Alignment.Center,
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  CircularProgressIndicator(color = PremiumRedMid)
                  Text(
                    text = "در حال بررسی اشتراک تیک قرمز...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extColors.textSecondary,
                  )
                }
              }
            }

            !hasAccess -> {
              RedBadgeLockCard(
                message = lockMessage
                  ?: errorMessage
                  ?: "برای ورود به بخش خانه (گفتگو با هوش مصنوعی و آرشیو انیمه و سریال) اشتراک تیک قرمز کاردینال لازم است.",
                onRetry = { checkAccess(force = true) },
                onBack = onBack,
              )
            }

            else -> {
              Text(
                text = "کدام بخش را باز می‌کنید؟",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = extColors.textPrimary,
              )
              Text(
                text = "تمام امکانات ویژه اشتراک تیک قرمز شما در این دو بخش در دسترس است.",
                style = MaterialTheme.typography.bodySmall,
                color = extColors.textSecondary,
              )

              HomeOptionCard(
                testTag = "home_hub_ai_card",
                emojiBadge = "🤖",
                title = "گفتگو با هوش مصنوعی",
                subtitle = "گفتگوی مستقیم، زنده و فارسی با شخصیت‌های هوش مصنوعی (پردازش مستقیم روی دستگاه شما)",
                chipLabel = "ویژه تیک قرمز",
                gradientColors = listOf(Color(0xFF6366F1), Color(0xFFEC4899)),
                icon = Icons.Rounded.AutoAwesome,
                onClick = onOpenAiHub,
              )

              HomeOptionCard(
                testTag = "home_hub_anime_card",
                emojiBadge = "🎬",
                title = "انیمه و سریال",
                subtitle = "ویترین سینمایی، مرور ژانرها، دانلود با کیفیت‌های مختلف و پخش آنلاین",
                chipLabel = "ویژه تیک قرمز",
                gradientColors = listOf(PremiumRedStart, PremiumRedEnd),
                icon = Icons.Rounded.Movie,
                onClick = onOpenAnimeHome,
              )

              Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.6f)),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = OnlineEmerald,
                    modifier = Modifier.size(20.dp),
                  )
                  Text(
                    text = "بخش هوش مصنوعی تمام درخواست‌ها، ترجمه و تاریخچه گفتگوها را مستقیماً روی دستگاه شما انجام می‌دهد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extColors.textSecondary,
                    lineHeight = 19.sp,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun HomeOptionCard(
  testTag: String,
  emojiBadge: String,
  title: String,
  subtitle: String,
  chipLabel: String,
  gradientColors: List<Color>,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(22.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
    shape = RoundedCornerShape(22.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, gradientColors.first().copy(alpha = 0.4f)),
    shadowElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(
          modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(gradientColors)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(28.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "$emojiBadge  $title",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = extColors.textPrimary,
          )
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = PremiumRedMid.copy(alpha = if (extColors.isDark) 0.22f else 0.12f),
            border = BorderStroke(0.75.dp, PremiumRedStart.copy(alpha = 0.45f)),
          ) {
            Text(
              text = chipLabel,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (extColors.isDark) PremiumRedStart else PremiumRedEnd,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
          }
        }
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
          contentDescription = null,
          tint = extColors.textSecondary,
          modifier = Modifier.size(16.dp),
        )
      }
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = extColors.textSecondary,
        lineHeight = 21.sp,
      )
    }
  }
}

@Composable
internal fun RedBadgeLockCard(
  message: String,
  onRetry: () -> Unit,
  onBack: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("red_badge_lock_card"),
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, PremiumRedStart.copy(alpha = 0.45f)),
    shadowElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(22.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier = Modifier
          .size(68.dp)
          .clip(CircleShape)
          .background(Brush.linearGradient(listOf(PremiumRedStart, PremiumRedEnd))),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = "قفل تیک قرمز",
          tint = Color.White,
          modifier = Modifier.size(34.dp),
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        PremiumRedBadge(size = 20.dp)
        Text(
          text = "نیازمند اشتراک تیک قرمز",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
        )
      }
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = extColors.textSecondary,
        textAlign = TextAlign.Center,
        lineHeight = 21.sp,
      )
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = extColors.groupedBackground,
        ) {
          Text(
            text = "🤖 گفتگو با هوش مصنوعی (هوشیار) — گفتگوی زنده و فارسی",
            style = MaterialTheme.typography.bodySmall,
            color = extColors.textPrimary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(12.dp),
          )
        }
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = extColors.groupedBackground,
        ) {
          Text(
            text = "🎬 آرشیو کامل انیمه و سریال — پخش آنلاین و دانلود",
            style = MaterialTheme.typography.bodySmall,
            color = extColors.textPrimary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
      Button(
        onClick = onRetry,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = PremiumRedMid,
          contentColor = Color.White,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("red_home_retry_button"),
      ) {
        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.size(8.dp))
        Text("بررسی مجدد اشتراک", fontWeight = FontWeight.Bold)
      }
      OutlinedButton(
        onClick = onBack,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .testTag("red_home_lock_back_button"),
      ) {
        Text("بازگشت به گفتگوها")
      }
    }
  }
}
