package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.media.AvatarUploadHelper
import com.example.data.media.AvatarUploadState
import com.example.ui.theme.BannedRed
import com.example.ui.theme.LocalCardinalColors
import com.example.util.Formatters
import kotlinx.coroutines.launch

@Composable
fun AvatarPickerRow(
  title: String,
  avatarUrl: String,
  avatarColor: String? = null,
  onAvatarUploaded: (url: String, sizeBytes: Long) -> Unit,
  onAvatarRemoved: () -> Unit,
  onUploadingChanged: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val extColors = LocalCardinalColors.current

  var isUploading by remember { mutableStateOf(false) }
  var progress by remember { mutableFloatStateOf(0f) }
  var errorText by remember { mutableStateOf<String?>(null) }

  val pickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      errorText = null
      isUploading = true
      progress = 0f
      onUploadingChanged(true)
      scope.launch {
        when (
          val res =
            AvatarUploadHelper.uploadAvatar(context, uri) { frac ->
              progress = frac
            }
        ) {
          is AvatarUploadState.Success -> {
            onAvatarUploaded(res.result.url, res.result.sizeBytes)
            errorText = null
          }
          is AvatarUploadState.Error -> {
            errorText = res.message
          }
        }
        isUploading = false
        onUploadingChanged(false)
      }
    }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      color = extColors.groupedBackground,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          CardinalAvatar(
            title = title.ifBlank { "؟" },
            avatarUrl = avatarUrl.ifBlank { null },
            avatarColor = avatarColor,
            size = 56.dp,
            compactListMode = false,
          )
          if (isUploading) {
            Surface(
              color = Color.Black.copy(alpha = 0.45f),
              shape = RoundedCornerShape(999.dp),
              modifier = Modifier.size(56.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                  strokeWidth = 2.5.dp,
                  color = Color.White,
                  modifier = Modifier.size(26.dp),
                )
              }
            }
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "تصویر پروفایل",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = extColors.textPrimary,
          )
          if (isUploading) {
            val pct = (progress * 100f).toInt().coerceIn(0, 100)
            LinearProgressIndicator(
              progress = { progress.coerceIn(0.05f, 1f) },
              color = extColors.accent,
              trackColor = extColors.divider,
              modifier = Modifier.fillMaxWidth().height(4.dp),
            )
            Text(
              text = "در حال بارگذاری... ${Formatters.formatInt(pct)}٪",
              style = MaterialTheme.typography.labelSmall,
              color = extColors.accentText,
            )
          } else {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              FilledTonalButton(
                onClick = {
                  pickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors =
                  ButtonDefaults.filledTonalButtonColors(
                    containerColor = extColors.accentSoft,
                    contentColor = extColors.accentText,
                  ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("avatar_picker_upload_button"),
              ) {
                Icon(
                  Icons.Default.PhotoCamera,
                  contentDescription = "انتخاب تصویر",
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (avatarUrl.isBlank()) "انتخاب تصویر" else "تغییر تصویر",
                  style = MaterialTheme.typography.labelLarge,
                )
              }
              if (avatarUrl.isNotBlank()) {
                TextButton(
                  onClick = {
                    errorText = null
                    onAvatarRemoved()
                  },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                  colors = ButtonDefaults.textButtonColors(contentColor = BannedRed),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("avatar_picker_remove_button"),
                ) {
                  Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "حذف تصویر",
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("حذف", style = MaterialTheme.typography.labelLarge)
                }
              }
            }
          }
        }
      }
    }
    if (!errorText.isNullOrBlank()) {
      Text(
        text = errorText.orEmpty(),
        style = MaterialTheme.typography.labelSmall,
        color = BannedRed,
        modifier = Modifier.padding(horizontal = 6.dp),
      )
    }
  }
}
