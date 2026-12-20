# پرامپت کامل و جامع بازسازی اپلیکیشن اندروید «پیام‌رسان کاردینال (Cardinal Messenger v3.4.1)» همراه با مستندات کامل API، آپدیت‌های جدید و راهنمای دیزاین UI/UX

> **نحوه استفاده:** کل محتوای این فایل را به‌صورت کامل کپی کنید (یا خود فایل را مستقیم در پروژه اندروید به هوش مصنوعی مانند Cursor / Claude Code / Windsurf / Android Studio AI بدهید) تا کل اپلیکیشن اندروید را با طراحی مدرن، روان، بدون باگ و **۱۰۰٪ هماهنگ با آخرین نسخه بک‌اند Cardinal v3.4.1 (۸۲ اندپوینت REST API v1 + ربات رسمی `@support` + قفل VIP ایموجی و پیام‌های ستاره‌دار + تیک آبی پیام‌های ذخیره‌شده + اسکرول بی‌نهایت صفحه‌بندی‌شده + تمامی رفع باگ‌های امنیتی و همگام‌سازی)** بازسازی کند.

---

# بخش ۱: دستور اصلی (Master Prompt) برای هوش مصنوعی

شما یک معمار ارشد اپلیکیشن اندروید (Senior Android Engineer & UI/UX Designer) هستید. مأموریت شما **بازسازی کامل، استاندارد، کاربرپسند، پایدار و مدرن اپلیکیشن اندروید پیام‌رسان «کاردینال (Cardinal Messenger)»** برای اتصال به بک‌اند واقعی نسخه **v3.4.1** روی دامنه `https://best-zone.ir/messenger/` است.

### اهداف کلیدی بازسازی (نسخه v3.4.1)
1. **طراحی بصری در سطح تلگرام (Telegram / Material 3 Expressive) با هویت اختصاصی کاردینال**: کاملاً راست‌به‌چپ (**Persian RTL**)، فونت استاندارد **Vazirmatn** (وزن‌های Regular, Medium, SemiBold, Bold)، فاصله‌گذاری استاندارد، انیمیشن‌های نرم ۶۰fps، پشتیبانی بی‌نقص از **تم تاریک (Dark)** و **تم روشن (Light)**، **۹ والپیپر لوکس** و **۶ تم رنگی اختصاصی برای هر گفتگو**.
2. **وضوح ۱۰۰٪ تیک‌های وضعیت پیام (مهم‌ترین اولویت UI)**: تیک ارسال (`✓`)، تیک تحویل (`✓✓` خنثی) و **به‌ویژه تیک آبی دوتایی خوانده‌شدن (`✓✓` آبی)** باید روی **تمامی ۶ رنگ حباب چت** در **هر دو تم تاریک و روشن** و همچنین در **لیست گفتگوها (حتی ردیف انتخاب‌شده)** با کنتراست بسیار بالا، ابعاد واضح و بدون هیچ‌گونه هم‌پوشانی یا محوشدگی قابل تشخیص باشد (مشخصات دقیق در بخش ۲.۱).
3. **پشتیبانی کامل از تمامی ۸۲ اندپوینت REST API v1 + تمام قابلیت‌ها و آپدیت‌های جدید v3.4.1**:
   - **ربات رسمی پشتیبانی `@support` با تیک آبی رسمی (`is_support_bot == true`)**: چت کاملاً فقط‌خواندنی (Read-Only) با بنر آبی رسمی، غیرقابل بلاک و فوروارد، دریافت‌کننده خودکار اعلان‌های امنیتی ورود جدید (با نام دستگاه و IP)، خوش‌آمدگویی ثبت‌نام، تغییر رمز/شماره، محدودیت/مسدودیت حساب یا گروه/کانال، اخطارهای رسمی مدیریت و اطلاعیه‌های همگانی.
   - **تیک آبی رسمی و حلقه آبی پروفایل برای «پیام‌های ذخیره‌شده» (`type == "saved"`)**: نمایش دائمی تیک آبی رسمی و حلقه آبی دور آیکون پیام‌های ذخیره‌شده در لیست گفتگوها، هدر چت و پروفایل.
   - **انحصاری بودن «وضعیت ایموجی» (`status_emoji`) و «پیام‌های نشان‌شده (★)» (`starred_messages`) برای دارندگان تیک طلایی ویژه (VIP) یا تیک آبی رسمی**: اعمال دقیق هم سمت سرور (`403 VIP_OR_OFFICIAL_REQUIRED`) و هم سمت کلاینت اندروید با چیپ `VIP`، کارت قفل شیک و امکان پاک‌کردن ایموجی یا برداشتن ستاره قبلی پس از انقضای اشتراک.
   - **اسکرول بی‌نهایت رو به بالا (Infinite Scroll-Up Pagination) + خودترمیمی کش آفلاین Room**: بارگذاری خودکار دسته‌های قدیمی‌تر با `before_id` بدون کوچک‌ترین پرش اسکرول (Anchor Preservation)، بازیابی خودکار از خطای شبکه، پرش هوشمند به پیام‌های قدیمی (`jumpToMessage` با صفحه‌بندی خودکار تا پیدا شدن پیام) و پاک‌سازی آنی نوار پین هنگام حذف پیام سنجاق‌شده.
   - **نمایش آواتار فرستنده کنار پیام‌های گروه + حلقه‌های طلایی/آبی/دوگانه دور پروفایل**، پیام‌های زمان‌بندی‌شده، پوشه‌های سفارشی، تم رنگی هر چت، نظرسنجی عادی و آزمون (Quiz)، دیده‌شده توسط (`Seen By`)، تایمر حذف خودکار، علامت خوانده‌نشده دستی، بایگانی همگام‌شده، ارسال بی‌صدا، دستورات اسلش، مدیریت ۹ صفحه‌ای گروه/کانال، منشن‌های ۲ کاراکتری اختصاصی ادمین (`@ai`) و تشخیص دقیق لینک‌ها بدون چسبیدن علائم نگارشی.
4. **رعایت مطلق سیاست‌های سرور (Zero-Upload & Zero-Auto-Download)**: هیچ‌گونه آپلود فایل (`multipart/form-data`) وجود ندارد؛ عکس/ویدیو/فایل صرفاً با لینک مستقیم HTTPS ارسال و به‌صورت **پیش‌فرض تار (Blurred)** و **بدون دانلود خودکار** نمایش داده می‌شوند.

### پشته فنی الزامی (Recommended Tech Stack)
- **زبان و UI**: Kotlin + **Jetpack Compose** + **Material 3** (`CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)`)
- **معماری**: Clean Architecture + MVVM / MVI (`StateFlow` / `SharedFlow` + Coroutines)
- **تزریق وابستگی**: Hilt (Dagger-Hilt)
- **شبکه**: Retrofit2 + OkHttp3 + Kotlinx Serialization (یا Moshi/Gson) + `AuthInterceptor` اختصاصی
- **کش محلی و آفلاین**: **Room Database** (جدول‌های `chats`, `messages`, `folders`, `users`, `drafts`, `sync_meta`) برای باز شدن آنی چت‌ها بدون دانلود مجدد تاریخچه (Incremental Delta Sync) و پاک‌سازی کامل در Logout و خطای `401`
- **امنیت توکن**: `EncryptedSharedPreferences` (Jetpack Security)
- **تصویر و ویدیو**: **Coil 3** (با غیرفعال‌سازی لود خودکار مدیا و آواتار سنگین `>1MB`) + **AndroidX Media3 (ExoPlayer)** برای پخش استریم ویدیو از URL + `DownloadManager` برای دانلود به انتخاب کاربر
- **ناوبری**: Jetpack Navigation Compose (با Transitionهای نرم RTL)

---

# بخش ۲: راهنمای دقیق بازطراحی UI/UX (کاربرپسند، مدرن، خوانا و هماهنگ با v3.4.1)

## ۲.۱. رفع کامل مشکل وضوح تیک آبی دوتایی (`✓✓`) روی پیام‌ها (اولویت حیاتی!)

