package com.example.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.data.repository.AutoRegisterState
import com.example.ui.theme.LocalCardinalColors

@Composable
internal fun AiAuthView(
  state: HushyarUiState,
  autoRegState: AutoRegisterState,
  onExitToHome: () -> Unit,
  onSelectMode: (Int) -> Unit,
  onStartAutoRegister: () -> Unit,
  onCancelAutoRegister: () -> Unit,
  onRealEmailChange: (String) -> Unit,
  onRealEmailCodeChange: (String) -> Unit,
  onSendRealEmailCode: () -> Unit,
  onVerifyRealEmailCode: () -> Unit,
  onChangeRealEmail: () -> Unit,
  onTokenJsonChange: (String) -> Unit,
  onSubmitTokenJson: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val accentStart = Color(0xFF6366F1)
  val accentEnd = Color(0xFFEC4899)

  Box(modifier = Modifier.fillMaxSize().background(extColors.listBackground)) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .align(Alignment.TopCenter)
        .imePadding(),
    ) {
      Surface(color = extColors.topBarBackground, shadowElevation = 1.dp) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onExitToHome,
            modifier = Modifier.testTag("ai_auth_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = extColors.textPrimary)
          }
          Text(
            text = "ورود به هوشیار",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = extColors.textPrimary,
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Box(
          modifier = Modifier
            .size(72.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(accentStart, accentEnd))),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(36.dp),
          )
        }

        Text(
          text = "🤖 گفتگو با هوش مصنوعی (هوشیار)",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "اتصال ۱۰۰٪ مستقیم با اینترنت دستگاه شما و ذخیره رمزنگاری‌شده توکن روی گوشی.",
          style = MaterialTheme.typography.bodySmall,
          color = extColors.textSecondary,
          textAlign = TextAlign.Center,
          lineHeight = 19.sp,
        )

        if (!state.authErrorMessage.isNullOrBlank()) {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("ai_auth_error_banner"),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Text(
              text = state.authErrorMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.7f)),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            TabRow(
              selectedTabIndex = state.authMode.coerceIn(0, 2),
              containerColor = Color.Transparent,
            ) {
              Tab(
                selected = state.authMode == 0,
                onClick = { onSelectMode(0) },
                text = { Text("خودکار", fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier.testTag("ai_auth_tab_auto"),
              )
              Tab(
                selected = state.authMode == 1,
                onClick = { onSelectMode(1) },
                text = { Text("ایمیل من", fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier.testTag("ai_auth_tab_email"),
              )
              Tab(
                selected = state.authMode == 2,
                onClick = { onSelectMode(2) },
                text = { Text("توکن JSON", fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                modifier = Modifier.testTag("ai_auth_tab_token"),
              )
            }

            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              when (state.authMode) {
                0 -> AutoRegisterSection(
                  autoRegState = autoRegState,
                  onStart = onStartAutoRegister,
                  onCancel = onCancelAutoRegister,
                )
                1 -> RealEmailSection(
                  step = state.realEmailStep,
                  email = state.realEmailInput,
                  code = state.realEmailCodeInput,
                  busy = state.isAuthBusy,
                  onEmailChange = onRealEmailChange,
                  onCodeChange = onRealEmailCodeChange,
                  onSendCode = onSendRealEmailCode,
                  onVerifyCode = onVerifyRealEmailCode,
                  onChangeEmail = onChangeRealEmail,
                )
                else -> JsonTokenSection(
                  tokenJson = state.tokenJsonInput,
                  busy = state.isAuthBusy,
                  onChange = onTokenJsonChange,
                  onSubmit = onSubmitTokenJson,
                )
              }
            }
          }
        }

        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(0.75.dp, extColors.cardBorder.copy(alpha = 0.5f)),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = extColors.accent, modifier = Modifier.size(18.dp))
            Text(
              text = "توکن نشست شما با کلید سخت‌افزاری اندروید رمزنگاری می‌شود و تاریخچه چت‌های قبلی با خروج یا تغییر حساب هرگز پاک نمی‌شود.",
              style = MaterialTheme.typography.labelSmall,
              color = extColors.textSecondary,
              lineHeight = 18.sp,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AutoRegisterSection(
  autoRegState: AutoRegisterState,
  onStart: () -> Unit,
  onCancel: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color(0xFF6366F1))
      Text(
        text = "ساخت حساب خودکار با ۳ ایمیل موقت موازی",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = extColors.textPrimary,
      )
    }
    Text(
      text = "برنامه هم‌زمان روی ۳ دامنه مختلف ایمیل موقت می‌سازد و به محض دریافت اولین کد تأیید، نشست شما را فعال می‌کند.",
      style = MaterialTheme.typography.bodySmall,
      color = extColors.textSecondary,
      lineHeight = 19.sp,
    )
    if (autoRegState is AutoRegisterState.Running) {
      Surface(
        modifier = Modifier.fillMaxWidth().testTag("ai_auto_reg_progress"),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF6366F1).copy(alpha = 0.12f),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Color(0xFF6366F1))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${autoRegState.phaseLabel} ${autoRegState.elapsedSeconds} ثانیه",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Bold,
              color = extColors.textPrimary,
            )
            Text(
              text = "تلاش ${autoRegState.attempt} از ${autoRegState.maxAttempts} (حتی با چرخش صفحه ادامه دارد)",
              style = MaterialTheme.typography.labelSmall,
              color = extColors.textSecondary,
            )
          }
        }
      }
      OutlinedButton(
        onClick = onCancel,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_auto_reg_cancel_button"),
      ) {
        Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.size(6.dp))
        Text("لغو ثبت‌نام خودکار")
      }
    } else {
      Button(
        onClick = onStart,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1), contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_auto_reg_start_button"),
      ) {
        Text("شروع ساخت حساب خودکار", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun RealEmailSection(
  step: Int,
  email: String,
  code: String,
  busy: Boolean,
  onEmailChange: (String) -> Unit,
  onCodeChange: (String) -> Unit,
  onSendCode: () -> Unit,
  onVerifyCode: () -> Unit,
  onChangeEmail: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(Icons.Rounded.Email, contentDescription = null, tint = Color(0xFF6366F1))
      Text(
        text = if (step == 0) "ورود با ایمیل واقعی شما" else "تأیید کد ارسال‌شده",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = extColors.textPrimary,
      )
    }

    if (step == 0) {
      OutlinedTextField(
        value = email,
        onValueChange = onEmailChange,
        label = { Text("آدرس ایمیل") },
        placeholder = { Text("example@gmail.com") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth().testTag("ai_real_email_input"),
      )
      Button(
        onClick = onSendCode,
        enabled = !busy,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_send_email_code_button"),
      ) {
        if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
        else Text("ارسال کد تأیید", fontWeight = FontWeight.Bold)
      }
    } else {
      Text(
        text = "کد تأیید به $email ارسال شد.",
        style = MaterialTheme.typography.bodySmall,
        color = extColors.textSecondary,
      )
      OutlinedTextField(
        value = code,
        onValueChange = onCodeChange,
        label = { Text("کد ۴ تا ۶ رقمی") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth().testTag("ai_email_code_input"),
      )
      Button(
        onClick = onVerifyCode,
        enabled = !busy,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_verify_email_code_button"),
      ) {
        if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
        else Text("تأیید و ورود", fontWeight = FontWeight.Bold)
      }
      TextButton(
        onClick = onChangeEmail,
        enabled = !busy,
        modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp).testTag("ai_change_email_button"),
      ) {
        Text("تغییر ایمیل")
      }
    }
  }
}

@Composable
private fun JsonTokenSection(
  tokenJson: String,
  busy: Boolean,
  onChange: (String) -> Unit,
  onSubmit: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(Icons.Rounded.Key, contentDescription = null, tint = Color(0xFF6366F1))
      Text(
        text = "ورود با توکن آماده (JSON)",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = extColors.textPrimary,
      )
    }
    Text(
      text = "JSON شامل کلیدهای session و tourist را وارد کنید. قبل از ذخیره، اعتبار توکن بررسی می‌شود.",
      style = MaterialTheme.typography.bodySmall,
      color = extColors.textSecondary,
      lineHeight = 19.sp,
    )
    OutlinedTextField(
      value = tokenJson,
      onValueChange = onChange,
      label = { Text("{\"session\": \"...\", \"tourist\": \"...\"}") },
      minLines = 4,
      maxLines = 6,
      modifier = Modifier.fillMaxWidth().testTag("ai_token_json_input"),
    )
    Button(
      onClick = onSubmit,
      enabled = !busy,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_token_json_submit_button"),
    ) {
      if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
      else Text("اعتبارسنجی و ورود", fontWeight = FontWeight.Bold)
    }
  }
}
