package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AddContactRequest
import com.example.data.model.UserDto
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.ui.components.*
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.viewmodel.MainViewModel
import com.example.util.Formatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
  repo: CardinalRepository,
  mainViewModel: MainViewModel,
  onBack: () -> Unit,
  onOpenChat: (Long) -> Unit,
) {
  val scope = rememberCoroutineScope()
  var contacts by remember { mutableStateOf<List<UserDto>>(mainViewModel.uiState.value.cachedContacts) }
  var query by remember { mutableStateOf("") }
  var isLoading by remember { mutableStateOf(contacts.isEmpty()) }
  var statusMessage by remember { mutableStateOf<String?>(null) }
  var showAddDialog by remember { mutableStateOf(false) }
  var editingContact by remember { mutableStateOf<UserDto?>(null) }
  var searchJob by remember { mutableStateOf<Job?>(null) }

  fun loadContacts(q: String = query, debounceMs: Long = 0L) {
    searchJob?.cancel()
    searchJob =
      scope.launch {
        if (debounceMs > 0L) delay(debounceMs)
        if (contacts.isEmpty()) isLoading = true
        when (val res = repo.getContacts(q)) {
          is ApiResult.Success -> {
            val distinct = res.data.contacts.distinctBy { it.id }
            contacts = distinct
            if (q.isBlank()) mainViewModel.updateContactsCache(distinct)
          }
          is ApiResult.Error -> statusMessage = res.message
        }
        isLoading = false
      }
  }

  LaunchedEffect(Unit) { loadContacts() }

  val extColors = LocalCardinalColors.current

  Scaffold(
    containerColor = extColors.listBackground,
    topBar = {
      Column(modifier = Modifier.background(extColors.topBarBackground).statusBarsPadding()) {
        Row(
          modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("contacts_back_button")) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "بازگشت",
              tint = extColors.textPrimary,
            )
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "مخاطبین",
            style = MaterialTheme.typography.titleLarge,
            color = extColors.textPrimary,
          )
        }
        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
      }
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showAddDialog = true },
        shape = CircleShape,
        containerColor = extColors.accent,
        contentColor = Color.White,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
        modifier = Modifier.navigationBarsPadding().size(56.dp).testTag("contacts_add_fab"),
      ) {
        Icon(Icons.Default.PersonAdd, contentDescription = "افزودن مخاطب")
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      CardinalSoftTextField(
        value = query,
        onValueChange = {
          query = it
          loadContacts(it, debounceMs = 220L)
        },
        placeholder = "جست‌وجوی مخاطب...",
        leadingIcon = Icons.Default.Search,
        trailingContent = {
          if (query.isNotEmpty()) {
            IconButton(
              onClick = {
                query = ""
                loadContacts("")
              }
            ) {
              Icon(Icons.Default.Clear, contentDescription = "پاک کردن")
            }
          }
        },
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("contacts_search_input"),
      )

      if (!statusMessage.isNullOrBlank()) {
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).animateContentSize(),
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(statusMessage.orEmpty(), modifier = Modifier.weight(1f))
            IconButton(onClick = { statusMessage = null }) {
              Icon(Icons.Default.Close, contentDescription = "بستن")
            }
          }
        }
      }

      if (isLoading && contacts.isEmpty()) {
        ShimmerChatListPlaceholder(count = 7)
      } else if (contacts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
              modifier =
                Modifier.size(84.dp)
                  .clip(CircleShape)
                  .background(
                    Brush.linearGradient(
                      listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                      )
                    )
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                Icons.Default.Contacts,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(38.dp),
              )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = "دفترچه مخاطبین شما خالی است.",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "با دکمه پایین می‌توانید مخاطب جدید اضافه کنید.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(contentPadding = PaddingValues(top = 4.dp, bottom = 90.dp)) {
          itemsIndexed(
            items = contacts,
            key = { _, c -> c.id },
            contentType = { _, _ -> "contact_row" },
          ) { idx, contact ->
            Column {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .clickable {
                      mainViewModel.openUserProfilePreview(contact.id)
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                CardinalAvatar(
                  title = contact.customName ?: contact.fullName,
                  avatarUrl = contact.avatarUrl,
                  avatarColor = contact.avatarColor,
                  avatarIsHeavy = contact.avatarIsHeavy,
                  isOnline = contact.isOnline,
                  ringStyle = resolveAvatarRingStyle(contact.isVerifiedBlue, contact.isPremiumYellow),
                  onlineBorderColor = extColors.listBackground,
                  size = 48.dp,
                  compactListMode = true,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = contact.customName ?: contact.fullName,
                      style = MaterialTheme.typography.titleMedium,
                      color = extColors.textPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false),
                    )
                    VerifiedBadgesRow(
                      contact.isVerifiedBlue,
                      contact.isPremiumYellow,
                      badgeSize = 15.dp,
                      isPremiumRed = Formatters.isRedBadgeActive(contact.isPremiumRed || contact.canAccessAnimeHome, contact.redBadgeExpiresAt),
                    )
                  }
                  Text(
                    text =
                      listOfNotNull(
                          contact.phone?.takeIf { it.isNotBlank() }?.let { Formatters.formatPhone(it) },
                          contact.username?.takeIf { it.isNotBlank() }?.let { Formatters.formatHandle(it) },
                        )
                        .joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = extColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(onClick = { editingContact = contact }) {
                  Icon(
                    Icons.Default.Edit,
                    contentDescription = "ویرایش نام مخاطب",
                    tint = extColors.accentText,
                    modifier = Modifier.size(20.dp),
                  )
                }
                IconButton(
                  onClick = {
                    scope.launch {
                      when (val res = repo.deleteContact(contact.id)) {
                        is ApiResult.Success -> {
                          statusMessage = "مخاطب حذف شد."
                          loadContacts()
                        }
                        is ApiResult.Error -> statusMessage = res.message
                      }
                    }
                  }
                ) {
                  Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "حذف مخاطب",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
              if (idx < contacts.lastIndex) {
                CardinalRowDivider(startIndent = 74.dp)
              }
            }
          }
        }
      }
    }
  }

  if (showAddDialog) {
    var identifier by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    CardinalAlertDialog(
      onDismissRequest = { showAddDialog = false },
      title = { Text("افزودن مخاطب جدید") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          CardinalTextField(
            value = identifier,
            onValueChange = { identifier = it },
            label = { Text("شماره موبایل یا ${Formatters.ltrIsolate("@username")}") },
            singleLine = true,
            isLtr = true,
            modifier = Modifier.fillMaxWidth(),
          )
          CardinalTextField(
            value = customName,
            onValueChange = { customName = it },
            label = { Text("نام دلخواه (اختیاری)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val trimmed = identifier.trim()
            if (trimmed.isNotEmpty()) {
              showAddDialog = false
              scope.launch {
                val req =
                  if (trimmed.startsWith("@") || trimmed.any { it.isLetter() }) {
                    AddContactRequest(
                      username = trimmed.removePrefix("@"),
                      customName = customName.trim().ifBlank { null },
                    )
                  } else {
                    AddContactRequest(
                      phone = trimmed,
                      customName = customName.trim().ifBlank { null },
                    )
                  }
                when (val res = repo.addContact(req)) {
                  is ApiResult.Success -> {
                    statusMessage = "مخاطب با موفقیت اضافه شد."
                    loadContacts()
                  }
                  is ApiResult.Error -> statusMessage = res.message
                }
              }
            }
          }
        ) {
          Text("ذخیره")
        }
      },
      dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("لغو") } },
    )
  }

  val targetEdit = editingContact
  if (targetEdit != null) {
    var customName by remember(targetEdit.id) { mutableStateOf(targetEdit.customName ?: targetEdit.fullName) }
    CardinalAlertDialog(
      onDismissRequest = { editingContact = null },
      title = { Text("ویرایش نام نمایشی مخاطب") },
      text = {
        CardinalTextField(
          value = customName,
          onValueChange = { customName = it },
          label = { Text("نام دلخواه") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            editingContact = null
            scope.launch {
              when (
                val res =
                  repo.addContact(
                    AddContactRequest(
                      userId = targetEdit.id,
                      customName = customName.trim().ifBlank { null },
                    )
                  )
              ) {
                is ApiResult.Success -> {
                  statusMessage = "نام مخاطب به‌روزرسانی شد."
                  loadContacts()
                }
                is ApiResult.Error -> statusMessage = res.message
              }
            }
          }
        ) {
          Text("ذخیره")
        }
      },
      dismissButton = { TextButton(onClick = { editingContact = null }) { Text("لغو") } },
    )
  }
}
