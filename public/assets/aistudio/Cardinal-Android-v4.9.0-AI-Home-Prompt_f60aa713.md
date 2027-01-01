# پرامپت مهندسی افزودن بخش «گفتگو با هوش مصنوعی (هوشیار)» و هاب دوتایی «خانه» به اپلیکیشن اندروید کاردینال — نسخه `v4.9.0` (`versionCode = 490`)

> **مبنای سورس فعلی:** مخزن `https://github.com/mhmdrdapaydar324-bit/apk` (کامیت `bf54f3a` / سازگار کامل با تغییرات `v4.8.6`)  
> **هماهنگ با نسخه وب:** Cardinal Messenger Web `v3.25.0`  
> **اصل کلیدی و غیرقابل نقض:**  
> 1. قابلیت **«گفتگو با هوش مصنوعی»** یکی از قابلیت‌های انحصاری **اشتراک تیک قرمز (`isPremiumRed` / `canAccessAnimeHome`)** است.  
> 2. **صفر درصد بار روی سرور کاردینال (`best-zone.ir`):** به هیچ عنوان هیچ درخواست جستجو، جزئیات، احراز هویت، استریم چت، تصویر یا ترجمه‌ای از طریق سرور کاردینال عبور نمی‌کند! **۱۰۰٪ پردازش‌ها، درخواست‌های شبکه، استریم، ترجمه و ذخیره‌سازی تاریخچه مستقیماً با اینترنت و دستگاه خود کاربر انجام می‌شود.** (تنها تعامل با سرور کاردینال همان چک تک‌بار و چندصدبایتی اشتراک تیک قرمز `GET /anime/access` است که از قبل در اپ وجود دارد.)

---

## ⚠️ قوانین غیرقابل تغییر پروژه
- در `app/build.gradle.kts` به `signingConfigs`، `applicationId`، `minSdk = 24` و `buildTypes` دست نزنید؛ فقط `versionCode = 490` و `versionName = "4.9.0"` را آپدیت کنید.
- **نیازی به افزودن هیچ کتابخانه سنگین خارجی (مانند ML Kit یا WorkManager یا Security-Crypto منسوخ‌شده) نیست!** تمام نیازها با کتابخانه‌های موجود پروژه (`OkHttp 4.10`, `Room 2.7`, `DataStore 1.1.7`, `Coil 2.7`, `Coroutines`, `org.json`, و `AndroidKeyStore AES/GCM` نیتیو) به تمیزترین و سبک‌ترین شکل پیاده‌سازی می‌شوند تا APK سبک بماند و بیلد بدون کوچک‌ترین خطای Gradle انجام شود.
- به هیچ بخش فعلی **انیمه (`AnimeHomeScreen.kt`, `AnimeHubViewModel.kt`, `OnDeviceAnimeEngine.kt`)** یا پیام‌رسان (`CardinalDatabase` نسخه ۲) آسیبی نزنید.
- در تمام ماژول هوش مصنوعی از **WebView استفاده نشود** — همه‌چیز با HTTP نیتیو (`OkHttp`) و Compose نیتیو پیاده‌سازی شود.
- توکن `session` و هدر `Cookie` **هرگز** در `Logcat` یا `SharedPreferences` ساده ذخیره/چاپ نشوند!

---

## 🧭 بخش ۱: معماری ناوبری جدید بخش «خانه» (`HomeHubSelectorScreen`)

### ۱.۱. مسیرهای ناوبری در `MainActivity.kt`
در `MainActivity.kt` (حوالی خطوط `768–950`):
1. یک Route جدید به نام **`"red_home_hub"`** اضافه کنید که `HomeHubSelectorScreen` را نمایش می‌دهد.
2. یک Route جدید به نام **`"ai_hub"`** اضافه کنید که `HushyarAiScreen` (بخش کامل گفتگو با هوش مصنوعی) را نمایش می‌دهد.
3. اتصالات `onOpenAnimeHome`:
   - در `composable("home")` (`HomeScreen.kt` — دکمه «خانه» در Drawer و هدر) و در `composable("settings")` (`ProfileAndSettingsScreen.kt` — دکمه «ورود به بخش خانه»):
     هدایت را به **`navController.navigate("red_home_hub") { launchSingleTop = true }`** تغییر دهید!
   - **بسیار مهم:** در `composable("chat/{chatId}...")` (`ChatDetailScreen.kt` خط `867` — جایی که کاربر روی **کارت انیمه اشتراک‌گذاری‌شده** داخل چت کلیک می‌کند):
     همچنان مستقیم به **`"anime_home"`** هدایت شود تا جزئیات همان انیمه بدون مرحله اضافه باز شود!
