package com.example.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.ai.data.local.AiCharacterEntity
import com.example.ai.data.remote.HushyarNetworkClient
import com.example.ui.theme.LocalCardinalColors
import com.example.util.Formatters

@Composable
internal fun AiCharacterAvatar(
  name: String,
  imageUrl: String?,
  size: Dp = 56.dp,
  cornerRadius: Dp = 16.dp,
) {
  val safeUrl = HushyarNetworkClient.safeHttpUrlOrNull(imageUrl)
  val initial = name.trim().firstOrNull()?.uppercase() ?: "؟"
  val palette = listOf(
    listOf(Color(0xFF6366F1), Color(0xFF8B5CF6)),
    listOf(Color(0xFFEC4899), Color(0xFFF43F5E)),
    listOf(Color(0xFF0EA5E9), Color(0xFF6366F1)),
    listOf(Color(0xFF10B981), Color(0xFF0D9488)),
  )
  val colors = palette[(name.hashCode() and 0x7FFFFFFF) % palette.size]

  @Composable
  fun MonogramFallback() {
    Box(
      modifier = Modifier
        .size(size)
        .clip(RoundedCornerShape(cornerRadius))
        .background(Brush.linearGradient(colors)),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = initial,
        color = Color.White,
        fontSize = (size.value * 0.42f).sp,
        fontWeight = FontWeight.Bold,
      )
    }
  }

  if (safeUrl == null) {
    MonogramFallback()
  } else {
    SubcomposeAsyncImage(
      model = safeUrl,
      contentDescription = name,
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .size(size)
        .clip(RoundedCornerShape(cornerRadius)),
      loading = { MonogramFallback() },
      error = { MonogramFallback() },
    )
  }
}

@Composable
internal fun AiCharacterCard(
  character: AiCharacterEntity,
  onClick: () -> Unit,
  onToggleFavorite: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onClick)
      .testTag("ai_character_card_${character.secretSceneId}"),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.65f)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      AiCharacterAvatar(
        name = character.sceneName,
        imageUrl = character.avatarUrl ?: character.coverUrl,
        size = 62.dp,
        cornerRadius = 16.dp,
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = character.sceneName,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val snippet = character.briefFa?.takeIf { it.isNotBlank() }
          ?: character.brief?.takeIf { it.isNotBlank() }
          ?: "برای مشاهده پروفایل و شروع گفتگو لمس کنید"
        Text(
          text = snippet,
          style = MaterialTheme.typography.bodySmall,
          color = extColors.textSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          lineHeight = 18.sp,
        )
        if (character.totalChatCnt > 0) {
          Text(
            text = "${Formatters.formatInt(character.totalChatCnt)} گفتگو",
            style = MaterialTheme.typography.labelSmall,
            color = extColors.accent,
          )
        }
      }
      IconButton(
        onClick = onToggleFavorite,
        modifier = Modifier.testTag("ai_fav_toggle_${character.secretSceneId}"),
      ) {
        Icon(
          imageVector = if (character.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
          contentDescription = if (character.isFavorite) "حذف از ذخیره‌شده‌ها" else "ذخیره شخصیت",
          tint = if (character.isFavorite) Color(0xFFF59E0B) else extColors.textSecondary,
        )
      }
    }
  }
}

@Composable
internal fun AiSkeletonCharacterCard() {
  val extColors = LocalCardinalColors.current
  val shimmerColor = if (extColors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.4f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(modifier = Modifier.size(62.dp).clip(RoundedCornerShape(16.dp)).background(shimmerColor))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.fillMaxWidth(0.55f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(shimmerColor))
        Box(modifier = Modifier.fillMaxWidth(0.9f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(shimmerColor))
        Box(modifier = Modifier.fillMaxWidth(0.35f).height(10.dp).clip(RoundedCornerShape(6.dp)).background(shimmerColor))
      }
    }
  }
}