تیک‌های وضعیت پیام باید **دقیقاً طبق مشخصات زیر** پیاده‌سازی شوند تا روی تمام ۶ تم گفتگو و در هر دو تم تاریک و روشن برق بزنند:

### ۱) شکل هندسی VectorDrawable (بدون هم‌پوشانی دو تیک!)
هرگز از آیکون مربعی فشرده (`24x24` که دو تیک روی هم می‌افتند) استفاده نکنید! از نسبت عریض **`24dp × 15dp`** با `strokeWidth = 2.4f` و `strokeLineCap = Round` استفاده کنید:
- **تک‌تیک ارسال‌شده (`delivery_status == "sent"`)** — `viewportWidth=16, viewportHeight=16`, سایز رندر `14.dp × 13.dp`:
  - `M 2.6 8.6 L 6.4 12.4 L 13.8 4.2`
- **دوتیک تحویل‌شده / خوانده‌شده (`"delivered"` / `"read"`)** — `viewportWidth=24, viewportHeight=16`, سایز رندر **`20.dp × 13.dp`**:
  - تیک اول: `M 1.8 8.6 L 5.6 12.4 L 13.6 3.8`
  - تیک دوم (با فاصله شفاف و بدون تداخل): `M 9.8 9.2 L 12.8 12.4 L 21.4 3.8`

### ۲) قانون کنتراست تضمینی (Micro-Pill Badge) برای تیک آبی خوانده‌شده (`is_read == true`)
| حالت تیک | تم تاریک — داخل حباب ارسالی (`mine`) | تم روشن — داخل حباب ارسالی (`mine`) | داخل لیست چت‌ها (Home) |
|---|---|---|---|
| **در حال ارسال (Optimistic)** | آیکون ساعت کوچک `13.dp` رنگ `#FFFFFFB8` | `#475569` | `#94A3B8` |
| **ارسال‌شده (`sent` — `✓`)** | `#FFFFFFC7` (سفید خنثی، بدون پس‌زمینه) | `#475569` (خاکستری پررنگ، بدون پس‌زمینه) | `#94A3B8` (تاریک) / `#64748B` (روشن) |
| **تحویل‌شده (`delivered` — `✓✓`)** | `#FFFFFFD9` (سفید خنثی، بدون پس‌زمینه) | `#475569` (خاکستری پررنگ، بدون پس‌زمینه) | `#94A3B8` (تاریک) / `#64748B` (روشن) |
| **خوانده‌شده (`read` — `✓✓` آبی)** | رنگ تیک **`#5EE7FF`** داخل کپسول `RoundedCornerShape(50)` با پس‌زمینه **`#080F1E6B`**، حاشیه `0.8.dp` به رنگ `#5EE7FF5C` و پدینگ `horizontal=5.dp, vertical=1.5.dp` | رنگ تیک **`#0077E6`** داخل کپسول `RoundedCornerShape(50)` با پس‌زمینه **`#FFFFFFD1`**، حاشیه `0.8.dp` به رنگ `#0077E657` و پدینگ `horizontal=5.dp, vertical=1.5.dp` | تاریک: `#38BDF8` / روشن: `#0284C7` (در حالت انتخاب‌شده داخل کپسول `#080F1E5C` با رنگ `#67E8F9`) |

- وضعیت تحویل و خوانده‌شدن پیام ارسالی باید هم از `msg.delivery_status` و هم به‌صورت لحظه‌ای از `chat.max_peer_read_id` و `chat.max_peer_delivered_id` (و `read_receipts` / `delivery_receipts` در `/sync`) محاسبه شود:
  - اگر `msg.id <= chat.max_peer_read_id` ← `read` (`✓✓` آبی)
  - وگرنه اگر `msg.id <= chat.max_peer_delivered_id` ← `delivered` (`✓✓` خنثی)
  - وگرنه ← `sent` (`✓` تکی)
- در نوار متادیتای پایین حباب پیام (`Row` افقی)، ترتیب در چیدمان RTL: **[زمان پیام با `11.sp` Tabular Figures] + [`4.dp`] + [آیکون `⏳` در صورت `expires_at != null` / `🔕` در صورت `is_silent` / `★` در صورت `is_starred` / برچسب «ویرایش‌شده»] + [کپسول تیک وضعیت]**.
- لمس بخش تیک پیام در گروه، Bottom Sheet **«دیده‌شده توسط (Seen By)»** (`GET /messages/{id}/readers`) را باز کند.

---

## ۲.۲. سیستم رنگ، تم تاریک/روشن، ۶ تم اختصاصی چت و ۹ والپیپر

### تم پایه اپلیکیشن
- **تم تاریک (Dark — پیش‌فرض)**:
  - پس‌زمینه اصلی: `#0F172A` | سطح کارت/سایدبار: `#161F33` | حباب دریافتی (`theirs`): `#1E293B` | حباب ارسالی پیش‌فرض (`mine`): گرادیان `#6D28D9 → #4F46E5`
  - متن اصلی: `#F8FAFC` | متن ثانویه: `#94A3B8` | جداکننده: `#FFFFFF12`
- **تم روشن (Light)**:
  - پس‌زمینه اصلی: `#F8FAFC` | سطح کارت: `#FFFFFF` | حباب دریافتی (`theirs`): `#FFFFFF` (با سایه نرم `elevation=1.dp`) | حباب ارسالی پیش‌فرض (`mine`): گرادیان `#EDE9FE → #DDD6FE` با متن `#312E81`
  - متن اصلی: `#0F172A` | متن ثانویه: `#64748B`

### ۶ تم اختصاصی گفتگو (`chats.theme_color`) — حباب ارسالی + دُم حباب + دکمه ارسال
| نام تم (`theme_color`) | گرادیان حباب ارسالی (Dark) | گرادیان حباب ارسالی + رنگ متن (Light) | دکمه ارسال (Send FAB) |
|---|---|---|---|
| `default` (بنفش کاردینال) | `#7C3AED → #5B21B6` | `#EDE9FE → #DDD6FE` (متن `#312E81`) | `#7C3AED` |
| `ocean` (اقیانوسی) | `#0284C7 → #0369A1` | `#E0F2FE → #BAE6FD` (متن `#0C4A6E`) | `#0EA5E9` |
| `emerald` (زمردی) | `#059669 → #047857` | `#D1FAE5 → #A7F3D0` (متن `#064E3B`) | `#10B981` |
| `rose` (رز صورتی) | `#DB2777 → #BE185D` | `#FCE7F3 → #FBCFE8` (متن `#831843`) | `#EC4899` |
| `amber` (کهربایی) | `#D97706 → #B45309` | `#FEF3C7 → #FDE68A` (متن `#78350F`) | `#F59E0B` |
| `violet` (یاسی تیره) | `#7C3AED → #4C1D95` | `#F3E8FF → #E9D5FF` (متن `#4C1D95`) | `#8B5CF6` |

> **نکته طراحی مهم**: دُم حباب ارسالی (`tail`) باید دقیقاً رنگ پایه انتهایی همان تم را بگیرد (هم در تم تاریک و هم در تم روشن) تا هیچ ناهماهنگی رنگی بین دُم و بدنه حباب نباشد.

### ۹ والپیپر پس‌زمینه چت (قابل انتخاب در تنظیمات ظاهر)
`default`, `doodle`, `ocean`, `sunset`, `midnight`, `emerald`, `aurora`, **`nebula` (سحابی کهکشانی)**، **`sakura` (شکوفه گیلاس)** — پیاده‌سازی سبک با Canvas/Brush.

---

## ۲.۳. الزامات اختصاصی آپدیت‌های جدید v3.4.1 (حیاتی — حتماً عیناً اجرا شود!)

### الف) ربات رسمی پشتیبانی کاردینال (`@support`) — تیک آبی رسمی و حالت Read-Only
سرور کاردینال به‌طور خودکار ربات رسمی سیستم با نام **«پشتیبانی رسمی کاردینال»**، آیدی **`@support`**، `is_verified_blue = true` و `is_support_bot = true` را دارد که پیام‌های امنیتی ورود جدید، خوش‌آمدگویی، تغییر رمز/شماره، محدودیت‌ها، مسدودسازی حساب/گروه/کانال، اخطارهای ادمین و اطلاعیه‌های رسمی را به کاربر ارسال می‌کند.