4. در `HomeScreen.kt` (خط `834`) و `ProfileAndSettingsScreen.kt` (خط `530`):
   - توضیحات دسترسی تیک قرمز را به‌روزرسانی کنید به: `"بخش خانه (هوش مصنوعی و انیمه)"` و `"برای دسترسی به بخش خانه (هوش مصنوعی و انیمه) فعال نیست"`.

### ۱.۲. طراحی و رفتار `HomeHubSelectorScreen` (`ui/screens/HomeHubSelectorScreen.kt`)
وقتی کاربر بخش **«خانه»** را انتخاب کرد:
1. **بررسی اشتراک تیک قرمز (Red Badge Gate):**
   - ابتدا از وضعیت کاربر فعلی (`mainViewModel` / `Formatters.isRedBadgeActive(isPremiumRed || canAccessAnimeHome, redBadgeExpiresAt)`) و یک بررسی سبک `repo.getAnimeAccess()` (با کش ۵ دقیقه‌ای مشابه `AnimeHubViewModel`) وضعیت تیک قرمز تأیید شود.
   - **اگر تیک قرمز فعال نباشد:** صفحه قفل شیک تیک قرمز (با همان نشان قرمز کاردینال، معرفی هر دو قابلیت **«🤖 گفتگو با هوش مصنوعی»** و **«🎬 آرشیو کامل انیمه و سریال»**، دکمه «بررسی مجدد اشتراک» و دکمه بازگشت) نمایش داده شود. **کاربر بدون تیک قرمز به هیچ وجه نتواند وارد بخش هوش مصنوعی یا انیمه شود!**
2. **اگر تیک قرمز فعال باشد:**
   - هدر «خانه کاردینال» + نمایش روزهای باقی‌مانده اشتراک تیک قرمز.
   - **۲ کارت بزرگ، مدرن و خوانا** (هماهنگ با تم دارک/لایت کاردینال):
     1. **کارت ۱ — 🤖 گفتگو با هوش مصنوعی**
        - زیرعنوان: «گفتگوی مستقیم، زنده و فارسی با شخصیت‌های هوش مصنوعی (پردازش مستقیم روی دستگاه شما)»
        - برچسب: «ویژه تیک قرمز»
        - با لمس -> `navController.navigate("ai_hub") { launchSingleTop = true }`
     2. **کارت ۲ — 🎬 انیمه و سریال**
        - زیرعنوان: «ویترین سینمایی، مرور ژانرها، دانلود با کیفیت‌های مختلف و پخش آنلاین»
        - برچسب: «ویژه تیک قرمز»
        - با لمس -> `navController.navigate("anime_home") { launchSingleTop = true }`

---

## 🧱 بخش ۲: ساختار پکیج مستقل هوش مصنوعی (`com.example.ai`)

تمام کدهای هوش مصنوعی را ایزوله و تمیز داخل پکیج `com.example.ai` قرار دهید تا هیچ تداخلی با پیام‌رسان نداشته باشد:

```
com.example.ai/
├── data/
│   ├── local/
│   │   ├── HushyarAiDatabase.kt         // Room DB مستقل (hushyar_ai.db)
│   │   ├── HushyarEntities.kt           // Character, Chat, Message, TranslationCache, SearchCache
│   │   ├── HushyarDao.kt                // DAO کامل با Flow و حذف جفتی
│   │   ├── HushyarSecureTokenStore.kt   // AES-256-GCM با AndroidKeyStore (ذخیره امن session & tourist)
│   │   └── HushyarPreferences.kt        // DataStore تنظیمات (translate, lang_mode, show_original, recentSearches)
│   ├── remote/
│   │   ├── HushyarNetworkClient.kt      // OkHttpClient کاملاً مستقل (صفر ارتباط با سرور کاردینال!)
│   │   ├── PolyBuzzApiClient.kt         // search, detailguest, msgbystream (NDJSON Flow), passport auth
│   │   ├── TempMailClient.kt            // temp-mail.io (domains, new, messages با ۳ دامنه موازی)
│   │   └── HushyarTranslator.kt         // تشخیص زبان آفلاین (یونیکد) + زنجیره MyMemory -> Google -> Original + کش Room
│   └── repository/
│       └── HushyarAiRepository.kt       // ترکیب شبکه، Room، استخر ۴۶ کلیدواژه، مدیریت خطاها، ثبت‌نام پس‌زمینه، خروجی txt
├── ui/
│   ├── HushyarAiViewModel.kt            // StateFlowهای مقاوم به چرخش صفحه + گیت تیک قرمز
│   ├── HushyarAiScreen.kt               // میزبان ناوبری داخلی (Splash/Gate, Auth, Home, Search, Profile, Chat, Chats, Settings)
│   ├── AiAuthComponents.kt              // ۳ روش ورود (خودکار ۳ دامنه + شمارنده، ایمیل واقعی + کد، توکن JSON)
│   ├── AiDiscoverAndSearchViews.kt      // فید کشف با دسته‌بندی/ذخیره‌شده‌ها/دکمه بیشتر + جستجو با تاریخچه ۸تایی
│   ├── AiProfileAndChatViews.kt         // پروفایل کاراکتر + صفحه چت استریم NDJSON با تمام اکشن‌ها
│   └── AiChatsAndSettingsViews.kt       // لیست گفتگوها + صفحه تنظیمات و خروجی ACTION_SEND
```

