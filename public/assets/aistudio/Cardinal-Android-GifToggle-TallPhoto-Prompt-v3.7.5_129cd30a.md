# پرامپت ارتقای نسخه اندروید کاردینال (v3.7.5)
### تغییر خودکار آیکون ایموجی به «GIF» + باز شدن خودکار آخرین حالت انتخابی، و اصلاح ابعاد عکس‌های دراز (عمودی/اسکرین‌شات)

> **مخزن هدف:** `https://github.com/mhmdrdapaydar324-bit/apk` (مبتنی بر کامیت فعلی `f28c4b4` — نسخه `3.7.4`)
> **نسخه خروجی:** `versionCode = 375` / `versionName = "3.7.5"`
> **زبان و فناوری:** ۱۰۰٪ Kotlin + Jetpack Compose + Coil — بدون هیچ وابستگی پایتون و بدون نمایش نام هیچ سرویس آپلود شخص ثالثی به کاربر.

---

## دو تغییر دقیق و متمرکز این نسخه (`v3.7.5`)

1. **تغییر خودکار آیکون ایموجی در کادر پیام به «GIF» + به‌خاطر سپردن آخرین حالت انتخابی (`SessionPreferences.kt`، `CardinalEmojiPanel.kt`، `ChatDetailScreen.kt`):**
   - هر وقت کاربر در پنل پایین کیبورد روی تب **`GIF`** زد:
     * آخرین حالت انتخاب‌شده (`"gif"` یا `"emoji"`) در `SessionPreferences` (DataStore) ذخیره شود.
     * **آیکون دکمه ایموجی در کادر پیام (`chat_emoji_toggle`)** به یک آیکون/بج شیک و خوانا به شکل **`GIF`** تغییر پیدا کند (و وقتی پنل باز است، مثل قبل آیکون کیبورد نمایش داده شود).
     * دفعه بعد که کاربر روی آن دکمه در کادر پیام می‌زند (حتی بعد از بستن چت یا بستن و باز کردن مجدد اپ)، **به‌صورت خودکار مستقیم بخش `GIF` باز شود**؛ مگر اینکه کاربر دوباره داخل پنل روی **`ایموجی`** بزند که در آن صورت آیکون دکمه دوباره ایموجی (😊) شده و دفعه بعد ایموجی باز شود!
2. **اصلاح کشیده‌شدن و بیش‌ازحد دراز شدن عکس‌های عمودی/دراز (`CardinalComponents.kt`):**
   - محاسبه دقیق عرض و ارتفاع کادر عکس از روی نسبت ابعاد واقعی تصویر (`intrinsicSize`) با سقف ارتفاع منطقی `310.dp` و جمع‌شدن متناسب عرض حباب برای عکس‌های دراز، تا هم **۱۰۰٪ عکس کامل و بدون حتی ۱ پیکسل بریدگی** دیده شود و هم عکس‌های دراز و اسکرین‌شات‌ها بیش‌ازحد کشیده و غول‌پیکر نشوند و نوار اضافه کنارشان نیفتد.

---

## بخش ۰ — ارتقای نسخه (`app/build.gradle.kts`)

در `app/build.gradle.kts`:
- `versionCode = 375`
- `versionName = "3.7.5"`

---

## بخش ۱ — تغییر آیکون ایموجی به «GIF» و باز شدن خودکار آخرین حالت (`SessionPreferences.kt`، `CardinalEmojiPanel.kt`، `ChatDetailScreen.kt`)

### ۱.۱ — ذخیره دائمی آخرین حالت پنل ایموجی/گیف در `app/src/main/java/com/example/data/local/SessionPreferences.kt`
1. تعریف کلید جدید در `SessionPreferences`:
   ```kotlin
   private val emojiTrayModeKey = stringPreferencesKey("emoji_tray_mode_v1") // "emoji" | "gif"
   ```
2. تعریف Flow و متد ذخیره:
   ```kotlin
   val emojiTrayModeFlow: Flow<String> =
     context.dataStore.data
       .map { prefs -> if (prefs[emojiTrayModeKey] == "gif") "gif" else "emoji" }
       .distinctUntilChanged()

   suspend fun setEmojiTrayMode(mode: String) {
     val normalized = if (mode == "gif") "gif" else "emoji"
     context.dataStore.edit { it[emojiTrayModeKey] = normalized }
   }
   ```