قوانین دقیق UI/UX در اپلیکیشن اندروید برای `@support`:
1. **تشخیص ربات**:
   ```kotlin
   fun Chat.isSupportBotChat(): Boolean =
       isSupportBot || (type == "private" && peer != null &&
           (peer.isSupportBot || peer.username.equals("support", ignoreCase = true)))
   ```
2. **در لیست چت‌ها (`HomeScreen`) و هدر چت (`ChatScreen`)**:
   - نمایش **تیک آبی رسمی (`✓` آبی)** + **حلقه آبی دور آواتار (`avatar-ring-blue`)** + یک برچسب ظریف آبی **`ربات رسمی`** (`#0EA5E92E` پس‌زمینه، `#38BDF8` متن، حاشیه `#38BDF861`).
   - زیرعنوان در هدر چت: **`ربات رسمی اطلاعیه‌های امنیتی و مدیریت • @support`** (با رنگ وضعیت آنلاین/آبی).
3. **حالت کاملاً فقط‌خواندنی (Read-Only Composer)**:
   - در چت با `@support`، کادر تایپ و ارسال پیام (`Composer`) کاملاً مخفی شود و به‌جای آن یک **بنر آبی رسمی** در پایین صفحه نمایش داده شود:
     > `🛡️ ربات رسمی پشتیبانی کاردینال (@support) — فقط برای دریافت اعلان‌های امنیتی و اخطارهای رسمی مدیریت (فقط خواندنی).`
   - گزینه «پاسخ (Reply)» روی پیام‌های `@support` مخفی باشد.
   - چت `@support` در **پنجره انتخاب مقصد فوروارد** نمایش داده **نشود**.
4. **صفحه پروفایل `@support`**:
   - دکمه‌های «مسدود کردن کاربر»، «افزودن به مخاطبین»، «گزارش تخلف» و «حذف گفت‌وگو» نمایش داده **نشوند**؛ به‌جای آن کارت توضیح رسمی نمایش داده شود (سرور نیز درخواست بلاک را با `403 SUPPORT_BOT_PROTECTED` و ارسال/فوروارد/نظرسنجی را با `403 SUPPORT_BOT_READ_ONLY` رد می‌کند).

### ب) تیک آبی رسمی برای «پیام‌های ذخیره‌شده» (`type == "saved"`)
- سرور در `GET /chats` برای چت `type == "saved"` همیشه `is_verified_blue: true` برمی‌گرداند (کلاینت نیز در رندر چت `saved` همیشه تیک آبی را به‌عنوان پیش‌فرض تضمین کند).
- در لیست گفتگوها، هدر چت و پروفایل «پیام‌های ذخیره‌شده»:
  - نمایش **تیک آبی رسمی (`✓` آبی)** با برچسب دسترسی‌پذیری *«پیام‌های ذخیره‌شده رسمی کاردینال»*.
  - نمایش **حلقه آبی رسمی (`avatar-ring-blue`)** دور آیکون دایره‌ای پیام‌های ذخیره‌شده.
  - زیرعنوان در هدر چت: **`فضای ذخیره شخصی شما • تأییدشده`**.

### ج) محدودسازی «وضعیت ایموجی» و «پیام‌های نشان‌شده (★)» به دارندگان تیک طلایی VIP یا تیک آبی رسمی
قانون دسترسی یکپارچه (هم سمت سرور و هم سمت کلاینت):
```kotlin
fun User.hasVipOrOfficialBadge(): Boolean =
    isVerifiedBlue || isYellowBadgeActive(yellowBadgeExpiresAt, isPremiumYellow)
```
1. **در منوی کشویی (Drawer) و تنظیمات**:
   - اگر `!currentUser.hasVipOrOfficialBadge()` باشد، کنار گزینه‌های **«✨ وضعیت ایموجی»** و **«★ پیام‌های نشان‌شده»** یک چیپ طلایی-آبی کوچک **`VIP`** نمایش دهید.
2. **مودال / Bottom Sheet «وضعیت ایموجی»**:
   - اگر کاربر فاقد تیک طلایی فعال یا تیک آبی رسمی باشد:
     - در بالای Bottom Sheet یک بنر راهنمای طلایی-آبی نمایش دهید: *«🔒 ویژه دارندگان تیک طلایی (VIP) یا تیک آبی رسمی — برای تنظیم ایموجی وضعیت کنار نام خود نیاز به اشتراک تیک طلایی یا نشان تأیید آبی رسمی دارید.»*
     - شبکه ایموجی‌ها کم‌رنگ/قفل (`alpha = 0.45f`) باشد و لمس هر ایموجی پیام راهنما (Snackbar/Toast) نمایش دهد.
     - اگر کاربر قبلاً ایموجی داشته و اشتراکش منقضی شده، دکمه **«پاک کردن وضعیت»** (`emoji: null`) همچنان فعال باشد.
   - در کل برنامه (`Home`, `ChatHeader`, `GroupMessages`, `Readers`, `PollVoters`) نیز ایموجی وضعیت فقط برای کاربرانی نمایش داده شود که `hasVipOrOfficialBadge()` آن‌ها `true` است.
3. **صفحه «پیام‌های نشان‌شده (★)» و دکمه ستاره روی پیام**:
   - اگر `!currentUser.hasVipOrOfficialBadge()` باشد:
     - باز کردن صفحه «پیام‌های نشان‌شده» به‌جای لیست خالی، یک **کارت قفل شیک (`VipGateCard`)** با آیکون ستاره طلایی و توضیح کامل نمایش دهد.
     - لمس دکمه `★` روی یک پیام برای نشان‌کردن، بدون ارسال درخواست اضافه، Snackbar واضح *«★ امکان نشان‌کردن پیام‌ها فقط برای دارندگان تیک طلایی ویژه (VIP) یا تیک آبی رسمی فعال است.»* نشان دهد (اما اگر پیامی از قبل `is_starred == true` باشد، برداشتن ستاره با `starred: false` همچنان مجاز است).
   - خطای سرور `403 VIP_OR_OFFICIAL_REQUIRED` نیز همیشه به‌صورت شفاف نمایش داده شود.

### د) اسکرول بی‌نهایت رو به بالا (Infinite Scroll-Up Pagination) + خودترمیمی کش Room
1. **صفحه‌بندی بی‌نقص تاریخچه (`GET /chats/{id}/messages`)**:
   - بار اول ۴۰ پیام آخر بارگذاری می‌شود و وضعیت `hasMore`، `oldestId` و `isLoadingOlder` در ViewModel نگهداری می‌گردد.
   - با اسکرول به نزدیکی ابتدای لیست (`firstVisibleItemIndex <= 4` در `reverseLayout = true` یا نزدیک بالا در لیست عادی)، درخواست بعدی با `?limit=40&before_id=<oldestId>` ارسال و پیام‌های قدیمی‌تر بدون **کوچک‌ترین پرش موقعیت اسکرول** به لیست اضافه شوند (حفظ دقیق `firstVisibleItemIndex` و `firstVisibleItemScrollOffset`).
   - در صورت خطای شبکه هنگام لود قدیمی‌تر، دکمه/بنر «تلاش مجدد برای بارگذاری پیام‌های قدیمی‌تر» نمایش داده شود و `isLoadingOlder` هرگز قفل نشود.
   - وقتی `has_more == false` شد، بارگذاری قدیمی‌تر به‌طور کامل متوقف شود.
2. **پرش هوشمند به پیام (`jumpToMessage(targetMsgId)`)** (از روی ریپلای، نوار پین، جستجو یا پیام‌های ستاره‌دار):
   - اگر `targetMsgId` در لیست فعلی موجود بود، مستقیم به آن اسکرول و با انیمیشن هایلایت ۲ ثانیه‌ای برجسته شود.
   - اگر موجود نبود و `hasMore == true` بود، به‌صورت خودکار دسته‌های قبلی را با `before_id` بارگذاری کند (حداکثر تا ۶ صفحه) تا پیام پیدا شود و سپس به آن اسکرول و هایلایت شود.