همچنین در **`CardinalApplication.kt`**:
- یک نمونه lazy و singleton از `hushyarAiRepository: HushyarAiRepository` تعریف کنید (با یک `CoroutineScope(SupervisorJob() + Dispatchers.IO)` در سطح Application تا جریان ثبت‌نام خودکار اگر کاربر موقتاً از صفحه خارج شد یا صفحه را چرخاند همچنان ادامه یابد و در حالت معلق نماند!).

---

## 🗄️ بخش ۳: لایه داده محلی و امنیت

### ۳.۱. دیتابیس مستقل Room (`HushyarAiDatabase`, فایل `hushyar_ai.db`)
دقیقاً با ۵ موجودیت زیر (بدون دست زدن به `CardinalDatabase`):

1. **`AiCharacterEntity`** (`tableName = "ai_characters"`):
   - `secretSceneId: String` (`@PrimaryKey`)
   - `sceneName: String`, `oriSceneName: String?`
   - `brief: String?`, `briefFa: String?`
   - `avatarUrl: String?`, `coverUrl: String?`, `chatBgUrl: String?`
   - `speechText: String?`, `speechTextFa: String?`
   - `tagsJson: String = "[]"` (JSON آرایه برچسب‌ها)
   - `totalChatCnt: Int = 0`, `followedCnt: Int = 0`, `currentChatStyleId: Int = 1`
   - `isFavorite: Boolean = false`
   - `lastOpenedAt: Long? = null`
2. **`AiChatEntity`** (`tableName = "ai_chats"`):
   - `id: String` (`@PrimaryKey` = `secretSceneId`)
   - `characterId: String`
   - `conversationLang: String = "en"` (ISO-639-1)
   - `lastMessagePreview: String? = null`
   - `updatedAt: Long`, `createdAt: Long`
3. **`AiMessageEntity`** (`tableName = "ai_messages"`):
   - `id: Long` (`@PrimaryKey(autoGenerate = true)`)
   - `chatId: String` (Indexed)
   - `role: String` (`"user"` | `"bot"` | `"system"`)
   - `textShown: String` (متن نمایشی — معمولاً فارسی)
   - `textRaw: String?` (متن اصلی انگلیسی/زبان شخصیت)
   - `textSent: String?` (متن ترجمه‌شده ارسالی به API برای `role == "user"`)
   - `langRaw: String?`
   - `isIncomplete: Boolean = false` (برای قطع وسط استریم)
   - `translationFailed: Boolean = false` (برای دکمه «تلاش مجدد ترجمه» در پیام اول یا پاسخ‌ها)
   - `createdAt: Long`
   - `isDeleted: Boolean = false` (حذف نرم)
4. **`AiTranslationCacheEntity`** (`tableName = "ai_translation_cache"`):
   - `cacheKey: String` (`@PrimaryKey` = SHA-256 از `"$fromLang|$toLang|$text"`)
   - `translatedText: String`
   - `createdAt: Long`
5. **`AiSearchCacheEntity`** (`tableName = "ai_search_cache"`):
   - `queryKey: String` (`@PrimaryKey` = query نرمال‌شده lowercase)
   - `resultIdsJson: String` (آرایه JSON از `secretSceneId`ها به ترتیب)
   - `cachedAt: Long` (TTL دقیقاً **۱۰ دقیقه = `600_000L` میلی‌ثانیه** برای صرفه‌جویی در سهمیه جستجو!)

### ۳.۲. ذخیره امن توکن (`HushyarSecureTokenStore.kt`)
- از **`AndroidKeyStore`** با کلید `AES/GCM/NoPadding` (256-bit, alias = `"cardinal_hushyar_token_key"`) برای رمزنگاری `session` (۶۴ کاراکتر hex)، `tourist` (`tourist_<uuid-v4>-<6 digits>`) و `createdAt` و ذخیره ciphertext در `SharedPreferences("hushyar_ai_secure_prefs", MODE_PRIVATE)` استفاده کنید.
- در `res/xml/backup_rules.xml` و `res/xml/data_extraction_rules.xml` فایل `hushyar_ai_secure_prefs.xml` را از بکاپ ابری exclude کنید.
- **هرگز** `session`، `tourist` یا هدر `Cookie` را در `Log` چاپ نکنید.