3. حفظ این ترجیح در `clearSessionKeepingUiPrefs` (دقیقاً مشابه `savedAutoImgWifi` و `themeModeKey` در خطوط ۳۶۰–۳۸۵).

### ۱.۲ — ارتقای `app/src/main/java/com/example/ui/components/CardinalEmojiPanel.kt`
1. تغییر دسترسی `EmojiPanelMode` از `private` به `public`:
   ```kotlin
   enum class EmojiPanelMode {
     EMOJI,
     GIF,
   }
   ```
2. کنترل state حالت پنل از بیرون (`Controlled State`) در امضای `CardinalEmojiPanel`:
   ```kotlin
   @Composable
   fun CardinalEmojiPanel(
     recentEmojis: List<String>,
     height: Dp,
     panelMode: EmojiPanelMode,
     onPanelModeChange: (EmojiPanelMode) -> Unit,
     onEmojiSelected: (String) -> Unit,
     onBackspace: () -> Unit,
     onGifSelected: (GifItem) -> Unit,
     onPickLocalGif: () -> Unit,
     modifier: Modifier = Modifier,
   )
   ```
   - به جای `var panelMode by rememberSaveable { mutableStateOf(EmojiPanelMode.EMOJI) }` داخلی، مستقیم از پارامترهای `panelMode` و `onPanelModeChange(...)` استفاده کن!
   - هر جا کاربر روی دکمه سوییچ **`GIF`** کلیک کرد → `onPanelModeChange(EmojiPanelMode.GIF)` صدا زده شود.
   - هر جا کاربر روی دکمه سوییچ **`😊 ایموجی`** کلیک کرد → `onPanelModeChange(EmojiPanelMode.EMOJI)` صدا زده شود.

### ۱.۳ — اتصال به کادر تایپ و دکمه `chat_emoji_toggle` در `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt`
1. در سطح `ChatDetailScreen`، خواندن زنده آخرین حالت از `SessionPreferences`:
   ```kotlin
   val app = remember(context) { context.applicationContext as CardinalApplication }
   val savedEmojiTrayModeStr by
     app.repository.prefs.emojiTrayModeFlow.collectAsStateWithLifecycle(initialValue = "emoji")
   var preferredPanelMode by remember(savedEmojiTrayModeStr) {
     mutableStateOf(
       if (savedEmojiTrayModeStr == "gif") EmojiPanelMode.GIF else EmojiPanelMode.EMOJI
     )
   }
   val onPanelModeChange: (EmojiPanelMode) -> Unit = remember(scope, app) {
     { nextMode ->
       preferredPanelMode = nextMode
       scope.launch {
         app.repository.prefs.setEmojiTrayMode(
           if (nextMode == EmojiPanelMode.GIF) "gif" else "emoji"
         )
       }
     }
   }
   ```
2. پاس دادن `panelMode = preferredPanelMode` و `onPanelModeChange = onPanelModeChange` به `UnifiedInputTray` و از آنجا به `CardinalEmojiPanel` (حدود خطوط ۴۰۷۳–۴۱۱۶ `ChatDetailScreen.kt`).
3. **تغییر آیکون دکمه `chat_emoji_toggle` در کادر تایپ (`ChatDetailScreen.kt` حدود خطوط ۵۸۹۵–۵۹۱۸):**
   ```kotlin
   IconButton(
     onClick = {
       if (trayMode == InputTrayMode.EMOJI) {
         onTrayModeChange(InputTrayMode.KEYBOARD, true)
         runCatching { composerFocusRequester.requestFocus() }
         keyboardController?.show()
       } else {
         onTrayModeChange(InputTrayMode.EMOJI, false)
         keyboardController?.hide()
       }
     },
     modifier = Modifier.size(44.dp).minimumInteractiveComponentSize().testTag("chat_emoji_toggle"),
   ) {
     when {
       trayMode == InputTrayMode.EMOJI -> {
         Icon(
           imageVector = Icons.Outlined.Keyboard,
           contentDescription = "کیبورد",
           tint = extColors.accentText,
           modifier = Modifier.size(22.dp),
         )
       }
       preferredPanelMode == EmojiPanelMode.GIF -> {
         // بج شیک و خوانای GIF به جای آیکون ایموجی — دقیقاً مثل تلگرام!
         Surface(
           shape = RoundedCornerShape(7.dp),
           color = extColors.accentSoft,
           border = BorderStroke(1.3.dp, extColors.accentText.copy(alpha = 0.85f)),
         ) {
           Text(
             text = "GIF",
             color = extColors.accentText,
             fontSize = 10.sp,
             fontWeight = FontWeight.ExtraBold,
             letterSpacing = 0.4.sp,
             modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
           )
         }
       }
       else -> {
         Icon(
           imageVector = Icons.Outlined.SentimentSatisfiedAlt,
           contentDescription = "ایموجی",
           tint = extColors.textSecondary,
           modifier = Modifier.size(22.dp),
         )
       }
     }
   }
   ```
   - **نتیجه:** به محض اینکه کاربر داخل پنل روی «گیف» می‌رود، آیکون کادر تایپ (پس از بستن پنل) به بج خوانای **`GIF`** تغییر می‌کند و دفعه بعد با لمس آن **به‌طور خودکار بخش گیف باز می‌شود**؛ و به محض اینکه دوباره «ایموجی» را انتخاب کند، آیکون به 😊 برمی‌گردد و دفعه بعد ایموجی باز می‌شود!

