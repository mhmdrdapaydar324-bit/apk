package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.CardinalSoftTextField
import com.example.ui.theme.BannedRed
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.theme.OnlineEmerald
import com.example.ui.viewmodel.AuthViewModel
import com.example.util.Formatters

@Composable
fun AuthScreen(viewModel: AuthViewModel) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val extColors = LocalCardinalColors.current

  var phone by rememberSaveable { mutableStateOf("") }
  var fullName by rememberSaveable { mutableStateOf("") }
  var username by rememberSaveable { mutableStateOf("") }
  var password by rememberSaveable { mutableStateOf("") }
  var passwordVisible by rememberSaveable { mutableStateOf(false) }

  Scaffold(containerColor = extColors.listBackground) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .verticalScroll(rememberScrollState())
          .statusBarsPadding()
          .imePadding()
          .padding(horizontal = 24.dp)
          .padding(top = 48.dp, bottom = innerPadding.calculateBottomPadding() + 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Official Cardinal Origami Logo with subtle crimson glow
      Box(
        modifier =
          Modifier.size(80.dp)
            .background(
              color = Color(0x2AEF4444),
              shape = RoundedCornerShape(22.dp),
            )
            .padding(2.dp),
        contentAlignment = Alignment.Center,
      ) {
        Image(
          painter = painterResource(id = R.drawable.cardinal_icon_fg_1797603676319),
          contentDescription = "نشان کاردینال",
          modifier = Modifier.size(76.dp).clip(RoundedCornerShape(20.dp)),
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = "کاردینال",
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp),
        fontWeight = FontWeight.Bold,
        color = extColors.textPrimary,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "پیام‌رسان سریع، ایمن و بدون دانلود خودکار رسانه",
        style = MaterialTheme.typography.bodyMedium,
        color = extColors.textSecondary,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(28.dp))

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 420.dp)
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // Soft capsule switcher (ورود | ثبت‌نام)
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(999.dp))
              .background(
                if (extColors.isDark) extColors.topBarBackground
                else extColors.groupedBackground
              )
              .padding(4.dp)
        ) {
          val loginSelected = !state.isRegisterMode
          val loginBg by
            animateColorAsState(
              if (loginSelected) extColors.accent else Color.Transparent,
              label = "loginTab",
            )
          val regBg by
            animateColorAsState(
              if (!loginSelected) extColors.accent else Color.Transparent,
              label = "regTab",
            )

          Surface(
            onClick = { viewModel.setMode(false) },
            shape = RoundedCornerShape(999.dp),
            color = loginBg,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("auth_tab_login"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = "ورود",
                fontWeight = if (loginSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (loginSelected) Color.White else extColors.textSecondary,
              )
            }
          }
          Surface(
            onClick = { viewModel.setMode(true) },
            shape = RoundedCornerShape(999.dp),
            color = regBg,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("auth_tab_register"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = "ثبت‌نام",
                fontWeight = if (!loginSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (!loginSelected) Color.White else extColors.textSecondary,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(22.dp))

        val regStatus = state.registrationStatus
        if (state.isRegisterMode && regStatus != null) {
          if (regStatus.isRegistrationBlocked) {
            Surface(
              color = BannedRed.copy(alpha = 0.12f),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
              Text(
                text =
                  regStatus.message?.takeIf { it.isNotBlank() }
                    ?: "ظرفیت ثبت‌نام جدید در حال حاضر تکمیل شده است.",
                color = BannedRed,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
              )
            }
          } else if (regStatus.effectiveEnabled && regStatus.remaining != null) {
            Surface(
              color = extColors.accentSoft,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
              Text(
                text =
                  regStatus.message?.takeIf { it.isNotBlank() }
                    ?: "ظرفیت باقی‌مانده ثبت‌نام: ${Formatters.formatInt(regStatus.remaining)} نفر",
                color = extColors.accentText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }

        CardinalSoftTextField(
          value = phone,
          onValueChange = {
            phone = it
            viewModel.clearError()
          },
          placeholder = "شماره موبایل (مثلاً 09123456789)",
          leadingIcon = Icons.Default.PhoneAndroid,
          isError = state.fieldErrors.containsKey("phone"),
          errorText = state.fieldErrors["phone"],
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
          modifier = Modifier.heightIn(min = 52.dp).testTag("auth_phone_input"),
        )

        AnimatedVisibility(visible = state.isRegisterMode) {
          Column {
            Spacer(modifier = Modifier.height(12.dp))
            CardinalSoftTextField(
              value = fullName,
              onValueChange = {
                fullName = it
                viewModel.clearError()
              },
              placeholder = "نام و نام خانوادگی",
              leadingIcon = Icons.Default.Person,
              isError = state.fieldErrors.containsKey("full_name"),
              errorText = state.fieldErrors["full_name"],
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
              modifier = Modifier.heightIn(min = 52.dp).testTag("auth_fullname_input"),
            )
            Spacer(modifier = Modifier.height(12.dp))
            CardinalSoftTextField(
              value = username,
              onValueChange = {
                username = it
                viewModel.clearError()
              },
              placeholder =
                "نام کاربری اختیاری (حداقل ${Formatters.formatInt(regStatus?.minUsernameLength ?: 6)} کاراکتر)",
              leadingIcon = Icons.Default.AlternateEmail,
              isError = state.fieldErrors.containsKey("username"),
              errorText = state.fieldErrors["username"],
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
              modifier = Modifier.heightIn(min = 52.dp).testTag("auth_username_input"),
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        CardinalSoftTextField(
          value = password,
          onValueChange = {
            password = it
            viewModel.clearError()
          },
          placeholder = "رمز عبور",
          leadingIcon = Icons.Default.Lock,
          trailingContent = {
            IconButton(onClick = { passwordVisible = !passwordVisible }) {
              Icon(
                imageVector =
                  if (passwordVisible) Icons.Default.VisibilityOff
                  else Icons.Default.Visibility,
                contentDescription = "نمایش یا مخفی کردن رمز عبور",
                tint = extColors.textSecondary,
                modifier = Modifier.size(20.dp),
              )
            }
          },
          visualTransformation =
            if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(
            onDone = {
              val canSubmit =
                !state.isLoading &&
                  (!state.isRegisterMode || (regStatus?.isRegistrationBlocked != true))
              if (canSubmit) {
                if (state.isRegisterMode) {
                  viewModel.register(phone, fullName, password, username)
                } else {
                  viewModel.login(phone, password)
                }
              }
            }
          ),
          isError = state.fieldErrors.containsKey("password"),
          errorText = state.fieldErrors["password"],
          modifier = Modifier.heightIn(min = 52.dp).testTag("auth_password_input"),
        )

        AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
          Surface(
            color = BannedRed.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = BannedRed,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = state.errorMessage.orEmpty(),
                color = BannedRed,
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Button(
          onClick = {
            if (state.isRegisterMode) {
              viewModel.register(phone, fullName, password, username)
            } else {
              viewModel.login(phone, password)
            }
          },
          enabled =
            !state.isLoading &&
              (!state.isRegisterMode || (regStatus?.isRegistrationBlocked != true)),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = extColors.accent),
          elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("auth_submit_button"),
        ) {
          if (state.isLoading) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.dp,
              modifier = Modifier.size(22.dp),
            )
          } else {
            Text(
              text = if (state.isRegisterMode) "ساخت حساب کاردینال" else "ورود به کاردینال",
              style = MaterialTheme.typography.titleMedium,
              color = Color.White,
            )
          }
        }

        if (state.health != null) {
          Spacer(modifier = Modifier.height(20.dp))
          Surface(
            color = OnlineEmerald.copy(alpha = 0.12f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(0.5.dp, OnlineEmerald.copy(alpha = 0.25f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(OnlineEmerald))
              Text(
                text =
                  "سرویس آنلاین • نسخه ${Formatters.toPersianDigits(state.health?.version ?: "3.0.1")}",
                style = MaterialTheme.typography.labelSmall,
                color = OnlineEmerald,
              )
            }
          }
        }
      }
    }
  }
}