### ۳.۳. تنظیمات محلی (`HushyarPreferences.kt` با DataStore)
- `translate_enabled: Boolean = true`
- `lang_mode: AiLangMode = AiLangMode.AUTO` (`AUTO` | `ALWAYS_EN` | `ONLY_FA`)
- `show_original_default: Boolean = false`
- `recent_searches: List<String>` (حداکثر **۸** جستجوی اخیر، بدون تکرار)

---

## 🌐 بخش ۴: لایه شبکه مستقیم (`HushyarNetworkClient` + APIهای تست‌شده)

### ۴.۱. تنظیمات OkHttpClient اختصاصی (۱۰۰٪ مستقیم با اینترنت کاربر)
- کلاینت `OkHttpClient` جداگانه بسازید (به هیچ عنوان interceptorهای کاردینال یا توکن کاردینال را به آن وصل نکنید!).
- تایم‌اوت‌ها:
  - برای درخواست‌های معمولی (`search`, `detailguest`, `passport`, `temp-mail`): `connectTimeout = 30s`, `readTimeout = 30s`, `writeTimeout = 30s`.
  - برای درخواست استریم (`msgbystream`): `connectTimeout = 30s`, `readTimeout = 90s` (یا `0` برای جریان آزاد)، بدون بافرینگ بدنه!
- **هدرهای مشترک برای تمام درخواست‌های `api.polybuzz.ai`:**
  ```
  Cookie:          _ga=GA1.1.577808608.1732875854; poly_cuid=<tourist>; polyai-locale=en; polyai-locale-key=5; client_viewport_width=393; __zs_cuid=dfd80cdab9453dcfe99cb76383f4ace8; session=<session>; _ga_4W1CFQB47F=GS1.1.1732875853.1.1.1732876488.46.0.1304718841
  Cuid:            <tourist>
  Origin:          https://www.polybuzz.ai
  Referer:         https://www.polybuzz.ai/
  User-Agent:      Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36
  X-LanguageID:    5
  X-LocalTimezone: Asia/Tehran
  Accept-Language: fa-IR,fa;q=0.9,en-US;q=0.8,en;q=0.7
  ```
- **بررسی اجباری انقضای توکن در هر پاسخ `api.polybuzz.ai`:**
  اگر `errNo == 300000` یا `errNo == 310000` بود:
  1. توکن (`session` + `tourist`) پاک شود.
  2. تاریخچه چت‌ها و کاراکترهای Room **به هیچ وجه پاک نشوند!**
  3. کاربر به صفحه ورود هوش مصنوعی هدایت شود با پیام: `«نشست منقضی شد. دوباره وارد شوید»`.

### ۴.۲. تمام Endpointهای پیاده‌سازی‌شده (دقیقاً مطابق مستند تست‌شده)

1. **جستجوی کاراکتر (`POST https://api.polybuzz.ai/api/scene/search`):**
   - `Content-Type: application/json; charset=UTF-8`
   - بدنه دقیق: `{"query": "<text>", "page": 1, "pageSize": 12}` (نام فیلد حتماً **`query`** باشد؛ اگر `query` خالی بود قبل از ارسال متوقف شود؛ `pageSize` حداکثر `30`).
   - خواندن `data.list` + بررسی `data.searchLimit`, `data.searchCuidLimit`, `data.searchScenesNumLimit`: اگر هر کدام `true` و لیست خالی بود -> وضعیت `QUOTA_EXCEEDED` (پیام: `«سهمیه جستجوی این حساب تمام شده. حساب جدید بسازید»` + دکمه ساخت حساب جدید — **چت و کاراکترهای ذخیره‌شده هرگز مسدود نشوند!**).
   - **دور زدن محدودیت نادیده گرفتن `page` در فید خانه:**
     یک استخر دقیق از **۴۶ کلیدواژه انگلیسی** تعریف کنید:
     ```kotlin
     val FEED_KEYWORD_POOL = listOf(
       "a", "love", "anime", "fantasy", "girl", "boy", "school", "magic", "vampire", "wolf",
       "knight", "king", "queen", "princess", "pirate", "dragon", "demon", "angel", "teacher",
       "doctor", "detective", "mafia", "assassin", "hero", "villain", "robot", "alien", "fairy",
       "witch", "ghost", "soldier", "prince", "boss", "roommate", "neighbor", "classmate",
       "sister", "brother", "friend", "enemy", "adventure", "romance", "horror", "mystery",
       "historical", "weak"
     )
     ```
     هر بار فشردن دکمه «بیشتر» کلیدواژه بعدیِ استفاده‌نشده را می‌فرستد و **تکراری‌زدایی منحصراً بر اساس `secretSceneId`** (نه `sceneName`) انجام می‌شود. وقتی کل استخر تمام شد دکمه «بیشتر» مخفی شود.
   - نگاشت آواتار: در پاسخ `search` فیلد آواتار `chatbotAvatarUrl` است، و در `detailguest` نامش `sceneAvatarUrl` — هر دو پشتیبانی و با هم ادغام شوند.