---

## بخش ۲ — اصلاح کامل ابعاد عکس‌های دراز و عمودی در `app/src/main/java/com/example/ui/components/CardinalComponents.kt`

### علت مشکل در کامیت `f28c4b4` (`CardinalComponents.kt` خطوط ۱۷۷۸–۱۸۱۸):
- در نسخه فعلی، کادر بیرونی `Box` دارای `.widthIn(min = 180.dp, max = 276.dp).heightIn(min = 84.dp, max = 440.dp).fillMaxWidth()` است و `ImageRequest` دارای `Dimension.Undefined` بود.
- برای عکس‌های دراز و عمودی (مانند اسکرین‌شات‌های موبایل با نسبت ۹:۲۰ یا ۹:۲۴):
  1. ارتفاع تا `440.dp` کشیده می‌شد (بیش از نصف ارتفاع کل صفحه چت!).
  2. چون عرض `Box` روی `276.dp` ثابت می‌ماند (`fillMaxWidth()`), در چپ و راست عکس دراز دو حاشیه خاکستری اضافی ایجاد می‌شد و فرم حباب بسیار کشیده و نامتناسب می‌شد.

### اصلاح دقیق (الگوریتم متعادل تلگرام — Zero-Crop + بدون کشیدگی عکس‌های دراز):
در `LinkMediaCard` شاخه `else if (isImage)` (`CardinalComponents.kt` خطوط ۱۷۷۰–۱۸۳۰):
1. استخراج نسبت ابعاد واقعی تصویر (`naturalRatio`) هم برای `dataBitmap` و هم برای `AsyncImage` (از `st.painter.intrinsicSize`):
   ```kotlin
   var naturalRatio by remember(safeMediaUrl) { mutableFloatStateOf(0f) }
   val resolvedRatio =
     remember(dataBitmap, naturalRatio) {
       when {
         dataBitmap != null && dataBitmap.height > 0 ->
           dataBitmap.width.toFloat() / dataBitmap.height.toFloat()
         naturalRatio > 0f -> naturalRatio
         else -> 0f
       }
     }
   ```
2. محاسبه دقیق `(boxWidth, boxHeight)` با سقف ارتفاع منطقی **`310.dp`** و بدون هیچ حاشیه اضافی:
   ```kotlin
   val maxBubbleW = 264.dp
   val maxBubbleH = 310.dp
   val minBubbleW = 136.dp
   val minBubbleH = 92.dp
   val (boxWidth, boxHeight) =
     remember(resolvedRatio) {
       if (resolvedRatio <= 0f) {
         236.dp to 180.dp
       } else {
         val clampedRatio = resolvedRatio.coerceIn(0.42f, 2.6f)
         if (clampedRatio >= 1f) {
           // عکس افقی یا مربعی
           val h = (maxBubbleW / clampedRatio).coerceIn(minBubbleH, maxBubbleH)
           maxBubbleW to h
         } else {
           // عکس عمودی یا دراز (مثلاً اسکرین‌شات گوشی):
           // ارتفاع حداکثر 310dp می‌ماند و عرض کادر دقیقاً متناسب با خود عکس جمع می‌شود!
           val idealH = maxBubbleW / clampedRatio
           if (idealH <= maxBubbleH) {
             maxBubbleW to idealH.coerceAtLeast(minBubbleH)
           } else {
             val fittedW = (maxBubbleH * clampedRatio).coerceIn(minBubbleW, maxBubbleW)
             fittedW to maxBubbleH
           }
         }
       }
     }
   ```