3. **به‌روزرسانی آنی نوار پین (`Pinned Bar`) هنگام حذف پیام**:
   - با هر حذف تکی (`DELETE /messages/{id}`), حذف دسته‌جمعی (`bulk-delete`), پاک‌کردن تاریخچه (`clear-history`) یا دریافت `deleted_messages` از `/sync`، اگر `chat.pinned_message.id` در میان پیام‌های حذف‌شده بود، **بلافاصله** `chat.pinned_message = null` در Room و UI اعمال و نوار پین مخفی شود.

### هـ) گروه‌بندی، آواتار فرستنده در گروه‌ها، لینک‌ها و منشن‌ها
1. **آواتار فرستنده کنار پیام‌های گروه + حلقه‌های پروفایل**:
   - در تمام گروه‌ها کنار آخرین پیام هر سری از پیام‌های هر عضو، عکس پروفایل دایره‌ای فرستنده (`36.dp`) نمایش داده شود (هم برای پیام‌های دریافتی و هم ارسالی، با Spacer هم‌عرض در پیام‌های میانی سری) و با لمس آواتار یا نام فرستنده، صفحه پروفایل/چت خصوصی او باز شود.
   - **حلقه دور آواتار پروفایل (در پیام‌های گروه، لیست چت، هدر، اعضا، رأی‌دهندگان و خوانندگان)**:
     - فقط تیک طلایی فعال (`is_premium_yellow`) ← **حلقه طلایی درخشان (`#FEF08A → #F5C451 → #D97706`)** + حاشیه طلایی لوکس دور حباب پیام.
     - فقط تیک آبی رسمی (`is_verified_blue` شامل «پیام‌های ذخیره‌شده» و `@support`) ← **حلقه آبی درخشان (`#7DD3FC → #2AABEE → #0284C7`)** + حاشیه آبی دور حباب پیام.
     - هر دو تیک هم‌زمان ← **حلقه دوگانه طلایی-آبی (Conic Gradient: `#FDE047 → #F59E0B → #2AABEE → #38BDF8`)** + حاشیه دوگانه دور حباب پیام.
2. **تشخیص دقیق لینک‌ها و منشن‌های ۲ کاراکتری (`@ai`, `@vip`)**:
   - لینک‌های `http://` و `https://` هنگام رندر **علائم نگارشی پایانی** (`. , ! ? ; : ، ؛ ؟ ) ] } > " '`) را جدا کنند، ولی پرانتزهای متوازن داخل آدرس (مثل `https://en.wikipedia.org/wiki/Foo_(bar)`) را حفظ نمایند!
   - الگوی `@mention` باید **آیدی‌های ۲ تا ۳۲ کاراکتر** (`@[a-zA-Z][a-zA-Z0-9_]{1,31}`) را پشتیبانی کند تا آیدی‌های اختصاصی کوتاه مدیریت مثل `@ai` و `@vip` نیز کلیک‌پذیر بوده و از طریق `GET /resolve?username=...` باز شوند.
3. **پاک‌سازی کامل نشست در Logout و خطای `401`**:
   - در خروج دستی یا دریافت `401 UNAUTHORIZED` از سرور، **تمامی جدول‌های Room**، پیش‌نویس‌های محلی (`drafts`)، کش پیام‌ها، توکن رمزنگاری‌شده و استیت تمام ViewModelها یکجا پاک شوند تا هیچ اثری از حساب قبلی باقی نماند.

---

## ۲.۴. سایر جزئیات کلیدی UI/UX
- **نوار پوشه‌های چت (`LazyRow`)**: ۵ تب پیش‌فرض (`همه`, `خصوصی`, `گروه‌ها`, `کانال‌ها`, `خوانده‌نشده`) + پوشه‌های سفارشی کاربر (`custom_folders`) + چیپ **`+ پوشه`**. شمارنده خوانده‌نشده چت‌های بایگانی‌شده (`is_archived == true`) را نشمارد.
- **بنر گفتگوهای بایگانی‌شده**: فقط هنگام وجود حداقل ۱ چت بایگانی‌شده در بالای لیست نمایش داده شود؛ سنجاق کردن چت بایگانی‌شده آن را خودکار از بایگانی خارج کند.
- **پین‌ها و پیش‌نویس محلی**: حداکثر ۵ چت سنجاق‌شده؛ متن تایپ‌شده ارسال‌نشده در Room ذخیره و با پیشوند قرمز `پیش‌نویس:` در لیست گفتگوها نمایش داده شود.
- **پیام‌های تماماً ایموجی (۱ تا ۳ ایموجی — Jumbo Emoji)**: بدون حباب با سایز `44.sp`.
- **فرمت‌دهی متن غنی**: `**بولد**`, `*ایتالیک*`, `__زیرخط__`, `~~خط‌خورده~~`, `` `کد` ``, ```` ```بلوک کد``` ````, `> نقل‌قول`, `||اسپویلر با بازشدن لمسی||`, `#هشتگ` (جستجو داخل چت), `@منشن` (۲ تا ۳۲ کاراکتر).
- **پیش‌نمایش دقیق `reply_to`**: `📊 سوال نظرسنجی`، `🖼 تصویر`، `🎬 ویدیو`، `📎 نام فایل`، `👤 نام مخاطب`، یا `پیام حذف‌شده`.
- **دستورات سریع اسلش در کادر تایپ**: `/shrug` (`¯\_(ツ)_/¯`), `/time`, `/date`, `/flip` (شیر/خط), `/roll` (تاس ۱ تا ۶).
- **سیاست سخت‌گیرانه مدیا و آواتار**: صفر دانلود خودکار؛ تمام `image_link` / `video_link` / `file_link` به‌صورت تار/قفل‌شده همراه با حجم (`media.size_bytes`) و دکمه‌های «نمایش/پخش»، «تمام‌صفحه» و «دانلود». آواتار سنگین (`avatar_is_heavy == true` یا `>1MB`) خودکار دانلود نشود.
- **محافظت از محتوا (`protect_content == true`)**: اعمال `WindowManager.LayoutParams.FLAG_SECURE` و مخفی‌کردن کپی، فوروارد، دانلود و خروجی چت.
- **گروه/کانال مسدودشده (`chat.is_banned == true`)**: مخفی کردن Composer و نمایش بنر قرمز مسدودیت همراه با `chat.ban_reason`.

---

# بخش ۳: قرارداد فنی اتصال به سرور کاردینال (v3.4.1)

## ۳.۱. نشانی پایه و مسیریابی مقاوم روی هاست اشتراکی (cPanel)
- **آدرس پایه اصلی (پیشنهادی)**: `https://best-zone.ir/messenger/api/v1/`
- **آدرس جایگزین تضمینی (در صورت محدودیت `mod_rewrite`)**: `https://best-zone.ir/messenger/index.php?api=/...`
- **پشتیبانی از Method Override**: در صورت مسدود بودن `PUT`/`PATCH`/`DELETE` در شبکه، ارسال با `POST` همراه با هدر `X-HTTP-Method-Override: PUT|PATCH|DELETE` یا پارامتر کوئری `&_method=PUT|PATCH|DELETE`.

## ۳.۲. هدرهای الزامی در تمام درخواست‌ها (`AuthInterceptor`)
```http
Accept: application/json
Content-Type: application/json; charset=UTF-8
Authorization: Bearer <TOKEN>
X-Auth-Token: <TOKEN>
X-Platform: android
X-Device-Name: <Build.MANUFACTURER + " " + Build.MODEL>
```
*(ارسال هم‌زمان `Authorization` و `X-Auth-Token` برای سازگاری ۱۰۰٪ با Apache/CGI الزامی است؛ `X-Device-Name` در پیام امنیتی ورود ربات `@support` به کاربر نمایش داده می‌شود!)*

