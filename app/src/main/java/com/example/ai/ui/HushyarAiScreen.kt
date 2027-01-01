package com.example.ai.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.screens.RedBadgeLockCard
import com.example.ui.theme.LocalCardinalColors

@Composable
fun HushyarAiScreen(
  viewModel: HushyarAiViewModel,
  onExitToHome: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val autoRegState by viewModel.autoRegisterState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val extColors = LocalCardinalColors.current

  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        is HushyarUiEvent.Toast -> {
          Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
        }
        is HushyarUiEvent.ShareTextFile -> {
          val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, event.uri)
            putExtra(Intent.EXTRA_SUBJECT, event.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          }
          runCatching {
            context.startActivity(Intent.createChooser(intent, event.title))
          }.onFailure {
            Toast.makeText(context, "برنامه‌ای برای اشتراک‌گذاری فایل پیدا نشد", Toast.LENGTH_SHORT).show()
          }
        }
      }
    }
  }

  BackHandler {
    if (!viewModel.popBack()) {
      onExitToHome()
    }
  }

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(extColors.listBackground)
        .windowInsetsPadding(WindowInsets.statusBars)
        .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
      when {
        state.isCheckingGate && !state.hasRedBadgeAccess -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(color = Color(0xFF6366F1))
              Text(
                text = "در حال بررسی اشتراک تیک قرمز...",
                style = MaterialTheme.typography.bodyMedium,
                color = extColors.textSecondary,
              )
            }
          }
        }

        !state.hasRedBadgeAccess -> {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .widthIn(max = 600.dp)
              .align(Alignment.Center)
              .verticalScroll(rememberScrollState())
              .padding(16.dp),
            contentAlignment = Alignment.Center,
          ) {
            RedBadgeLockCard(
              message = state.gateLockMessage
                ?: state.gateErrorMessage
                ?: "بخش گفتگو با هوش مصنوعی ویژه دارندگان اشتراک تیک قرمز کاردینال است.",
              onRetry = { viewModel.verifyRedBadgeAndBoot(forceRefresh = true) },
              onBack = onExitToHome,
            )
          }
        }

        else -> {
          AnimatedContent(
            targetState = state.currentRoute,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "hushyar_nav",
          ) { route ->
            when (route) {
              is AiScreenRoute.Splash -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                  CircularProgressIndicator(color = Color(0xFF6366F1))
                }
              }

              is AiScreenRoute.Auth -> {
                AiAuthView(
                  state = state,
                  autoRegState = autoRegState,
                  onExitToHome = onExitToHome,
                  onSelectMode = viewModel::setAuthMode,
                  onStartAutoRegister = { viewModel.startAutoRegister(isAccountSwitch = false) },
                  onCancelAutoRegister = viewModel::cancelAutoRegister,
                  onRealEmailChange = viewModel::updateRealEmailInput,
                  onRealEmailCodeChange = viewModel::updateRealEmailCodeInput,
                  onSendRealEmailCode = viewModel::sendRealEmailCode,
                  onVerifyRealEmailCode = viewModel::verifyRealEmailCode,
                  onChangeRealEmail = viewModel::changeRealEmail,
                  onTokenJsonChange = viewModel::updateTokenJsonInput,
                  onSubmitTokenJson = viewModel::submitTokenJson,
                )
              }

              is AiScreenRoute.Discover -> {
                AiDiscoverHomeView(
                  state = state,
                  onExitToHome = onExitToHome,
                  onOpenSearch = { viewModel.navigateTo(AiScreenRoute.Search) },
                  onOpenChats = { viewModel.navigateTo(AiScreenRoute.Chats) },
                  onOpenSettings = { viewModel.navigateTo(AiScreenRoute.Settings) },
                  onSelectCategory = viewModel::selectCategory,
                  onLoadMore = viewModel::loadMoreFeed,
                  onRetryFeed = viewModel::loadInitialFeed,
                  onCreateNewAccount = {
                    viewModel.startAutoRegister(isAccountSwitch = true)
                    viewModel.showToast("در حال ساخت حساب جدید در پس‌زمینه...")
                  },
                  onOpenCharacter = { ch ->
                    viewModel.navigateTo(AiScreenRoute.Profile(ch.secretSceneId))
                  },
                  onToggleFavorite = viewModel::toggleFavorite,
                )
              }

              is AiScreenRoute.Search -> {
                AiSearchView(
                  state = state,
                  onBack = { if (!viewModel.popBack()) onExitToHome() },
                  onQueryChange = viewModel::updateSearchQuery,
                  onRunSearch = viewModel::runSearch,
                  onRemoveRecent = viewModel::removeRecentSearch,
                  onClearRecent = viewModel::clearRecentSearches,
                  onCreateNewAccount = {
                    viewModel.startAutoRegister(isAccountSwitch = true)
                    viewModel.showToast("در حال ساخت حساب جدید در پس‌زمینه...")
                  },
                  onOpenCharacter = { ch ->
                    viewModel.navigateTo(AiScreenRoute.Profile(ch.secretSceneId))
                  },
                  onToggleFavorite = viewModel::toggleFavorite,
                )
              }

              is AiScreenRoute.Profile -> {
                AiCharacterProfileView(
                  state = state,
                  onBack = { if (!viewModel.popBack()) onExitToHome() },
                  onToggleFavorite = viewModel::toggleFavorite,
                  onStartChat = { id -> viewModel.navigateTo(AiScreenRoute.Chat(id)) },
                )
              }

              is AiScreenRoute.Chat -> {
                AiChatView(
                  state = state,
                  onBack = { if (!viewModel.popBack()) onExitToHome() },
                  onOpenProfile = { id -> viewModel.navigateTo(AiScreenRoute.Profile(id)) },
                  onExportChat = viewModel::exportChat,
                  onDeleteChat = { id -> viewModel.deleteChatPreservingCharacter(id, navigateBackIfCurrent = true) },
                  onCreateNewAccount = {
                    viewModel.startAutoRegister(isAccountSwitch = true)
                    viewModel.showToast("در حال ساخت حساب جدید در پس‌زمینه...")
                  },
                  onInputChange = viewModel::updateChatInput,
                  onSendMessage = { viewModel.sendChatMessage() },
                  onStopStreaming = viewModel::stopStreaming,
                  onRetryEmptyReply = viewModel::retryEmptyReply,
                  onRegenerateLastBot = viewModel::regenerateLastBotReply,
                  onToggleOriginal = viewModel::toggleOriginalForMessage,
                  onRetryTranslation = viewModel::retryTranslationForMessage,
                  onDeleteMessageConfirmed = viewModel::deleteMessagePaired,
                  onShowToast = viewModel::showToast,
                )
              }

              is AiScreenRoute.Chats -> {
                AiChatsListView(
                  chats = state.chats,
                  onBack = { if (!viewModel.popBack()) onExitToHome() },
                  onOpenChat = { id -> viewModel.navigateTo(AiScreenRoute.Chat(id)) },
                  onDeleteChat = { id -> viewModel.deleteChatPreservingCharacter(id, navigateBackIfCurrent = false) },
                  onGoToDiscover = viewModel::openDiscoverRoot,
                )
              }

              is AiScreenRoute.Settings -> {
                AiSettingsView(
                  state = state,
                  onBack = { if (!viewModel.popBack()) onExitToHome() },
                  onTranslateToggle = viewModel::setTranslateEnabled,
                  onLangModeSelect = viewModel::setLangMode,
                  onShowOriginalDefaultToggle = viewModel::setShowOriginalDefault,
                  onOpenSaved = viewModel::openSavedFilterOnDiscover,
                  onExportAllChats = viewModel::exportAllChats,
                  onClearAllChats = viewModel::clearAllChatsPreservingCharacters,
                  onCreateNewAccount = {
                    viewModel.startAutoRegister(isAccountSwitch = true)
                    viewModel.showToast("در حال ساخت حساب جدید در پس‌زمینه...")
                  },
                  onLogout = viewModel::logoutPreservingHistory,
                )
              }
            }
          }
        }
      }
    }
  }
}