3. اعمال `Modifier.width(boxWidth).height(boxHeight)` روی `Box` (و **حذف `.fillMaxWidth()`** از `Box`!) و استفاده از `Modifier.fillMaxSize()` با **`ContentScale.Fit`** روی `Image` / `AsyncImage`:
   ```kotlin
   val maxWpx = remember(density) { with(density) { 264.dp.roundToPx() }.coerceIn(320, 1080) }
   val maxHpx = remember(density) { with(density) { 310.dp.roundToPx() }.coerceIn(320, 1280) }

   Box(
     modifier =
       modifier
         .width(boxWidth)
         .height(boxHeight)
         .clip(RoundedCornerShape(14.dp))
         .background(Color.Black.copy(alpha = 0.08f))
         .clickable { if (localFile != null || dataBitmap != null || !imgError) showLightbox = true },
     contentAlignment = Alignment.Center,
   ) {
     if (dataBitmap != null) {
       Image(
         bitmap = dataBitmap,
         contentDescription = media.filename ?: "تصویر",
         contentScale = ContentScale.Fit,
         modifier = Modifier.fillMaxSize(),
       )
     } else {
       val modelData: Any = localFile ?: safeMediaUrl
       val mediaReq =
         remember(modelData, retryKey, context, maxWpx, maxHpx) {
           ImageRequest.Builder(context)
             .data(modelData)
             .size(coil.size.Size(maxWpx, maxHpx))
             .scale(coil.size.Scale.FIT)
             .precision(Precision.INEXACT)
             .crossfade(100)
             .setParameter("retry_key", retryKey)
             .build()
         }
       AsyncImage(
         model = mediaReq,
         contentDescription = media.filename ?: "تصویر",
         contentScale = ContentScale.Fit,
         onState = { st ->
           imgLoading = st is AsyncImagePainter.State.Loading
           imgError = st is AsyncImagePainter.State.Error
           if (st is AsyncImagePainter.State.Success) {
             val sz = st.painter.intrinsicSize
             if (sz != androidx.compose.ui.geometry.Size.Unspecified && sz.width > 0f && sz.height > 0f) {
               naturalRatio = sz.width / sz.height
             }
           }
         },
         modifier = Modifier.fillMaxSize(),
       )
     }
     // ... حالت‌های imgLoading / imgError و بج‌های گوشه بالا-راست مثل قبل
   }
   ```
   - **نتیجه روی تمام نسبت‌های تصویر:**
     * **اسکرین‌شات دراز (مثلاً ۹:۲۰):** حباب دقیقاً `~140dp × 310dp` می‌شود — جمع‌وجور، متناسب، بدون کشیده‌شدن روی نصف صفحه، بدون نوار خالی کناره‌ها، و ۱۰۰٪ عکس از بالا تا پایین بدون بریدگی قابل خواندن است!
     * **عکس عمودی پرتره (۳:۴):** `~232dp × 310dp` — متعادل و کامل.
     * **عکس مربعی (۱:۱):** `264dp × 264dp` — کامل و بدون بریدگی.
     * **عکس افقی (۱۶:۹):** `264dp × 148dp` — کامل و بدون بریدگی.

---

## چک‌لیست تست نهایی (`v3.7.5`)

- [ ] کاربر روی دکمه ایموجی می‌زند → داخل پنل تب **GIF** را انتخاب می‌کند → پنل را می‌بندد: آیکون دکمه ایموجی در کادر تایپ به بج **`GIF`** تغییر کرده است.
- [ ] کاربر دوباره روی همان دکمه **`GIF`** می‌زند (حتی بعد از رفتن به چت دیگر یا بستن و باز کردن اپ): مستقیم بخش **GIF** باز می‌شود.
- [ ] کاربر داخل پنل دوباره روی **ایموجی** می‌زند → آیکون دکمه به لبخند ایموجی برمی‌گردد و دفعه بعد بخش ایموجی باز می‌شود.
- [ ] عکس‌های دراز/اسکرین‌شات‌های موبایل در حباب چت دیگر بیش‌ازحد کشیده و غول‌پیکر نمی‌شوند (`maxHeight = 310.dp` و عرض جمع‌شده دقیقاً متناسب با نسبت تصویر)، هیچ حاشیه اضافه کنارشان نمی‌افتد و کل عکس بدون نیاز به تمام‌صفحه کامل دیده می‌شود.
- [ ] `./gradlew assembleDebug` بدون خطا بیلد می‌شود.