2. **جزئیات کاراکتر (`POST https://api.polybuzz.ai/api/scene/detailguest`):**
   - `Content-Type: application/json; charset=UTF-8`
   - بدنه دقیق: `{"fevc": <System.currentTimeMillis() / 1000>, "secretSceneId": "<id>"}`
   - استخراج: `secretSceneId`, `sceneName`, `oriSceneName`, `sceneAvatarUrl`, `homeCoverUrl`, `conversationBackgroundImg`, `sceneBrief`, `speechText`, `sceneTags`, `totalChatCnt`, `followedCnt`, `currentChatStyleId` (نادیده گرفتن `systemRole` و `needLive2D`).
   - پشتیبانی از استخراج `secretSceneId` از لینک پالی‌باز در صورت پیست لینک در جستجو (بخش بعد از آخرین خط تیره `-` در `.../character/chat/<slug>-<secretSceneId>`).

3. **ارسال پیام و استریم NDJSON واقعی (`POST https://api.polybuzz.ai/api/conversation/msgbystream`):**
   - `Content-Type: application/x-www-form-urlencoded` (فرم، نه JSON! با `FormBody.Builder()` برای URL-encode خودکار `speechText`).
   - فیلدها:
     - `secretSceneId=<id>`
     - `mediaType=2`
     - `speechText=<متن≤2000 کاراکتر>`
     - `needLive2D=2`
     - `currentChatStyleId=<از detailguest یا 1>`
     - `selectId=<عدد تصادفی ۱۲ رقمی بین 100_000_000_000L تا 999_999_999_999L>`
   - **پارس کردن استریم NDJSON روی `Dispatchers.IO` به صورت `Flow<String>`:**
     ```kotlin
     response.body?.source()?.use { source ->
       val buffer = StringBuilder()
       while (currentCoroutineContext().isActive && !source.exhausted()) {
         val line = source.readUtf8Line() ?: break
         if (line.isBlank()) continue
         buffer.append(line)
         val parsed = runCatching { JSONObject(buffer.toString()) }.getOrNull() ?: continue
         buffer.clear()
         val errNo = parsed.optInt("errNo", 0)
         if (errNo == 300000 || errNo == 310000) throw HushyarTokenExpiredException()
         val content = parsed.optString("content", "")
         if (content.isNotEmpty()) emit(content)
       }
     }
     ```
   - **لغو (دکمه توقف):** `Job.cancel()` همراه با `call.cancel()` روی `OkHttp Call`؛ اگر متن جزئی جمع شده بود با `isIncomplete = true` در Room ذخیره شود و در UI نشانه «ناقص» + دکمه «تلاش مجدد» نشان دهد!
   - اگر مجموع `content`ها خالی بود: پیام `«پاسخی دریافت نشد. دوباره تلاش کنید»` + دکمه تلاش مجدد.

4. **جریان احراز هویت ۳-روشی (`passport.polybuzz.ai` + `api.internal.temp-mail.io`):**
   - تولید `tourist`: `"tourist_${UUID.randomUUID()}-${(100000..999999).random()}"` — **قبل از اولین درخواست passport** ساخته و تا پایان همان جریان در هدر `Cookie: poly_cuid=<tourist>; polyai-locale=en; polyai-locale-key=5` ثابت نگه داشته شود.
   - **روش الف — ثبت‌نام خودکار با ۳ ایمیل موقت موازی روی ۳ دامنه مختلف:**
     1. `GET https://api.internal.temp-mail.io/api/v3/domains` با هدرهای `Application-Name: web`, `Application-Version: 2.4.2`, `Origin: https://temp-mail.io`, `Referer: https://temp-mail.io/`.
     2. انتخاب ۳ دامنه public متمایز و ساخت هم‌زمان ۳ ایمیل با `POST https://api.internal.temp-mail.io/api/v3/email/new` و بدنه `{"min_name_length":10,"max_name_length":10,"domain":"<d>"}` (تایم‌اوت ۳۰ ثانیه، ۳ بار retry با فاصله ۳ ثانیه).
     3. ارسال کد برای هر ۳ ایمیل از طریق `POST https://passport.polybuzz.ai/session/web/sendemailcode` با فرم `email=<e>&appId=speakmaster&division=1&os=pcweb` و `Cookie: poly_cuid=<tourist>; polyai-locale=en; polyai-locale-key=5`, `Origin: https://www.polybuzz.ai`, `Referer: https://www.polybuzz.ai/`.
     4. هر **۵ ثانیه** (تا حداکثر **۱۲۰ ثانیه** همراه با شمارنده ثانیه زنده در UI و دکمه «لغو») بررسی `GET https://api.internal.temp-mail.io/api/v3/email/{email}/messages` برای ایمیل‌های فعال؛ استخراج کد با Regex `\b(\d{4,6})\b` روی `subject + "\n" + body_text + "\n" + body_html`.
     5. به محض دریافت اولین کد معتبر: `POST https://passport.polybuzz.ai/session/web/emaillogin` با فرم `email=<e>&code=<code>&appId=speakmaster&os=pcweb` و استخراج `data.session` (۶۴ کاراکتر hex) -> ذخیره امن در `HushyarSecureTokenStore`!
     6. در صورت شکست پس از ۳ تلاش کلی -> نمایش پیام: `«ایمیل تأیید نرسید. با ایمیل خودتان ثبت‌نام کنید»`.
   - **روش ب — ثبت‌نام با ایمیل واقعی کاربر:**
     - صفحه دووضعیتی (`ورودی ایمیل` -> `ورودی کد`)؛ دکمه «تغییر ایمیل» به مرحله اول برمی‌گردد و `tourist` جدید می‌سازد!
   - **روش ج — ورود با توکن آماده (JSON شامل `session` و `tourist`):**
     - **اعتبارسنجی اجباری قبل از ذخیره:** ارسال یک `POST /api/scene/search` با `query = "a", page = 1, pageSize = 1`؛ اگر `errNo == 300000 || errNo == 310000` بود رد شود و ذخیره نشود!