## ۳.۳. قالب یکپارچه پاسخ‌ها و لیست کامل کدهای خطا
- **موفق (`2xx`)**: `{ "ok": true, "message": "...", "data": { ... }, "server_time": "ISO-8601" }`
- **خطا (`4xx`/`5xx`)**: `{ "ok": false, "error_code": "...", "message": "پیام فارسی برای نمایش به کاربر", "errors": { ... }, "server_time": "ISO-8601" }`
- **کدهای خطای کلیدی برای مدیریت دقیق در UI**:
  - `401 UNAUTHORIZED` ← پاک‌سازی کامل Room، پیش‌نویس‌ها و توکن + انتقال به صفحه ورود
  - `403 VIP_OR_OFFICIAL_REQUIRED` ← نمایش پیام/کارت ارتقا به تیک طلایی VIP یا تیک آبی رسمی (مخصوص وضعیت ایموجی و پیام‌های ستاره‌دار)
  - `403 SUPPORT_BOT_READ_ONLY` ← قفل بودن ارسال/فوروارد/نظرسنجی در چت `@support`
  - `403 SUPPORT_BOT_PROTECTED` ← ممنوعیت مسدودکردن `@support`
  - `403 CHAT_BANNED` ← گروه/کانال توسط مدیریت کاردینال مسدود شده است (نمایش بنر قرمز با دلیل)
  - `403 USER_BANNED` / `403 USER_RESTRICTED` / `403 GLOBAL_LOCKDOWN` ← نمایش پیام دقیق سرور با زمان انقضا
  - `403 REGISTRATION_LIMIT_REACHED` ← تکمیل ظرفیت ثبت‌نام (غیرفعال کردن فرم ثبت‌نام)
  - `403 USER_BLOCKED` / `403 MANDATORY_CHAT` / `403 BANNED_FROM_CHAT` / `403 INVITE_PRIVACY_BLOCKED` / `403 MEMBER_ADD_LIMIT_200` / `403 OWNED_LIMIT_REACHED`
  - `409 DUPLICATE_REPORT` ← گزارش تکراری در انتظار بررسی برای همین هدف
  - `415 UPLOAD_DISABLED` ← ممنوعیت آپلود مستقیم فایل (فقط لینک)
  - `422 VALIDATION_ERROR` (مثل آیدی زیر ۶ کاراکتر یا آیدی رزرو `@support` یا رمز بیشتر از ۲۵۶ بایت) / `422 FORBIDDEN_WORD` / `422 INVALID_MEDIA_URL`
  - `429 RATE_LIMITED` ← نمایش زمان انتظار به کاربر

## ۳.۴. قواعد حیاتی منطق برنامه (Business Rules)
1. **ظرفیت ثبت‌نام (`GET /auth/registration-status`)**: سرور کلیدهای استاندارد `{ enabled, allowed, is_full, quota, used, remaining, message }` را برمی‌گرداند؛ اگر `enabled && (!allowed || is_full || remaining <= 0)` بود، دکمه ثبت‌نام را غیرفعال کرده و `message` را با استایل هشدار نمایش دهید.
2. **ضدتکرار ارسال پیام (`client_msg_id`)**: ارسال UUID یکتا برای هر پیام جدید جهت جلوگیری از ارسال تکراری در قطع‌ووصل شبکه (`deduplicated: true`).
3. **قانون ویرایش پیام**: فقط فرستنده اصلی (`is_mine == true`) می‌تواند پیام غیرنظرسنجی را ویرایش کند.
4. **حذف دائمی واقعی (Hard Delete)**: پیام‌های موجود در `deleted_messages` (در `/sync`) یا `deleted_message_ids` کاملاً از Room و UI حذف شوند و اگر پیام سنجاق‌شده بودند، نوار پین نیز بلافاصله پاک شود.
5. **بازگشت خودکار چت خصوصی حذف‌شده (PV Re-Attach)**: اگر پیام جدیدی از `/sync` با `chat_id` ناشناس دریافت شد (مثلاً کاربر قبلاً پیوی را پاک کرده یا `@support` برای اولین‌بار پیام امنیتی فرستاده است)، کلاینت فوراً `GET /chats` را صدا بزند تا چت جدید در لیست گفتگوها ظاهر شود!
6. **ثبت یک‌باره بازدید تبلیغ**: برای هر تبلیغ فعال در هر نشست فقط یک‌بار `POST /ads/{id}/view` و در زمان کلیک `POST /ads/{id}/click` فراخوانی شود.
7. **سنجاق شخصی در پیوی**: در چت خصوصی و Saved Messages دیالوگ تأیید با چک‌باکس اختیاری «سنجاق برای هر دو طرف» (`pin_for_both: false` پیش‌فرض).
8. **حریم خصوصی سمت سرور**: فیلدهای مخفی‌شده براساس ۶ تنظیم حریم خصوصی (`last_seen_hidden: true`، نبود شماره یا آواتار) با ظرافت نمایش داده شوند.

---

# بخش ۴: نقشه کامل صفحات و ماژول‌های اپلیکیشن اندروید (۱۸ صفحه و Bottom Sheet)

1. **Splash & Health Gate**: بررسی توکن ذخیره‌شده + چک اختیاری `GET /health` + لود فوری کش Room.
2. **صفحه ورود و ثبت‌نام (`AuthScreen`)**:
   - ورود فقط با شماره موبایل + رمز عبور (حداکثر ۲۵۶ کاراکتر، بدون OTP).
   - بررسی ظرفیت ثبت‌نام از `GET /auth/registration-status` و نمایش بنر وضعیت.
3. **صفحه اصلی گفتگوها (`HomeScreen`)**:
   - هدر با منوی کشویی (Drawer)، آیکون وضعیت ایموجی (با چیپ `VIP` برای کاربران عادی) و جست‌وجوی سراسری.
   - بنر تبلیغاتی زنده (`active_ads`).
   - نوار تب‌های پوشه (۵ تب پایه + پوشه‌های سفارشی + `+ پوشه`).
   - بنر گفتگوهای بایگانی‌شده + نمای بایگانی.
   - لیست چت‌ها: **پیام‌های ذخیره‌شده با تیک آبی رسمی و حلقه آبی**، **ربات `@support` با تیک آبی رسمی و برچسب `ربات رسمی`**، پین‌ها، «پیش‌نویس»، تایپینگ زنده، **تیک واضح وضعیت آخرین پیام ارسالی**، ایموجی وضعیت طرف مقابل (فقط VIP/رسمی)، شمارنده خوانده‌نشده و نقطه آبی خوانده‌نشده دستی.
   - منوی لمس طولانی روی چت: سنجاق، بایگانی، خوانده‌نشده دستی، بی‌صدا، پاک‌کردن تاریخچه، حذف/خروج.
   - FAB: چت خصوصی جدید، گروه جدید، کانال جدید، افزودن مخاطب.
4. **صفحه گفتگو (`ChatScreen`)**:
   - هدر غنی با تیک آبی/طلایی، برچسب `ربات رسمی` (برای `@support`)، ایموجی وضعیت، زیرعنوان آنلاین/تایپینگ، چیپ حذف خودکار (`⏳`)، چیپ پیام‌های زمان‌بندی‌شده (`📅 N`)، جستجوی داخل چت و منوی سه‌نقطه.
   - نوار پیام سنجاق‌شده زنده با پاک‌سازی آنی هنگام حذف پیام.
   - لیست پیام‌ها با **اسکرول بی‌نهایت رو به بالا (`before_id`) بدون پرش**، خودترمیمی کش و `jumpToMessage`، Sticky Date Pill، آواتار فرستنده در گروه‌ها با حلقه‌های طلایی/آبی/دوگانه، حباب‌های ۶-تمه + تیک آبی فوق‌واضح، کارت نظرسنجی و آزمون (Quiz)، کارت مدیا/فایل تار بدون دانلود خودکار، پیام شیشه‌ای عضویت (`glass_join`)، واکنش‌ها، انتخاب چندتایی برای `bulk-delete` یا فوروارد.
   - کادر ارسال هوشمند (یا بنر آبی Read-Only برای `@support` / بنر قرمز برای چت مسدودشده / نوار عضویت کانال) با پیوست لینک، ساخت نظرسنجی/آزمون، زمان‌بندی ارسال، ارسال بی‌صدا، فرمت‌دهی، `@mention` و دستورات اسلش.