@Composable
internal fun AiQuotaBanner(onCreateNewAccount: () -> Unit) {
  val extColors = LocalCardinalColors.current
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("ai_quota_banner"),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
        Text(
          text = "سهمیه جستجوی این حساب تمام شده. حساب جدید بسازید",
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.weight(1f),
        )
      }
      Text(
        text = "گفتگوها و شخصیت‌های ذخیره‌شده شما بدون محدودیت فعال هستند.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
      )
      Button(
        onClick = onCreateNewAccount,
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.error,
          contentColor = Color.White,
        ),
        modifier = Modifier.heightIn(min = 48.dp).testTag("ai_quota_new_account_button"),
      ) {
        Text("ساخت حساب جدید", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
internal fun AiOfflineBanner(onRetry: () -> Unit) {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("ai_offline_banner"),
    shape = RoundedCornerShape(14.dp),
    color = Color(0xFFF59E0B).copy(alpha = 0.16f),
    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
      Text(
        text = "حالت آفلاین — نمایش شخصیت‌های کش‌شده",
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = Color(0xFFB45309),
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("تلاش مجدد", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
internal fun AiDiscoverHomeView(
  state: HushyarUiState,
  onExitToHome: () -> Unit,
  onOpenSearch: () -> Unit,
  onOpenChats: () -> Unit,
  onOpenSettings: () -> Unit,
  onSelectCategory: (String) -> Unit,
  onLoadMore: () -> Unit,
  onRetryFeed: () -> Unit,
  onCreateNewAccount: () -> Unit,
  onOpenCharacter: (AiCharacterEntity) -> Unit,
  onToggleFavorite: (AiCharacterEntity) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val isSavedTab = state.selectedCategoryKey == "saved"
  val displayed = if (isSavedTab) state.favoriteCharacters else state.feedCharacters

  Box(modifier = Modifier.fillMaxSize().background(extColors.listBackground)) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp)
        .align(Alignment.TopCenter),
    ) {
      Surface(color = extColors.topBarBackground, shadowElevation = 1.dp) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onExitToHome,
            modifier = Modifier.testTag("ai_discover_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت به خانه", tint = extColors.textPrimary)
          }
          Icon(
            Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = Color(0xFF6366F1),
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(
            text = "هوشیار",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = extColors.textPrimary,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = onOpenSearch,
            modifier = Modifier.testTag("ai_open_search_button"),
          ) {
            Icon(Icons.Rounded.Search, contentDescription = "جستجو", tint = extColors.textPrimary)
          }
          IconButton(
            onClick = onOpenChats,
            modifier = Modifier.testTag("ai_open_chats_button"),
          ) {
            BadgedBox(
              badge = {
                if (state.chatsCount > 0) {
                  Badge(containerColor = Color(0xFF6366F1), contentColor = Color.White) {
                    Text(Formatters.formatInt(state.chatsCount), fontSize = 10.sp)
                  }
                }
              },
            ) {
              Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "گفتگوها", tint = extColors.textPrimary)
            }
          }
          IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("ai_open_settings_button"),
          ) {
            Icon(Icons.Rounded.Settings, contentDescription = "تنظیمات", tint = extColors.textPrimary)
          }
        }
      }

      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(AI_CATEGORY_CHIPS, key = { it.key }) { chip ->
          FilterChip(
            selected = state.selectedCategoryKey == chip.key,
            onClick = { onSelectCategory(chip.key) },
            label = { Text(chip.labelFa, fontWeight = FontWeight.Medium) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("ai_category_chip_${chip.key}"),
          )
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (state.isOffline && !isSavedTab) {
          item(key = "offline_banner") {
            AiOfflineBanner(onRetry = onRetryFeed)
          }
        }
        if (state.feedQuotaExceeded && !isSavedTab) {
          item(key = "quota_banner") {
            AiQuotaBanner(onCreateNewAccount = onCreateNewAccount)
          }
        }

        if (!isSavedTab && state.isLoadingFeed) {
          items(3, key = { "skeleton_$it" }) {
            AiSkeletonCharacterCard()
          }
        } else {
          item(key = "count_header") {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "${Formatters.formatInt(displayed.size)} شخصیت",
                style = MaterialTheme.typography.labelMedium,
                color = extColors.textSecondary,
                fontWeight = FontWeight.Medium,
              )
              if (!isSavedTab) {
                IconButton(
                  onClick = onRetryFeed,
                  modifier = Modifier.testTag("ai_refresh_feed_button"),
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = "تازه‌سازی", tint = extColors.textSecondary, modifier = Modifier.size(20.dp))
                }
              }
            }
          }

          if (displayed.isEmpty()) {
            item(key = "empty") {
              Surface(
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(24.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Text(
                    text = if (isSavedTab) "هنوز شخصیتی ذخیره نکرده‌اید."
                    else state.feedError ?: "شخصیتی یافت نشد.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extColors.textSecondary,
                  )
                  if (!isSavedTab) {
                    OutlinedButton(
                      onClick = onRetryFeed,
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Text("تلاش مجدد")
                    }
                  }
                }
              }
            }
          } else {
            items(displayed, key = { it.secretSceneId }) { ch ->
              AiCharacterCard(
                character = ch,
                onClick = { onOpenCharacter(ch) },
                onToggleFavorite = { onToggleFavorite(ch) },
              )
            }
          }

          if (!isSavedTab && state.hasMoreFeed && !state.feedQuotaExceeded && displayed.isNotEmpty()) {
            item(key = "load_more") {
              Button(
                onClick = onLoadMore,
                enabled = !state.isLoadingMoreFeed,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = Color(0xFF6366F1),
                  contentColor = Color.White,
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 8.dp)
                  .heightIn(min = 48.dp)
                  .testTag("ai_feed_load_more_button"),
              ) {
                if (state.isLoadingMoreFeed) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                  Icon(Icons.Rounded.ExpandMore, contentDescription = null)
                  Spacer(modifier = Modifier.size(6.dp))
                  Text("بیشتر", fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiSearchView(
  state: HushyarUiState,
  onBack: () -> Unit,
  onQueryChange: (String) -> Unit,
  onRunSearch: (String?) -> Unit,
  onRemoveRecent: (String) -> Unit,
  onClearRecent: () -> Unit,
  onCreateNewAccount: () -> Unit,
  onOpenCharacter: (AiCharacterEntity) -> Unit,
  onToggleFavorite: (AiCharacterEntity) -> Unit,
) {
  val extColors = LocalCardinalColors.current

  Box(modifier = Modifier.fillMaxSize().background(extColors.listBackground)) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp)
        .align(Alignment.TopCenter),
    ) {
      Surface(color = extColors.topBarBackground, shadowElevation = 1.dp) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("ai_search_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = extColors.textPrimary)
          }
          OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onQueryChange,
            placeholder = { Text("نام شخصیت یا لینک PolyBuzz...") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onRunSearch(null) }),
            trailingIcon = {
              if (state.searchQuery.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                  Icon(Icons.Rounded.Close, contentDescription = "پاک کردن")
                }
              }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("ai_search_input"),
          )
          IconButton(
            onClick = { onRunSearch(null) },
            modifier = Modifier.testTag("ai_search_submit_button"),
          ) {
            Icon(Icons.Rounded.Search, contentDescription = "جستجو", tint = Color(0xFF6366F1))
          }
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (state.settings.recentSearches.isNotEmpty()) {
          item(key = "recent_searches") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "جستجوهای اخیر",
                  style = MaterialTheme.typography.labelMedium,
                  color = extColors.textSecondary,
                  fontWeight = FontWeight.Bold,
                )
                TextButton(
                  onClick = onClearRecent,
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("پاک کردن")
                }
              }
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                state.settings.recentSearches.forEach { term ->
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.clickable { onRunSearch(term) }.padding(start = 14.dp, end = 4.dp),
                    ) {
                      Text(
                        text = term,
                        style = MaterialTheme.typography.bodySmall,
                        color = extColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      IconButton(
                        onClick = { onRemoveRecent(term) },
                      ) {
                        Icon(Icons.Rounded.Close, contentDescription = "حذف جستجو", modifier = Modifier.size(16.dp), tint = extColors.textSecondary)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        if (state.searchQuotaExceeded) {
          item(key = "search_quota") {
            AiQuotaBanner(onCreateNewAccount = onCreateNewAccount)
          }
        } else if (!state.searchError.isNullOrBlank()) {
          item(key = "search_error") {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.errorContainer,
            ) {
              Text(
                text = state.searchError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        if (state.isSearching) {
          items(3, key = { "search_sk_$it" }) {
            AiSkeletonCharacterCard()
          }
        } else if (state.searchHasRun && state.searchResults.isEmpty() && !state.searchQuotaExceeded) {
          item(key = "search_empty") {
            Text(
              text = "نتیجه‌ای برای جستجوی شما پیدا نشد.",
              style = MaterialTheme.typography.bodyMedium,
              color = extColors.textSecondary,
              modifier = Modifier.padding(vertical = 24.dp),
            )
          }
        } else if (state.searchResults.isNotEmpty()) {
          item(key = "search_count") {
            Text(
              text = "${Formatters.formatInt(state.searchResults.size)} نتیجه",
              style = MaterialTheme.typography.labelMedium,
              color = extColors.textSecondary,
            )
          }
          items(state.searchResults, key = { it.secretSceneId }) { ch ->
            AiCharacterCard(
              character = ch,
              onClick = { onOpenCharacter(ch) },
              onToggleFavorite = { onToggleFavorite(ch) },
            )
          }
        }
      }
    }
  }
}