---

## 🌍 بخش ۵: خط لوله تشخیص زبان آفلاین و ترجمه (`HushyarTranslator.kt`)

1. **تشخیص زبان سریع و آفلاین روی دستگاه (بدون ML Kit و بدون اینترنت):**
   - شمارش کاراکترها در بازه‌های یونیکد:
     - `0600–06FF` -> `"fa"` (تشخیص فارسی/عربی)
     - `0400–04FF` -> `"ru"`, `3040–30FF` -> `"ja"`, `AC00–D7AF` -> `"ko"`, `4E00–9FFF` -> `"zh"`, `0E00–0E7F` -> `"th"`, `0900–097F` -> `"hi"`, `0590–05FF` -> `"he"`, سایر موارد -> `"en"`.
   - برای متن‌های کوتاه‌تر از ۲۰ کاراکتر بدون کاراکتر شاخص، به `conversationLang` فعلی تکیه کند.
2. **زنجیره ترجمه با کش Room و Fallback خودکار:**
   - اول چک کردن `AiTranslationCacheEntity` در Room (بر اساس `SHA-256("$from|$to|$text")`).
   - در صورت نبود در کش:
     1. **`MyMemory`** (`GET https://api.mymemory.translated.net/get?q=<enc>&langpair=$from|$to`) — بررسی شود اگر `translatedText` با `"MYMEMORY WARNING"` شروع شد، به‌عنوان خطای سهمیه تلقی و فوری به Google برود!
     2. **`Google Translate`** (`GET https://translate.googleapis.com/translate_a/single?client=gtx&sl=$from&tl=$to&dt=t&q=<enc>` با هدر `User-Agent: Mozilla/5.0 ...`) — الحاق همه `result[0][i][0]` و رد کردن پاسخ غیرJSON (مثلاً 302 کپچا).
     3. **Fallback نهایی:** برگرداندن متن اصلی با `failed = true` تا دکمه «تلاش مجدد ترجمه» نشان داده شود.
   - بدون retry اضافی روی هر سرویس (فقط انتقال سریع به fallback بعدی).
3. **خط لوله رفت‌وبرگشت در چت (دقیقاً مطابق بخش ۱۰.۱ مستند):**
   - اگر `translate_enabled == false` یا `lang_mode == ONLY_FA` -> پیام کاربر بدون تغییر ارسال می‌شود.
   - اگر `lang_mode == ALWAYS_EN` -> زبان هدف `"en"`.
   - اگر `lang_mode == AUTO` -> زبان هدف = `chat.conversationLang` (مبنا: زبان آخرین پیام `bot`).
   - اگر زبان پیام کاربر != زبان هدف -> ترجمه به زبان هدف و ذخیره در `textSent` -> ارسال `textSent` به `msgbystream`.
   - پس از دریافت پاسخ خام `replyRaw`:
     - تشخیص `langRaw = detectLang(replyRaw)` و به‌روزرسانی `chat.conversationLang = langRaw` در Room و هدر چت (`زبان مکالمه: ...`).
     - نمایش تدریجی استریم در حباب و پس از پایان استریم (در صورت فعال بودن ترجمه و `langRaw != "fa"`): ترجمه `replyRaw` به `"fa"` -> ذخیره `textShown = فارسی` و `textRaw = replyRaw` در Room!

---

## 📱 بخش ۶: مشخصات تعاملی کامل صفحات (`HushyarAiScreen.kt`)