5. **صف پیام‌های زمان‌بندی‌شده (`ScheduledMessagesSheet`)**: مشاهده صف + «ارسال همین الان» + «حذف».
6. **جست‌وجوی سراسری و کاوش (`GlobalSearch & DiscoverScreen`)**: تب‌های کاربران، گروه‌های عمومی، کانال‌های عمومی + پشتیبانی از `@handle` ۲ تا ۳۲ کاراکتر با `GET /resolve`.
7. **دفترچه مخاطبین واقعی (`ContactsScreen`)**: افزودن با شماره/آیدی و نام دلخواه، حذف، شروع چت.
8. **پیام‌های نشان‌شده (`StarredMessagesScreen`)**: قفل شیک `VIP` برای کاربران فاقد تیک طلایی/آبی؛ برای کاربران مجاز فهرست کامل پیام‌های نشان‌شده همراه با `jumpToMessage`.
9. **صفحه پروفایل کاربر / `@support` / گالری مدیای مشترک (`UserProfile & SharedMediaScreen`)**: نمایش اطلاعات با رعایت حریم خصوصی، تغییر نام مخاطب، مسدود/رفع مسدودیت (مخفی برای `@support`), تب‌های تصویر/ویدیو/فایل.
10. **مجموعه ۹ صفحه مدیریت پیشرفته گروه و کانال (`GroupChannelAdminSuite`)**:
    1. پروفایل گروه/کانال + دسترسی سریع مدیریت
    2. ویرایش مشخصات (`title`, `username`, `description`, `avatar_url`, `history_visible`, `allow_glass_messages`, `sign_messages`, `protect_content`)
    3. مدیریت لینک دعوت خصوصی (نمایش، کپی، ابطال و ساخت لینک جدید با `POST /chats/{id}/invite-link` و عضویت با `POST /chats/invite/{code}`)
    4. مجوزهای پیش‌فرض اعضا (`member_permissions`) + حالت آهسته (`slow_mode_seconds`)
    5. تنظیمات واکنش‌ها (`reactions_mode`: `all|some|none` + ۱۶ ایموجی)
    6. لیست اعضا + افزودن عضو (سقف ۲۰۰ نفر و حریم خصوصی دعوت) + حذف عضو
    7. مدیریت ادمین‌ها: ۱۱ دسترسی گرانولار (با رعایت سلسله‌مراتب `promoted_by`) + لقب سفارشی ادمین (`custom_title`)
    8. انتقال مالکیت (`transfer-owner`) — مخصوص مالک
    9. لیست کاربران مسدودشده (`bans`) + مسدودسازی با دلیل و رفع مسدودیت
11. **بخش تنظیمات جامع (`SettingsSuite`)**:
    - ویرایش پروفایل + انتخابگر **وضعیت ایموجی** (با گیت VIP/رسمی)
    - **حریم خصوصی و امنیت**: ۶ سطح حریم خصوصی، لیست مسدودشده‌ها، تغییر شماره موبایل، تغییر رمز عبور (که اعلان امنیتی `@support` نیز می‌فرستد)، مدیریت نشست‌های فعال، حذف دائمی حساب با تأیید رمز عبور
    - **ظاهر**: تم تاریک/روشن، ۹ والپیپر (شامل `nebula` و `sakura`), سایز فونت پیام‌ها
    - راهنمای دستورات سریع اسلش و نکات کاربری

---

# بخش ۵: مرجع کامل و دقیق تمام ۸۲ اندپوینت REST API v1 (نسخه v3.4.1)

> تمام مسیرها نسبت به پایه `https://best-zone.ir/messenger/api/v1` نوشته شده‌اند. تمامی اندپوینت‌ها بجز `/health`، `/auth/registration-status`، `/auth/register` و `/auth/login` نیازمند توکن احراز هویت هستند.

## ۱. سیستم و همگام‌سازی لحظه‌ای (۲ اندپوینت)
| # | متد | مسیر | پارامترها / بدنه و کلیدهای مهم پاسخ |
|---|---|---|---|
| 1 | `GET` | `/health` | عمومی. وضعیت DB، نسخه، `schema_version` و آبجکت `media_policy` (`link_only`, `blur_by_default`, `zero_auto_download`, `avatar_heavy_threshold_bytes: 1048576`). |
| 2 | `GET` | `/sync` | Query: `?since_message_id=&active_chat_id=&since_edited_at=`. فراخوانی هر ۲.۵ تا ۳.۵ ثانیه در پیش‌زمینه. پاسخ شامل: `new_messages` (شامل پیام‌های فوری `@support` و پیام‌های زمان‌بندی‌شده سررسیدشده), `updated_messages`, `deleted_messages` (`[{id, chat_id}]`), `active_chat_reactions`, `active_chat_views`, `active_chat_polls`, `active_chat_pinned_message`, `active_chat_sender_badges`, `read_receipts`, `delivery_receipts`, `typing`, `unread_counts`, `online_users` (با `status_emoji` فیلترشده برای VIP/رسمی), `group_online_counts`, `me_badges` (شامل `is_verified_blue`, `is_premium_yellow`, `status_emoji`), `chat_badges`, `active_ads`, `chat_auto_delete`, `chat_themes`, `manual_unread_chats`, `server_time`. |

## ۲. احراز هویت و نشست‌ها (۶ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 3 | `GET` | `/auth/registration-status` | عمومی. `{ enabled, allowed, is_full, quota, used, remaining, message }`. |
| 4 | `POST` | `/auth/register` | `{ phone, password, full_name, username?, platform: "android", device_name }` ← برمی‌گرداند `{ token, user }` (و به‌طور خودکار پیام خوش‌آمدگویی از `@support` ارسال می‌کند). |
| 5 | `POST` | `/auth/login` | `{ phone, password, platform: "android", device_name }` ← برمی‌گرداند `{ token, user }` (و به‌طور خودکار پیام امنیتی ورود با نام دستگاه و IP از `@support` ارسال می‌کند). |
| 6 | `POST` | `/auth/logout` | ابطال توکن فعلی. |
| 7 | `GET` | `/auth/sessions` | لیست تمام نشست‌های فعال (وب/اندروید) با `is_current`. |
| 8 | `DELETE` | `/auth/sessions/{id\|others}` | لغو یک نشست مشخص یا همه نشست‌های دیگر (`others`). |

## ۳. کاربران، پروفایل، مخاطبین و مسدودسازی (۱۶ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 9 | `GET` | `/users/me` | پروفایل کاربر فعلی + `is_verified_blue`, `is_premium_yellow`, `is_support_bot`, `yellow_badge_expires_at`, `status_emoji`, `owned_groups_channels_count`, `max_owned_groups_channels` (`20`), `inactive_delete_days`. |
| 10 | `PUT` | `/users/me` | ویرایش `full_name`, `username` (حداقل ۶ کاراکتر؛ `support` رزرو سیستم است), `bio`, `avatar_url`, `birth_date` و ۶ کلید حریم خصوصی (`phone_privacy`, `last_seen_privacy`, `avatar_privacy`, `birthday_privacy`, `forward_privacy`, `group_invite_privacy` ∈ `everybody\|contacts\|nobody`). |
| 11 | `PUT` | `/users/me/emoji-status` | `{ emoji: "👑" \| null, duration_minutes?: 60\|1440\|10080\|null }`. **تنظیم ایموجی غیرخالی نیازمند تیک طلایی VIP یا تیک آبی رسمی است (`403 VIP_OR_OFFICIAL_REQUIRED`)**؛ ارسال `null` برای پاک‌کردن همیشه مجاز است. |
| 12 | `PUT` | `/users/me/password` | `{ current_password, new_password, revoke_other_sessions?: bool }` (همراه با اعلان خودکار `@support`). |
| 13 | `PUT` | `/users/me/phone` | `{ current_password, new_phone }` (همراه با اعلان خودکار `@support`). |
| 14 | `DELETE` | `/users/me` | حذف دائمی حساب کاربری با `{ password }`. |
| 15 | `POST` | `/users/me/delete` | معادل POST برای حذف دائمی حساب روی هاست اشتراکی (`{ password }`). |
| 16 | `GET` | `/users/contacts` | Query: `?q=&limit=50`. لیست مخاطبین شخصی کاربر (`user_contacts`). |
| 17 | `POST` | `/users/contacts` | افزودن مخاطب به دفترچه شخصی: `{ phone? \| username? \| user_id?, custom_name? }`. |
| 18 | `DELETE` | `/users/contacts/{id}` | حذف مخاطب از دفترچه شخصی. |
| 19 | `GET` | `/users/search` | Query: `?q=&limit=20`. جستجوی کاربران با موبایل، `@username` یا نام (با رعایت کامل حریم خصوصی شماره). |
| 20 | `GET` | `/users/blocked` | لیست کاربران مسدودشده. |
| 21 | `POST` | `/users/{id}/block` | مسدود کردن کاربر (**برای `@support` خطای `403 SUPPORT_BOT_PROTECTED`**). |
| 22 | `DELETE` | `/users/{id}/block` | رفع مسدودیت کاربر. |
| 23 | `GET` | `/users/{id}` | جزئیات پروفایل کاربر (با ماسک حریم خصوصی سمت سرور + `is_contact`, `is_blocked_by_me`, `has_blocked_me`, `is_support_bot`). |
| 24 | `POST` | `/users/heartbeat` | به‌روزرسانی وضعیت آنلاین (`last_seen_at`). |

## ۴. گفتگوها، گروه‌ها، کانال‌ها، عضویت و تنظیمات چت (۳۰ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 25 | `GET` | `/chats` | فهرست چت‌ها شامل: `type` (`private\|group\|channel\|saved`), **`is_support_bot`**, **`is_verified_blue`** (برای `saved` و `@support` همیشه `true`), `is_premium_yellow`, `is_banned`, `ban_reason`, `unread_count`, `is_pinned`, `is_archived`, `is_muted`, `is_marked_unread`, `is_mandatory`, `auto_delete_seconds`, `theme_color`, `scheduled_count`, `pinned_message`, `last_message`, `peer`, `my_permissions`, `can_post` (برای `@support` برابر `false`), `protect_content`, `max_peer_read_id`, `max_peer_delivered_id`. |
| 26 | `POST` | `/chats/private` | `{ peer_user_id? \| phone? \| username? }` ← شروع یا بازیابی چت خصوصی (حتی اگر قبلاً پاک شده باشد). |
| 27 | `POST` | `/chats/group` | `{ title, description?, username?, avatar_url?, allow_glass_messages?, member_ids?: [] }`. |
| 28 | `POST` | `/chats/channel` | `{ title, channel_username?, is_public?, description?, avatar_url?, member_ids?: [] }`. |
| 29 | `GET` | `/chats/{id}` | جزئیات کامل چت/گروه/کانال، اعضا، نقش‌ها، `custom_title`, `invite_code`, `my_permissions`, `member_permissions`, `slow_mode_seconds`, `reactions_mode`, `allowed_reactions`, `theme_color`, `auto_delete_seconds`. |
| 30 | `PUT` | `/chats/{id}` | ویرایش اطلاعات و تنظیمات گروه/کانال (`title`, `description`, `username`, `avatar_url`, `is_public`, `history_visible`, `allow_glass_messages`, `slow_mode_seconds`, `member_permissions`, `reactions_mode`, `allowed_reactions`, `sign_messages`, `protect_content`). |
| 31 | `DELETE` | `/chats/{id}` | حذف چت خصوصی برای خود کاربر یا خروج/حذف گروه/کانال. |
| 32 | `POST` | `/chats/{id}/join` | عضویت در کانال/گروه عمومی. |
| 33 | `POST` | `/chats/{id}/leave` | خروج از گروه/کانال (خطای `403 MANDATORY_CHAT` برای چت اجباری). |
| 34 | `POST` | `/chats/{id}/members` | افزودن اعضا: `{ user_ids?: [], phone? }` (رعایت سقف ۲۰۰ نفر، حریم خصوصی دعوت و حذف خودکار `@support`). |
| 35 | `DELETE` | `/chats/{id}/members/{uid}` | حذف عضو توسط ادمین یا خروج خود کاربر. |
| 36 | `POST` | `/chats/{id}/admins` | تعیین/لغو ادمین: `{ user_id, role: "admin"\|"member", custom_title?, permissions?: { 11 keys } }`. |
| 37 | `POST` | `/chats/{id}/transfer-owner` | انتقال مالکیت (مخصوص مالک): `{ new_owner_id }`. |
| 38 | `POST` | `/chats/{id}/invite-link` | ابطال لینک دعوت قبلی و ساخت `invite_code` جدید. |
| 39 | `POST` | `/chats/invite/{code}` | عضویت در گروه/کانال با کد دعوت خصوصی. |
| 40 | `GET` | `/chats/{id}/bans` | لیست کاربران مسدودشده گروه/کانال. |
| 41 | `POST` | `/chats/{id}/bans` | مسدودسازی عضو در گروه/کانال: `{ user_id, reason? }`. |
| 42 | `DELETE` | `/chats/{id}/bans/{uid}` | رفع مسدودیت عضو در گروه/کانال. |
| 43 | `POST` | `/chats/{id}/read` | ثبت خوانده‌شدن تا پیام: `{ last_read_message_id }` (پاک‌کردن خودکار `is_marked_unread`). |
| 44 | `POST` | `/chats/{id}/typing` | وضعیت نوشتن: `{ is_typing: true\|false }`. |
| 45 | `POST` | `/chats/{id}/mute` | بی‌صدا کردن چت: `{ is_muted: true\|false }`. |
| 46 | `POST` | `/chats/{id}/pin-chat` | سنجاق شخصی چت در بالای خانه (حداکثر ۵ عدد): `{ is_pinned: true\|false }`. |
| 47 | `POST` | `/chats/{id}/archive` | بایگانی شخصی چت: `{ archived: true\|false }`. |
| 48 | `POST` | `/chats/{id}/pin` | سنجاق پیام در چت: `{ message_id, pin_for_both?: false }`. |
| 49 | `DELETE` | `/chats/{id}/pin` | برداشتن سنجاق پیام چت (در پیوی query/body اختیاری `unpin_for_both`). |
| 50 | `GET` | `/chats/{id}/media` | گالری لینک‌های مشترک: `?type=all\|image\|video\|file&limit=50`. |
| 51 | `POST` | `/chats/{id}/clear-history` | پاک‌کردن تاریخچه چت: `{ for_both?: false }` (نوار پین را نیز پاک می‌کند). |
| 52 | `POST` | `/chats/{id}/mark-unread` | علامت خوانده‌نشده دستی: `{ unread: true\|false }`. |
| 53 | `PUT` | `/chats/{id}/auto-delete` | تایمر حذف خودکار: `{ seconds: 0\|3600\|86400\|604800\|2592000 }`. |
| 54 | `PUT` | `/chats/{id}/theme` | تم رنگی اختصاصی چت: `{ theme_color: "default"\|"ocean"\|"emerald"\|"rose"\|"amber"\|"violet" }`. |

## ۵. پیام‌های زمان‌بندی‌شده (Scheduled Messages — ۳ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 55 | `GET` | `/chats/{id}/scheduled` | لیست پیام‌های زمان‌بندی‌شده در صف ارسال کاربر در چت (`scheduled_messages[]`). |
| 56 | `POST` | `/scheduled/{id}/send-now` | ارسال فوری پیام زمان‌بندی‌شده به چت (پیام ساخته‌شده را برمی‌گرداند). |
| 57 | `DELETE` | `/scheduled/{id}` | لغو و حذف پیام زمان‌بندی‌شده. |

## ۶. پوشه‌های سفارشی چت (Custom Chat Folders — ۳ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 58 | `GET` | `/folders` | دریافت پوشه‌های سفارشی کاربر (`folders[]` شامل `id`, `title`, `icon`, `chat_ids[]`, `sort_order`). |
| 59 | `POST` | `/folders` | ساخت یا ویرایش پوشه (حداکثر ۱۰ پوشه): `{ id?, title, icon, chat_ids: [1, 2] }`. |
| 60 | `DELETE` | `/folders/{id}` | حذف یک پوشه سفارشی. |