تمام صفحات زیر با **زبان فارسی RTL** و هماهنگ با تم تاریک/روشن کاردینال پیاده‌سازی شوند:

1. **Splash / Gate داخلی هوش مصنوعی:**
   - چک توکن موجود -> اگر معتبر است به صفحه کشف (خانه هوش مصنوعی)، وگرنه به صفحه ورود (`AiAuthView`).
2. **صفحه ورود (`AiAuthView`):**
   - ۳ کارت/تب واضح: (۱) ثبت‌نام خودکار با شمارنده ثانیه (`در حال ساخت حساب... N ثانیه` / `منتظر ایمیل... N ثانیه` + دکمه لغو)، (۲) ثبت‌نام با ایمیل خود کاربر (`ورودی ایمیل` -> `ورودی کد` + دکمه تغییر ایمیل)، (۳) ورود با توکن JSON آماده (با اعتبارسنجی اجباری).
3. **صفحه خانه / کشف شخصیت‌ها (`AiDiscoverHomeView`):**
   - نوار چیپ دسته‌بندی‌ها (`همه`, `انیمه`, `فانتزی`, `عاشقانه`, `اکشن`, `جادو`, `کارآگاهی`, `علمی‌تخیلی`, و **چیپ «ذخیره‌شده‌ها ⭐»**).
   - دکمه‌های هدر: جستجو، گفتگوها (با شمارنده)، تنظیمات، و دکمه بازگشت به «خانه کاردینال».
   - اسکلت لودینگ (۳ کارت)، شمارنده `«N شخصیت»`، دکمه **«بیشتر»** (چرخش روی ۴۶ کلیدواژه و پنهان شدن پس از اتمام استخر)، کارت‌های با تصویر Coil مستقیم از `cdn.polyspeak.ai` (و پلیس‌هولدر گرادیانی با حرف اول نام در نبود تصویر یا خطا).
   - هندل `searchLimit` با دکمه «ساخت حساب جدید» + بنر «حالت آفلاین» با نمایش کاراکترهای کش‌شده از Room.
4. **صفحه جستجو (`AiSearchView`):**
   - اعتبارسنجی متن خالی (درخواست فرستاده نشود)، نمایش حداکثر ۸ جستجوی اخیر به صورت چیپ قابل لمس، کش ۱۰ دقیقه‌ای Room، تکراری‌زدایی با `secretSceneId`، و هندل `QUOTA_EXCEEDED`.
5. **صفحه پروفایل کاراکتر (`AiCharacterProfileView`):**
   - نمایش فوری داده پایه (بدون صبر برای شبکه)، دریافت هم‌زمان `detailguest`، ترجمه خودکار `sceneBrief` با کش Room، نمایش کاور + آواتار + برچسب‌ها + آمار گفتگوها، دکمه ستاره (ذخیره‌سازی)، و دکمه **«شروع گفتگو»** (که حتی در حالت آفلاین برای گفتگوهای قبلی با داده Room کار کند!).
6. **صفحه چت (`AiChatScreen`):**
   - پس‌زمینه محو از `conversationBackgroundImg` (با شفافیت کم ~`0.14f` برای خوانایی عالی متن).
   - هدر شامل: آواتار، نام شخصیت، برچسب **`زبان مکالمه: <نام فارسی زبان>`**، و منوی ۳نقطه (`اطلاعات شخصیت` / `خروجی گفتگو (.txt)` / `حذف گفتگو` / `حساب جدید`).
   - **ورود به چت جدید:** اگر گفتگوی قبلی در Room نیست -> دریافت `speechText` از `detailguest` -> نمایش فوری `«در حال ترجمه پیام اول...»` -> ترجمه به فارسی و جایگزینی + ذخیره هر دو نسخه (`textShown` و `textRaw`) در Room (در شکست ترجمه: نمایش متن اصلی + دکمه «تلاش مجدد ترجمه»).
   - **ارسال پیام و استریم:**
     - متن ورودی فقط **بعد از شروع ارسال موفق** پاک شود؛ در خطای ارسال یا آفلاین، متن به فیلد ورودی برگردد!
     - حباب «در حال نوشتن...» تا رسیدن اولین chunk -> سپس نمایش تدریجی (typewriter) + دکمه **«توقف»** (غیرفعال بودن دکمه ارسال حین استریم) + اسکرول خودکار به پایین.
   - **اکشن‌های لمس روی پیام‌ها:**
     - **کپی** (کپی در کلیپ‌بورد + اسنک‌بار/توست)
     - **متن اصلی / فارسی** (جابه‌جایی نمایش بین `textShown` و `textRaw`)
     - **حذف** (دیالوگ تأیید؛ **قاعده مهم:** حذف پیام `user` حتماً پیام `bot` بلافاصله بعد از آن را هم حذف کند، اما حذف پیام `bot` فقط خودش را حذف کند!)
     - **دکمه «پاسخ دیگر»** (فقط زیر آخرین پاسخ `bot`: حذف آخرین پاسخ و ارسال مجدد آخرین پیام کاربر برای گرفتن پاسخ جدید!).