## ۷. پیام‌ها، جستجو، فوروارد، حذف دسته‌جمعی، ستاره، واکنش و نظرسنجی/آزمون (۱۵ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 61 | `GET` | `/chats/{id}/messages` | دریافت پیام‌ها با Pagination و Delta Sync: `?limit=40&before_id=&after_id=&since_edited_at=`. خروجی: `messages`, `updated_messages`, `deleted_message_ids`, `cleared_before_message_id`, `is_delta`, `has_more`, `earliest_message_id`, `oldest_id`, `newest_id`, `max_peer_read_id`, `max_peer_delivered_id`, `sync_time`. |
| 62 | `POST` | `/chats/{id}/messages` | ارسال پیام یا زمان‌بندی: `{ message_type: "text"\|"image_link"\|"video_link"\|"file_link"\|"contact"\|"auto", body?, media_url?, reply_to_id?, is_silent?, client_msg_id?, scheduled_at? }`. (**برای `@support` خطای `403 SUPPORT_BOT_READ_ONLY`**). |
| 63 | `PUT` | `/messages/{id}` | ویرایش متن/کپشن پیام **خود کاربر**: `{ body }`. |
| 64 | `DELETE` | `/messages/{id}` | حذف دائمی واقعی پیام (`permanently_deleted: true`). |
| 65 | `GET` | `/chats/{id}/messages/search` | جستجوی سرورساید داخل یک چت: `?q=&limit=30`. |
| 66 | `POST` | `/chats/{id}/messages/forward` | فوروارد پیام به این چت: `{ message_id }` (**برای `@support` خطای `403 SUPPORT_BOT_READ_ONLY`**). |
| 67 | `POST` | `/chats/{id}/messages/bulk-delete` | حذف دائمی دسته‌جمعی (۱ تا ۱۰۰ پیام): `{ message_ids: [101, 102] }`. |
| 68 | `GET` | `/messages/starred` | فهرست پیام‌های ستاره‌دار کاربر. **انحصاری دارندگان تیک طلایی VIP یا تیک آبی رسمی (`403 VIP_OR_OFFICIAL_REQUIRED`)**. |
| 69 | `POST` | `/messages/{id}/star` | افزودن یا برداشتن ستاره روی پیام: `{ starred?: true\|false }`. **نشان‌کردن (`starred: true`) انحصاری دارندگان تیک طلایی VIP یا تیک آبی رسمی (`403 VIP_OR_OFFICIAL_REQUIRED`)**؛ برداشتن ستاره همیشه مجاز است. |
| 70 | `GET` | `/messages/{id}/readers` | لیست خوانندگان پیام (`readers[]` با `full_name`, `avatar_url`, `status_emoji`, `custom_title`, `seen_at`). |
| 71 | `POST` | `/messages/{id}/reactions` | ثبت یا برداشتن واکنش ایموجی: `{ emoji: "❤️" }`. |
| 72 | `POST` | `/chats/{id}/polls` | ساخت نظرسنجی یا آزمون (Quiz): `{ question, options: [2..10], is_anonymous?, allows_multiple?, is_quiz?, correct_option_index?, explanation?, is_silent?, reply_to_id?, client_msg_id? }` (**برای `@support` خطای `403 SUPPORT_BOT_READ_ONLY`**). |
| 73 | `POST` | `/messages/{id}/poll-vote` | ثبت/تغییر رأی: `{ option_indexes: [0] }` (آرایه خالی رأی را در نظرسنجی عادی پس می‌گیرد؛ در آزمون قفل می‌شود). |
| 74 | `GET` | `/messages/{id}/poll-voters` | لیست رأی‌دهندگان هر گزینه در نظرسنجی عمومی (شامل `status_emoji`). |
| 75 | `POST` | `/messages/{id}/poll-close` | بستن دائمی نظرسنجی/آزمون. |

## ۸. جستجوی سراسری، کاوش کانال/گروه، رزولور آیدی، گزارش و تبلیغات (۷ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 76 | `GET` | `/search/global` | `?q=&limit=15` ← `{ query, users, groups, channels }` (با حفظ کامل حریم خصوصی شماره موبایل). |
| 77 | `GET` | `/channels/discover` | `?q=&type=all\|channel\|group&limit=30` ← `{ channels, groups, items }`. |
| 78 | `GET` | `/resolve` | `?username=@handle` (و همچنین `GET /resolve/{username}`) ← پشتیبانی کامل از آیدی‌های **۲ تا ۳۲ کاراکتر** (`@ai`, `@support`, `@vip` و غیره) با تشخیص کاربر، گروه یا کانال عمومی. |
| 79 | `POST` | `/reports` | ثبت گزارش تخلف: `{ target_type: "message"\|"user"\|"chat"\|"channel", target_id, chat_id?, reason, details? }` (دارای ضداسپم و جلوگیری از گزارش تکراری `409 DUPLICATE_REPORT`). |
| 80 | `GET` | `/ads/active` | دریافت تبلیغات فعال برای بنر بالای لیست چت‌ها. |
| 81 | `POST` | `/ads/{id}/view` | ثبت یک‌باره بازدید تبلیغ در نشست فعلی. |
| 82 | `POST` | `/ads/{id}/click` | ثبت کلیک روی تبلیغ. |

---

# بخش ۶: چک‌لیست تحویل و کنترل کیفیت برای هوش مصنوعی (v3.4.1)

پیش از تحویل نهایی اپلیکیشن، تمامی موارد زیر را تک‌به‌تک بررسی و تأیید کنید:
- [ ] **ربات رسمی `@support`**: نمایش تیک آبی رسمی + برچسب `ربات رسمی` + حالت کاملاً Read-Only (مخفی بودن Composer و نمایش بنر آبی رسمی) + عدم نمایش دکمه‌های بلاک/گزارش + حذف از لیست مقصد فوروارد + رفرش خودکار `/chats` هنگام رسیدن اولین پیام `@support` در `/sync`.
- [ ] **پیام‌های ذخیره‌شده (`saved`)**: نمایش همیشگی **تیک آبی رسمی** و **حلقه آبی دور آواتار** در لیست گفتگوها، هدر و پروفایل.
- [ ] **انحصاری بودن وضعیت ایموجی و پیام‌های ستاره‌دار برای VIP طلایی و آبی رسمی**: چیپ `VIP` روی منو، کارت قفل شیک، بررسی `hasVipOrOfficialBadge()`، امکان پاک‌کردن ایموجی یا برداشتن ستاره قبلی پس از اتمام اشتراک و مدیریت خطای `403 VIP_OR_OFFICIAL_REQUIRED`.
- [ ] **تیک‌های پیام (`✓` / `✓✓` / `✓✓` آبی)**: در هر دو تم **تاریک و روشن** و روی **تمامی ۶ تم گفتگو** بررسی شود که تیک آبی دوتایی درون Micro-Pill کاملاً شفاف و برجسته باشد.
- [ ] **اسکرول بی‌نهایت رو به بالا (`before_id`)**: حفظ دقیق موقعیت اسکرول بدون پرش، خودترمیمی کش Room و `jumpToMessage` با صفحه‌بندی خودکار.
- [ ] **آواتار فرستنده در گروه‌ها + حلقه‌های پروفایل طلایی / آبی / دوگانه** و کلیک‌پذیر بودن آواتار برای باز کردن پروفایل/چت.
- [ ] **پاک‌سازی آنی نوار پین** هنگام حذف پیام سنجاق‌شده یا پاک‌کردن تاریخچه، و **پاک‌سازی کامل Room و پیش‌نویس‌ها** هنگام خروج یا خطای `401`.
- [ ] **تشخیص تمیز لینک‌ها** (حفظ پرانتزهای متوازن، جداسازی علائم نگارشی پایانی) و **پشتیبانی از منشن‌های ۲ کاراکتری (`@ai`)**.
- [ ] **راست‌به‌چپ کامل فارسی (RTL)** با فونت Vazirmatn، **صفر دانلود خودکار مدیا/آواتار سنگین (`>1MB`)**، **`FLAG_SECURE`** برای `protect_content == true` و ارسال هم‌زمان هدرهای `Authorization` و `X-Auth-Token` به همراه Method Override.