7. **صفحه لیست گفتگوها (`AiChatsListView`):**
   - مرتب‌سازی نزولی بر اساس `updatedAt`، نمایش آواتار + نام + ۶۰ کاراکتر اول آخرین پیام، دکمه حذف گفتگو (با دیالوگ تأیید — **کاراکتر ذخیره‌شده حذف نشود!**)، و حالت خالی با دکمه رفتن به صفحه کشف.
8. **صفحه تنظیمات (`AiSettingsSheet` / `AiSettingsView`):**
   - سوییچ **ترجمه خودکار** (`translate_enabled`)
   - انتخابگر ۳گزینه‌ای **حالت زبان** (`خودکار AUTO` / `همیشه انگلیسی ALWAYS_EN` / `فقط فارسی ONLY_FA`)
   - سوییچ **نمایش متن اصلی به‌صورت پیش‌فرض** (`show_original_default`)
   - دکمه **ذخیره‌شده‌ها**
   - دکمه **خروجی همه گفتگوها** (`hushyar-all-chats.txt` از طریق `FileProvider` با `${BuildConfig.APPLICATION_ID}.fileprovider` و `Intent.ACTION_SEND`, MIME `text/plain`؛ و برای یک گفتگو `chat-<secretSceneId>.txt`)
   - دکمه **پاک کردن همه گفتگوها** (با دیالوگ تأیید؛ کاراکترها و ذخیره‌شده‌ها بمانند)
   - دکمه **ساخت حساب جدید** (جریان ثبت‌نام خودکار با **حفظ کامل تاریخچه چت‌ها و کاراکترها** و رفرش فید بعد از موفقیت)
   - دکمه **خروج از حساب هوش مصنوعی** (پاک کردن توکن و برگشت به `AiAuthView` با حفظ تاریخچه).

---

## 🧪 بخش ۷: ارتقای نسخه و تست‌های واحد (`HushyarAiV490Test.kt`)

1. در **`app/build.gradle.kts`**:
   - `versionCode = 490`
   - `versionName = "4.9.0"`
2. افزودن **`app/src/test/java/com/example/HushyarAiV490Test.kt`**:
   - تست تشخیص زبان آفلاین برای متن فارسی، انگلیسی، ژاپنی، روسی و متن خیلی کوتاه (بازگشت به `conversationLang`).
   - تست استخراج کد ۴ تا ۶ رقمی از موضوع و بدنه ایمیل تأیید (`\b(\d{4,6})\b`).
   - تست استخراج `secretSceneId` از لینک پالی‌باز (`https://www.polybuzz.ai/character/chat/damyan-moretti-Yh6Y3` -> `Yh6Y3`).
   - تست پارس NDJSON چندخطی و ناقص استریم `msgbystream` و تشخیص `errNo == 300000`.
   - تست تکراری‌زدایی فید بر اساس `secretSceneId` با حفظ کاراکترهای هم‌نام (`Sinon`).

---

## ✅ معیارهای پذیرش نهایی (Acceptance Criteria)

1. لمس بخش **«خانه»** از منوی کشویی یا تنظیمات، صفحه انتخابی ۲-گزینه‌ای (**«گفتگو با هوش مصنوعی»** و **«انیمه»**) را نمایش می‌دهد و بدون اشتراک **تیک قرمز** هر دو قفل هستند.
2. انتخاب **«انیمه»** دقیقاً وارد بخش فعلی انیمه می‌شود و کلیک روی کارت انیمه در چت همچنان مستقیم به جزئیات انیمه می‌رود.
3. انتخاب **«گفتگو با هوش مصنوعی»** تجربه کامل هوشیار را با **۰٪ ترافیک روی سرور کاردینال (`best-zone.ir`)** ارائه می‌دهد: احراز هویت ۳-روشی (از جمله ثبت‌نام خودکار ۳-دامنه‌ای)، کشف با چرخش ۴۶ کلیدواژه، جستجو با کش ۱۰ دقیقه‌ای، مدیریت سهمیه `searchLimit` بدون بستن چت، چت با استریم واقعی NDJSON و دکمه توقف/پاسخ دیگر/حذف جفتی/متن اصلی، ترجمه خودکار رفت‌وبرگشت با کش Room و fallback، خروجی `.txt` و حالت آفلاین کامل برای تاریخچه.
4. بیلد تمیز با `versionCode = 490` و `versionName = "4.9.0"` بدون افزودن هیچ dependency ناسازگار و بدون هیچ خطای کامپایل.
