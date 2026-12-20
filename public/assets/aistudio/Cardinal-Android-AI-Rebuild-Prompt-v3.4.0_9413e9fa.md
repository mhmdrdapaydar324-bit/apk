# پرامپت کامل و جامع بازسازی اپلیکیشن اندروید «پیام‌رسان کاردینال (Cardinal Messenger v3.4.0)» همراه با مستندات کامل API و راهنمای دیزاین UI/UX

> **نحوه استفاده:** تمام محتوای این فایل را به‌صورت کامل کپی کنید (یا فایل را مستقیم در پروژه به ابزار هوش مصنوعی مانند Cursor / Claude Code / Windsurf / Android Studio AI بدهید) تا تمام بخش‌های اپلیکیشن اندروید را با طراحی مدرن، کاربرپسند، روان و هماهنگ ۱۰۰٪ با بک‌اند **Cardinal v3.4.0 (۸۲ اندپوینت REST API v1)** بازسازی کند.

---

# بخش ۱: دستور اصلی (Master Prompt) برای هوش مصنوعی

شما یک معمار ارشد اپلیکیشن اندروید (Senior Android Engineer & UI/UX Designer) هستید. مأموریت شما **بازسازی کامل، استاندارد، کاربرپسند و مدرن اپلیکیشن اندروید پیام‌رسان «کاردینال (Cardinal Messenger)»** برای اتصال به بک‌اند واقعی نسخه **v3.4.0** روی دامنه `https://best-zone.ir/messenger/` است.

### اهداف کلیدی بازسازی
1. **طراحی بصری در سطح تلگرام (Telegram / Material 3 Expressive) با هویت اختصاصی کاردینال**: کاملاً راست‌به‌چپ (**Persian RTL**)، فونت استاندارد **Vazirmatn** (وزن‌های Regular, Medium, SemiBold, Bold)، فاصله‌گذاری استاندارد، انیمیشن‌های نرم ۶۰fps، پشتیبانی بی‌نقص از **تم تاریک (Dark)** و **تم روشن (Light)**، **۹ والپیپر لوکس** و **۶ تم رنگی اختصاصی برای هر گفتگو**.
2. **وضوح ۱۰۰٪ تیک‌های وضعیت پیام (مهم‌ترین اولویت UI)**: تیک ارسال (`✓`)، تیک تحویل (`✓✓` خنثی) و **به‌ویژه تیک آبی دوتایی خوانده‌شدن (`✓✓` آبی)** باید روی **تمامی ۶ رنگ حباب چت** در **هر دو تم تاریک و روشن** و همچنین در **لیست گفتگوها (حتی ردیف انتخاب‌شده)** با کنتراست بسیار بالا، ابعاد واضح و بدون هیچ‌گونه هم‌پوشانی یا محوشدگی قابل تشخیص باشد (جزئیات دقیق پیکسلی و کد رنگ‌ها در بخش ۲ آمده است).
3. **پشتیبانی کامل از تمامی ۸۲ اندپوینت REST API v1 نسخه v3.4.0** شامل تمام قابلیت‌های جدید: پیام‌های زمان‌بندی‌شده، پوشه‌های سفارشی، تم رنگی اختصاصی هر چت، نظرسنجی عادی و آزمون (Quiz Mode)، وضعیت ایموجی، لیست دیده‌شده توسط (`Seen By`)، تایمر حذف خودکار، علامت خوانده‌نشده دستی، پیام‌های ستاره‌دار، بایگانی همگام‌شده با سرور، ارسال بی‌صدا، دستورات سریع اسلش، مدیریت کامل گروه/کانال (۹ صفحه)، تیک رسمی آبی و تیک VIP طلایی با حاشیه لوکس پیام، کش محلی آفلاین با Room DB و همگام‌سازی تفاضلی (`/sync`).
4. **رعایت مطلق سیاست‌های سرور (Zero-Upload & Zero-Auto-Download)**: هیچ‌گونه آپلود فایل (`multipart/form-data`) وجود ندارد؛ عکس/ویدیو/فایل صرفاً با لینک مستقیم HTTPS ارسال و به‌صورت **پیش‌فرض تار (Blurred)** و **بدون دانلود خودکار** نمایش داده می‌شوند.

### پشته فنی الزامی (Recommended Tech Stack)
- **زبان و UI**: Kotlin + **Jetpack Compose** + **Material 3** (`CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)`)
- **معماری**: Clean Architecture + MVVM / MVI (`StateFlow` / `SharedFlow` + Coroutines)
- **تزریق وابستگی**: Hilt (Dagger-Hilt)
- **شبکه**: Retrofit2 + OkHttp3 + Kotlinx Serialization (یا Moshi/Gson) + `AuthInterceptor` اختصاصی
- **کش محلی و آفلاین**: **Room Database** (جدول‌های `chats`, `messages`, `folders`, `users`, `sync_meta`) برای باز شدن آنی چت‌ها بدون دانلود مجدد تاریخچه (Incremental Delta Sync)
- **امنیت توکن**: `EncryptedSharedPreferences` (Jetpack Security)
- **تصویر و ویدیو**: **Coil 3** (با غیرفعال‌سازی لود خودکار مدیا و آواتار سنگین `>1MB`) + **AndroidX Media3 (ExoPlayer)** برای پخش استریم ویدیو از URL + `DownloadManager` برای دانلود به انتخاب کاربر
- **ناوبری**: Jetpack Navigation Compose (با Transitionهای نرم RTL)

---

# بخش ۲: راهنمای دقیق بازطراحی UI/UX (کاربرپسند، مدرن و خوانا)

## ۲.۱. رفع کامل مشکل وضوح تیک آبی دوتایی (`✓✓`) روی پیام‌ها (اولویت حیاتی!)

یکی از مهم‌ترین مشکلات نسخه‌های قبلی، ناخوانا بودن و محوشدن **تیک آبی دوتایی خوانده‌شدن** روی حباب پیام‌های ارسالی بود (به‌خصوص روی حباب‌های رنگی بنفش، زمردی، اقیانوسی و رز). در بازسازی جدید باید **دقیقاً طبق مشخصات زیر** پیاده‌سازی شود:

### ۱) شکل هندسی VectorDrawable (بدون هم‌پوشانی دو تیک!)
هرگز از آیکون مربعی فشرده (`24x24` که دو تیک روی هم می‌افتند) استفاده نکنید! از نسبت عریض **`24dp × 15dp`** با `strokeWidth = 2.4f` و `strokeLineCap = Round` استفاده کنید:
- **تک‌تیک ارسال‌شده (`delivery_status == "sent"`)** — `viewportWidth=16, viewportHeight=16`, سایز رندر `14.dp × 13.dp`:
  - `M 2.6 8.6 L 6.4 12.4 L 13.8 4.2`
- **دوتیک تحویل‌شده / خوانده‌شده (`"delivered"` / `"read"`)** — `viewportWidth=24, viewportHeight=16`, سایز رندر **`20.dp × 13.dp`**:
  - تیک اول: `M 1.8 8.6 L 5.6 12.4 L 13.6 3.8`
  - تیک دوم (با فاصله شفاف و بدون تداخل): `M 9.8 9.2 L 12.8 12.4 L 21.4 3.8`

### ۲) قانون کنتراست تضمینی (Micro-Pill Badge) برای تیک آبی خوانده‌شده (`is_read == true`)
به‌جای قرار دادن رنگ آبی خام مستقیم روی حباب رنگی (که در تم اقیانوسی/زمردی/بنفش محو می‌شود)، برای حالت **`is_read`** یک **کپسول بسیار ظریف با کنتراست بالا (High-Contrast Micro-Pill)** دور دوتیک آبی بگذارید تا روی تمام ۶ تم چت برق بزند:

| حالت تیک | تم تاریک — داخل حباب ارسالی (`mine`) | تم روشن — داخل حباب ارسالی (`mine`) | داخل لیست چت‌ها (Home) |
|---|---|---|---|
| **در حال ارسال (Optimistic)** | آیکون ساعت کوچک `13.dp` رنگ `#FFFFFFB8` | `#475569` | `#94A3B8` |
| **ارسال‌شده (`sent` — `✓`)** | `#FFFFFFC7` (سفید خنثی، بدون پس‌زمینه) | `#475569` (خاکستری پررنگ، بدون پس‌زمینه) | `#94A3B8` (تاریک) / `#64748B` (روشن) |
| **تحویل‌شده (`delivered` — `✓✓`)** | `#FFFFFFD9` (سفید خنثی، بدون پس‌زمینه) | `#475569` (خاکستری پررنگ، بدون پس‌زمینه) | `#94A3B8` (تاریک) / `#64748B` (روشن) |
| **خوانده‌شده (`read` — `✓✓` آبی)** | رنگ تیک **`#5EE7FF`** داخل کپسول `RoundedCornerShape(50)` با پس‌زمینه **`#080F1E6B`**، حاشیه `0.8.dp` به رنگ `#5EE7FF5C` و پدینگ `horizontal=5.dp, vertical=1.5.dp` | رنگ تیک **`#0077E6`** داخل کپسول `RoundedCornerShape(50)` با پس‌زمینه **`#FFFFFFD1`**، حاشیه `0.8.dp` به رنگ `#0077E657` و پدینگ `horizontal=5.dp, vertical=1.5.dp` | تاریک: `#38BDF8` / روشن: `#0284C7` (در حالت انتخاب‌شده داخل کپسول `#080F1E5C` با رنگ `#67E8F9`) |

- در نوار متادیتای پایین حباب پیام (`Row` افقی)، ترتیب از چپ به راست در چیدمان RTL: **[زمان پیام با فونت `11.sp` Tabular Figures] + [فاصله `4.dp`] + [آیکون `⏳` در صورت `expires_at != null` / آیکون `🔕` در صورت `is_silent` / `★` در صورت `is_starred` / برچسب «ویرایش‌شده»] + [کپسول تیک وضعیت]**.
- لمس طولانی یا کلیک روی بخش تیک پیام در گروه، مستقیماً Bottom Sheet **«دیده‌شده توسط (Seen By)»** (`GET /messages/{id}/readers`) را باز کند.

---

## ۲.۲. سیستم رنگ، تم تاریک/روشن و ۶ تم اختصاصی چت (`theme_color`)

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

### ۹ والپیپر پس‌زمینه چت (قابل انتخاب در تنظیمات ظاهر)
`default`, `doodle`, `ocean`, `sunset`, `midnight`, `emerald`, `aurora`, **`nebula` (سحابی کهکشانی)**، **`sakura` (شکوفه گیلاس)** — پیاده‌سازی با Canvas/Brush سبک بدون نیاز به عکس‌های حجیم.

---

## ۲.۳. جزئیات UI/UX برای تجربه‌ای فوق‌العاده کاربرپسند

1. **نوار پوشه‌های چت (Folder Tabs)**:
   - ردیف افقی روان (`LazyRow`) با ۵ تب پیش‌فرض (`همه`, `خصوصی`, `گروه‌ها`, `کانال‌ها`, `خوانده‌نشده`) + **پوشه‌های سفارشی کاربر** (`custom_folders`) + چیپ **`+ پوشه`**.
   - شمارنده خوانده‌نشده روی هر تب، **چت‌های بایگانی‌شده (`is_archived == true`) را محاسبه نکند**.
   - لمس طولانی روی پوشه سفارشی، Bottom Sheet ویرایش یا حذف پوشه را باز کند.
2. **بنر «گفتگوهای بایگانی‌شده»**: در بالای لیست چت‌ها فقط وقتی حداقل ۱ چت بایگانی‌شده وجود دارد نمایش داده شود (با تعداد چت‌ها و اسامی خلاصه)؛ لمس آن وارد نمای بایگانی با دکمه بازگشت شود.
3. **چت‌های سنجاق‌شده و پیش‌نویس محلی**:
   - حداکثر ۵ چت سنجاق‌شده با پس‌زمینه کمی متمایز و آیکون پین در بالا؛ **سنجاق کردن یک چت بایگانی‌شده باید خودکار آن را از بایگانی خارج کند**.
   - اگر کاربر متنی در کادر چتی تایپ کرده و بدون ارسال خارج شده، در Room ذخیره شود و در لیست چت‌ها با پیشوند قرمز **`پیش‌نویس: ...`** نمایش یابد.
   - اگر `is_marked_unread == true` باشد و `unread_count == 0`، یک نقطه آبی/بنفش درخشان روی ردیف چت نمایش داده شود.
4. **حباب‌های پیام و تعاملات لمسی**:
   - **گروه‌بندی پیام‌های پیاپی یک فرستنده** (شعاع گوشه‌ها تطبیقی، دُم حباب فقط روی آخرین پیامِ سری و هماهنگ ۱۰۰٪ با رنگ تم گفتگو).
   - **سوایپ به چپ/راست روی پیام برای ریپلای سریع (Swipe-to-Reply)** با Haptic Feedback نرم + دابل‌تپ برای واکنش سریع یا ریپلای.
   - **برچسب تاریخ چسبان شیشه‌ای (Sticky Floating Date Pill)** بالای صفحه هنگام اسکرول (`امروز`، `دیروز`، تاریخ شمسی/فارسی).
   - **پیام‌های تماماً ایموجی (۱ تا ۳ ایموجی — Jumbo Emoji)**: بدون حباب و بزرگ (`44.sp`).
   - **قالب‌بندی متن غنی (Rich Text Formatting)**: پشتیبانی از `**بولد**`, `*ایتالیک*`, `__زیرخط__`, `~~خط‌خورده~~`, `` `کد` ``, ```` ```بلوک کد``` ````, `> نقل‌قول (Blockquote)`, `||اسپویلر (Spoiler با افکت ذرات و باز شدن با لمس)||`, `#هشتگ` (کلیک‌پذیر برای جستجوی داخل چت), `@منشن` (کلیک‌پذیر برای باز کردن پروفایل/چت با `/resolve`).
   - **پیش‌نمایش دقیق `reply_to`**: اگر پیام ریپلای‌شده نظرسنجی باشد `📊 سوال نظرسنجی`، تصویر `🖼 تصویر`، ویدیو `🎬 ویدیو`، فایل `📎 نام فایل`، مخاطب `👤 نام مخاطب` و اگر حذف شده باشد `پیام حذف‌شده` نمایش داده شود.
5. **نشان‌های رسمی آبی و VIP طلایی (`badges`)**:
   - **تیک آبی رسمی (`has_blue_badge`)**: آیکون رسمی آبی کنار نام کاربر/گروه/کانال و داخل پیام‌ها.
   - **تیک زرد VIP (`has_yellow_badge`)**: آیکون ستاره/تیک طلایی کنار نام + **حاشیه طلایی لوکس (`1.4.dp` با درخشش ظریف)** دور حباب پیام‌های کاربر VIP. اگر هر دو تیک را داشت، **حاشیه دوگانه طلایی-آبی** نمایش داده شود.
   - **وضعیت ایموجی (`status_emoji`)**: نمایش ایموجی کنار نام کاربر در سایدبار، هدر چت و بالای پیام‌های گروه؛ با لمس روی پروفایل خود کاربر، انتخابگر ایموجی با انتخاب مدت زمان (۱ ساعت، ۱ روز، ۷ روز، همیشگی) باز شود.
   - **لقب ادمین (`sender.custom_title`)**: نمایش برچسب ظریف کنار نام فرستنده در گروه (مثلاً «توسعه‌دهنده ارشد»).
6. **کادر ارسال پیام (Smart Composer)**:
   - حلقه فوکوس نورانی هنگام تایپ + شمارنده کاراکتر بالای ۲۰۰ کاراکتر.
   - دکمه‌های منظم بدون شلوغی: پیوست (لینک تصویر / لینک ویدیو / لینک فایل / ساخت نظرسنجی عادی یا آزمون)، دکمه **زمان‌بندی ارسال (`📅`)**، دکمه **ارسال بی‌صدا (`🔕`)** (با ریست خودکار هنگام تعویض چت!)، نوار فرمت‌دهی متن (`Aa`)، و دکمه ایموجی.
   - **پنجره اتوکامپلیت `@mention`** هنگام تایپ `@` در گروه‌ها.
   - **دستورات سریع اسلش (Slash Quick-Commands)** قبل از ارسال در کلاینت تبدیل شوند:
     - `/shrug` ← `¯\_(ツ)_/¯`
     - `/time` ← ساعت فعلی (مثلاً `۱۴:۳۵`)
     - `/date` ← تاریخ فارسی امروز
     - `/flip` ← تصادفی `🪙 شیر` یا `🪙 خط`
     - `/roll` ← تصادفی `🎲 عدد تاس: ۱..۶`
7. **سیاست سخت‌گیرانه مدیا و آواتار (صفر مصرف خودکار)**:
   - هر پیام `image_link`, `video_link` یا `file_link` قبل از لمس کاربر **به‌هیچ‌وجه دانلود نشود**.
   - نمایش کارت تار/قفل‌شده همراه با نوع فرمت، نام فایل و حجم (`media.size_bytes`) و دکمه‌های واضح: **«نمایش / پخش»**، **«تمام‌صفحه»** و **«دانلود»**.
   - اگر کاربری/چتی دارای `avatar_is_heavy == true` (یا `avatar_size_bytes > 1048576`) باشد، تصویر آواتار خودکار دانلود نشود و به جایش حرف اول نام + آیکون بارگذاری دستی نمایش داده شود.
8. **حالت محافظت از محتوا (`protect_content == true`)**:
   - در گروه‌ها و کانال‌های محافظت‌شده: اعمال `WindowManager.LayoutParams.FLAG_SECURE` (جلوگیری از اسکرین‌شات)، مخفی‌کردن گزینه‌های کپی، فوروارد، ذخیره/دانلود مدیا و خروجی گرفتن از چت.

---

# بخش ۳: قرارداد فنی اتصال به سرور کاردینال (v3.4.0)

## ۳.۱. نشانی پایه و مسیریابی مقاوم روی هاست اشتراکی (cPanel)
- **آدرس پایه اصلی (پیشنهادی)**: `https://best-zone.ir/messenger/api/v1/`
- **آدرس جایگزین تضمینی (در صورت مشکل `mod_rewrite`)**: `https://best-zone.ir/messenger/index.php?api=/...`
- **پشتیبانی از Method Override**: اگر فایروال شبکه موبایل/سرور متدهای `PUT`، `PATCH` یا `DELETE` را مسدود کرد، می‌توان درخواست را با متد `POST` همراه با هدر `X-HTTP-Method-Override: PUT|PATCH|DELETE` یا پارامتر کوئری `&_method=PUT|PATCH|DELETE` ارسال کرد.

## ۳.۲. هدرهای الزامی در تمام درخواست‌ها (`AuthInterceptor`)
```http
Accept: application/json
Content-Type: application/json; charset=UTF-8
Authorization: Bearer <TOKEN>
X-Auth-Token: <TOKEN>
X-Platform: android
X-Device-Name: <Build.MANUFACTURER + " " + Build.MODEL>
```
*(ارسال هم‌زمان `Authorization` و `X-Auth-Token` برای سازگاری ۱۰۰٪ با سرورهای Apache/CGI الزامی است.)*

## ۳.۳. قالب یکپارچه پاسخ‌ها و کدهای خطا
- **موفق (`2xx`)**: `{ "ok": true, "message": "...", "data": { ... }, "server_time": "ISO-8601" }`
- **خطا (`4xx`/`5xx`)**: `{ "ok": false, "error_code": "...", "message": "پیام فارسی برای نمایش به کاربر", "errors": { ... }, "server_time": "ISO-8601" }`
- **کدهای خطای مهم که باید در UI مدیریت شوند**:
  - `401 UNAUTHORIZED` ← پاک کردن توکن و انتقال به صفحه ورود
  - `403 USER_BANNED` / `403 USER_RESTRICTED` / `403 GLOBAL_LOCKDOWN` ← نمایش پیام دقیق سرور با زمان انقضا
  - `403 REGISTRATION_LIMIT_REACHED` ← نمایش ظرفیت تکمیل‌شده در صفحه ثبت‌نام
  - `403 USER_BLOCKED` / `403 MANDATORY_CHAT` / `403 BANNED_FROM_CHAT` / `403 INVITE_PRIVACY_BLOCKED` / `403 MEMBER_ADD_LIMIT_200` / `403 OWNED_LIMIT_REACHED`
  - `415 UPLOAD_DISABLED` ← ممنوعیت آپلود مستقیم فایل (فقط لینک)
  - `422 VALIDATION_ERROR` (مثل آیدی زیر ۶ کاراکتر برای کاربران عادی) / `422 FORBIDDEN_WORD` / `422 INVALID_MEDIA_URL`
  - `429 RATE_LIMITED` ← توقف موقت با نمایش زمان انتظار

## ۳.۴. قواعد حیاتی منطق برنامه (Business Rules)
1. **ضدتکرار ارسال پیام (`client_msg_id`)**: برای هر پیام جدید یک UUID یکتا در `client_msg_id` ارسال کنید؛ در صورت تکرار کلیک یا ریترای شبکه، سرور همان پیام اولیه را با `deduplicated: true` برمی‌گرداند.
2. **قانون ویرایش پیام**: در پیوی و گروه، **فقط فرستنده اصلی (`is_mine == true`)** می‌تواند پیام را ویرایش کند (حتی ادمین/مالک گروه گزینه ویرایش پیام دیگران را نبیند؛ همچنین پیام‌های نوع `poll` قابل ویرایش نیستند).
3. **حذف دائمی واقعی (Hard Delete)**: با `DELETE /messages/{id}` یا `bulk-delete` پیام کاملاً از دیتابیس حذف می‌شود (`permanently_deleted: true`). در `/sync` آرایه `deleted_messages: [{id, chat_id}]` و در دریافت پیام‌ها `deleted_message_ids` برمی‌گردد؛ کلاینت باید آن پیام را کاملاً از Room و UI پاک کند (هرگز متن «این پیام حذف شد» نشان ندهید).
4. **ثبت یک‌باره بازدید تبلیغ**: بنر تبلیغاتی بالای لیست چت‌ها از `GET /ads/active` (و به‌صورت زنده از `active_ads` در `/sync`) خوانده می‌شود؛ برای هر تبلیغ در هر نشست فقط **یک‌بار** `POST /ads/{id}/view` بزنید و هنگام لمس `POST /ads/{id}/click` را فراخوانی کنید.
5. **سنجاق شخصی در پیوی**: در چت خصوصی و Saved Messages، هنگام سنجاق پیام یک دیالوگ با چک‌باکس اختیاری **«سنجاق برای هر دو طرف»** (`pin_for_both: false` به‌صورت پیش‌فرض) نمایش دهید.
6. **حریم خصوصی سمت سرور**: سرور براساس تنظیمات ۶گانه کاربر (`phone_privacy`, `last_seen_privacy`, `avatar_privacy`, `birthday_privacy`, `forward_privacy`, `group_invite_privacy`) فیلدها را ماسک می‌کند (`last_seen_hidden: true`)؛ UI باید نبود شماره/آواتار/آخرین بازدید را ظریف مدیریت کند.

---

# بخش ۴: نقشه کامل صفحات و ماژول‌های اپلیکیشن اندروید (۱۸ صفحه و Bottom Sheet)

1. **Splash & Health Gate**: بررسی توکن ذخیره‌شده + چک اختیاری `GET /health` + لود فوری کش Room.
2. **صفحه ورود و ثبت‌نام (`AuthScreen`)**:
   - ورود فقط با **شماره موبایل + رمز عبور** (بدون OTP).
   - چک وضعیت ظرفیت ثبت‌نام از `GET /auth/registration-status` (نمایش پیام واضح در صورت تکمیل ظرفیت).
3. **صفحه اصلی گفتگوها (`HomeScreen`)**:
   - هدر با دکمه منوی کشویی (Drawer)، آیکون وضعیت ایموجی کاربر و نوار جست‌وجو (`Global Search` + فیلتر محلی).
   - بنر تبلیغاتی زنده (در صورت وجود `active_ads`).
   - نوار تب‌های پوشه (۵ تب پایه + پوشه‌های سفارشی + دکمه `+ پوشه` و Bottom Sheet ساخت/ویرایش پوشه).
   - بنر گفتگوهای بایگانی‌شده + نمای اختصاصی بایگانی.
   - لیست چت‌ها با پین‌ها، پیش‌نمایش «پیش‌نویس»، وضعیت تایپینگ زنده، **تیک واضح وضعیت آخرین پیام ارسالی**، ایموجی وضعیت طرف مقابل، تیک آبی/زرد، شمارنده خوانده‌نشده و نقطه آبی خوانده‌نشده دستی.
   - منوی لمس طولانی روی چت: سنجاق/برداشتن سنجاق، بایگانی/خروج از بایگانی، علامت خوانده‌نشده/خوانده‌شده، بی‌صدا/باصدا، پاک‌کردن تاریخچه، حذف/خروج.
   - دکمه شناور (FAB): چت خصوصی جدید، گروه جدید، کانال جدید، افزودن مخاطب.
4. **صفحه گفتگو (`ChatScreen`)**:
   - هدر غنی: آواتار، نام + تیک آبی/زرد + ایموجی وضعیت، زیرعنوان آنلاین/تعداد اعضای آنلاین گروه/تایپینگ، **چیپ تایمر حذف خودکار (`⏳ ۲۴ ساعت`)**، **چیپ پیام‌های زمان‌بندی‌شده (`📅 N`)**، دکمه جستجوی داخل چت و منوی سه‌نقطه.
   - منوی سه‌نقطه چت: اطلاعات پروفایل/گروه، گالری مدیای مشترک، **تغییر تم رنگی گفتگو (۶ تم)**، **تایمر حذف خودکار**، **صف پیام‌های زمان‌بندی‌شده**، بی‌صدا، جستجو، پاک‌کردن تاریخچه، خروجی HTML/JSON (در صورت `protect_content == false`)، گزارش تخلف، مسدودسازی/حذف.
   - نوار پیام سنجاق‌شده زنده (با دکمه آن‌پین فقط برای کاربران دارای مجوز).
   - لیست پیام‌ها با Pagination دوطرفه + Delta Sync، Sticky Date Pill، حباب‌های با تم رنگی + تیک آبی فوق‌واضح، کارت نظرسنجی عادی و **آزمون (Quiz با رنگ سبز/قرمز، قفل پس از رأی و توضیح `💡`)**، کارت مدیا/فایل تار بدون دانلود خودکار، پیام شیشه‌ای عضویت (`glass_join`)، واکنش‌های ایموجی، انتخاب چندتایی برای حذف دسته‌جمعی (`bulk-delete`) یا فوروارد.
   - منوی لمس روی پیام: پاسخ (Reply)، واکنش ایموجی سریع، ستاره‌دار کردن (`★`)، کپی، فوروارد، سنجاق، ویرایش (فقط پیام‌های متنی خود کاربر)، **دیده‌شده توسط (`Seen By`)**، مشاهده رأی‌دهندگان نظرسنجی عمومی، گزارش، حذف.
   - کادر ارسال هوشمند (Composer) با پیوست لینک، ساخت نظرسنجی/آزمون، زمان‌بندی ارسال، ارسال بی‌صدا، فرمت‌دهی، `@mention` و دستورات `/shrug /time /date /flip /roll`.
5. **مودال/صفحه صف پیام‌های زمان‌بندی‌شده (`ScheduledMessagesSheet`)**: لیست پیام‌های زمان‌بندی‌شده چت + دکمه **«ارسال همین الان»** و **«حذف»**.
6. **صفحه جست‌وجوی سراسری و کاوش (`GlobalSearch & DiscoverScreen`)**: تب‌های کاربران، گروه‌های عمومی، کانال‌های عمومی + دکمه عضویت آنی و پشتیبانی از لینک/هندل `@username` با `GET /resolve`.
7. **دفترچه مخاطبین واقعی (`ContactsScreen`)**: لیست مخاطبین شخصی، افزودن مخاطب با شماره/آیدی و نام دلخواه، حذف مخاطب، شروع چت.
8. **پیام‌های نشان‌شده (`StarredMessagesScreen`)**: فهرست تمام پیام‌های بوکمارک‌شده همراه با پرش مستقیم به پیام در چت مربوطه.
9. **صفحه پروفایل کاربر / گالری مدیای مشترک (`UserProfile & SharedMediaScreen`)**: اطلاعات کامل کاربر با رعایت حریم خصوصی، تغییر نام مخاطب، مسدود/رفع مسدودیت، تب‌های تصویر/ویدیو/فایل.
10. **مجموعه ۹ صفحه مدیریت پیشرفته گروه و کانال (`GroupChannelAdminSuite`)**:
    1. صفحه پروفایل گروه/کانال + دسترسی سریع مدیریت
    2. ویرایش مشخصات (نام، آیدی عمومی، توضیحات، لینک آواتار، `history_visible`, `allow_glass_messages`, `sign_messages`, `protect_content`)
    3. مدیریت لینک دعوت خصوصی (نمایش، کپی، ابطال و ساخت لینک جدید با `POST /chats/{id}/invite-link` و عضویت با کد `POST /chats/invite/{code}`)
    4. مجوزهای پیش‌فرض اعضا (`member_permissions`) + حالت آهسته (`slow_mode_seconds`)
    5. تنظیمات واکنش‌ها (`reactions_mode`: `all|some|none` + انتخاب از ۱۶ ایموجی)
    6. لیست اعضا + افزودن عضو (با رعایت سقف ۲۰۰ نفر و حریم خصوصی دعوت) + حذف عضو
    7. مدیریت ادمین‌ها: ۱۱ دسترسی گرانولار (با رعایت قانون زیرمجموعه دسترسی‌ها) + **لقب سفارشی ادمین (`custom_title`)**
    8. انتقال مالکیت گروه/کانال (`transfer-owner`) — مخصوص مالک
    9. لیست کاربران مسدودشده (`bans`) + مسدودسازی با دلیل و رفع مسدودیت
11. **بخش تنظیمات جامع (`SettingsSuite`)**:
    - ویرایش پروفایل (`full_name`, `username`, `bio`, `avatar_url`, `birth_date`) + انتخابگر **وضعیت ایموجی**
    - تنظیمات **حریم خصوصی و امنیت**: ۶ سطح حریم خصوصی، لیست مسدودشده‌ها، تغییر شماره موبایل، تغییر رمز عبور، **مدیریت نشست‌های فعال (وب و اندروید)**، حذف دائمی حساب با تأیید رمز عبور
    - تنظیمات **ظاهر**: سوییچ تم تاریک/روشن، انتخاب از ۹ والپیپر (از جمله `nebula` و `sakura`)، سایز فونت پیام‌ها
    - راهنمای **دستورات سریع اسلش و نکات کاربری**

---

# بخش ۵: مرجع کامل و دقیق تمام ۸۲ اندپوینت REST API v1 (نسخه v3.4.0)

> تمام مسیرها نسبت به پایه `https://best-zone.ir/messenger/api/v1` نوشته شده‌اند. تمامی اندپوینت‌ها بجز `/health`، `/auth/registration-status`، `/auth/register` و `/auth/login` نیازمند توکن احراز هویت هستند.

## ۱. سیستم و همگام‌سازی لحظه‌ای (۲ اندپوینت)
| # | متد | مسیر | پارامترها / بدنه و کلیدهای مهم پاسخ |
|---|---|---|---|
| 1 | `GET` | `/health` | عمومی. وضعیت DB، نسخه `3.4.0`، `schema_version` و آبجکت `media_policy` (`link_only`, `blur_by_default`, `zero_auto_download`, `avatar_heavy_threshold_bytes: 1048576`). |
| 2 | `GET` | `/sync` | Query: `?since_message_id=&active_chat_id=&since_edited_at=`. فراخوانی هر ۲.۵ تا ۳.۵ ثانیه در پیش‌زمینه (و توقف در پس‌زمینه). پاسخ شامل: `new_messages`, `updated_messages`, `deleted_messages` (`[{id, chat_id}]`), `active_chat_reactions`, `active_chat_views`, `active_chat_polls`, `active_chat_pinned_message`, `active_chat_sender_badges`, `read_receipts`, `delivery_receipts`, `typing`, `unread_counts`, `online_users`, `group_online_counts`, `me_badges`, `chat_badges`, `active_ads`, **`chat_auto_delete`**, **`chat_themes`**, **`manual_unread_chats`**, `server_time`. (همچنین پیام‌های زمان‌بندی‌شده سررسیدشده و حذف خودکار را سمت سرور اعمال می‌کند.) |

## ۲. احراز هویت و نشست‌ها (۶ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 3 | `GET` | `/auth/registration-status` | عمومی. `{ enabled, allowed, quota, used, remaining, message }`. |
| 4 | `POST` | `/auth/register` | `{ phone, password, full_name, username?, platform: "android", device_name }` ← برمی‌گرداند `{ token, user }`. |
| 5 | `POST` | `/auth/login` | `{ phone, password, platform: "android", device_name }` ← برمی‌گرداند `{ token, user }`. |
| 6 | `POST` | `/auth/logout` | ابطال توکن فعلی. |
| 7 | `GET` | `/auth/sessions` | لیست تمام نشست‌های فعال (وب/اندروید) با `is_current`. |
| 8 | `DELETE` | `/auth/sessions/{id\|others}` | لغو یک نشست مشخص یا همه نشست‌های دیگر (`others`). |

## ۳. کاربران، پروفایل، مخاطبین و مسدودسازی (۱۵ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 9 | `GET` | `/users/me` | پروفایل کاربر فعلی + `badges`, `status_emoji`, `owned_groups_channels_count`, `max_owned_groups_channels` (`20`), `inactive_delete_days`. |
| 10 | `PUT` | `/users/me` | ویرایش `full_name`, `username` (حداقل ۶ کاراکتر), `bio`, `avatar_url`, `birth_date` و ۶ کلید حریم خصوصی (`phone_privacy`, `last_seen_privacy`, `avatar_privacy`, `birthday_privacy`, `forward_privacy`, `group_invite_privacy` ∈ `everybody\|contacts\|nobody`). |
| 11 | `PUT` | `/users/me/emoji-status` | `{ emoji: "👑" \| null, duration_minutes?: 60\|1440\|10080\|null }`. |
| 12 | `PUT` | `/users/me/password` | `{ current_password, new_password, revoke_other_sessions?: bool }`. |
| 13 | `PUT` | `/users/me/phone` | `{ current_password, new_phone }`. |
| 14 | `DELETE` | `/users/me` | حذف دائمی حساب کاربری با `{ password }`. |
| 15 | `POST` | `/users/me/delete` | معادل POST برای حذف دائمی حساب روی هاست اشتراکی (`{ password }`). |
| 16 | `GET` | `/users/contacts` | Query: `?q=&limit=50`. لیست مخاطبین شخصی کاربر (`user_contacts`). |
| 17 | `POST` | `/users/contacts` | افزودن مخاطب به دفترچه شخصی: `{ phone? \| username? \| user_id?, custom_name? }`. |
| 18 | `DELETE` | `/users/contacts/{id}` | حذف مخاطب از دفترچه شخصی. |
| 19 | `GET` | `/users/search` | Query: `?q=&limit=20`. جستجوی کاربران با موبایل، `@username` یا نام. |
| 20 | `GET` | `/users/blocked` | لیست کاربران مسدودشده. |
| 21 | `POST` | `/users/{id}/block` | مسدود کردن کاربر. |
| 22 | `DELETE` | `/users/{id}/block` | رفع مسدودیت کاربر. |
| 23 | `GET` | `/users/{id}` | جزئیات پروفایل کاربر (با ماسک حریم خصوصی سمت سرور + `is_contact`, `is_blocked_by_me`, `has_blocked_me`). |
| 24 | `POST` | `/users/heartbeat` | به‌روزرسانی وضعیت آنلاین (`last_seen_at`). |

## ۴. گفتگوها، گروه‌ها، کانال‌ها، عضویت و تنظیمات چت (۳۰ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 25 | `GET` | `/chats` | فهرست چت‌ها شامل: `type` (`private\|group\|channel\|saved`), `unread_count`, `is_pinned`, `is_archived`, `is_muted`, `is_marked_unread`, `is_mandatory`, `auto_delete_seconds`, **`theme_color`**, **`scheduled_count`**, `pinned_message`, `last_message`, `peer`, `my_permissions`, `can_post`, `protect_content`, `badges`. |
| 26 | `POST` | `/chats/private` | `{ peer_user_id? \| phone? \| username? }` ← شروع یا بازیابی چت خصوصی. |
| 27 | `POST` | `/chats/group` | `{ title, description?, username?, avatar_url?, allow_glass_messages?, member_ids?: [] }`. |
| 28 | `POST` | `/chats/channel` | `{ title, channel_username?, is_public?, description?, avatar_url?, member_ids?: [] }`. |
| 29 | `GET` | `/chats/{id}` | جزئیات کامل چت/گروه/کانال، اعضا، نقش‌ها، `custom_title`, `invite_code`, `my_permissions`, `member_permissions`, `slow_mode_seconds`, `reactions_mode`, `allowed_reactions`, `theme_color`, `auto_delete_seconds`. |
| 30 | `PUT` | `/chats/{id}` | ویرایش اطلاعات و تنظیمات گروه/کانال (`title`, `description`, `username`, `avatar_url`, `is_public`, `history_visible`, `allow_glass_messages`, `slow_mode_seconds`, `member_permissions`, `reactions_mode`, `allowed_reactions`, `sign_messages`, `protect_content`). |
| 31 | `DELETE` | `/chats/{id}` | حذف چت خصوصی برای خود کاربر یا خروج/حذف گروه/کانال. |
| 32 | `POST` | `/chats/{id}/join` | عضویت در کانال/گروه عمومی. |
| 33 | `POST` | `/chats/{id}/leave` | خروج از گروه/کانال (خطای `403 MANDATORY_CHAT` برای چت اجباری). |
| 34 | `POST` | `/chats/{id}/members` | افزودن اعضا: `{ user_ids?: [], phone? }` (رعایت سقف ۲۰۰ نفر و حریم خصوصی دعوت). |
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
| 51 | `POST` | `/chats/{id}/clear-history` | پاک‌کردن تاریخچه چت: `{ for_both?: false }`. |
| 52 | `POST` | `/chats/{id}/mark-unread` | علامت خوانده‌نشده دستی: `{ unread: true\|false }`. |
| 53 | `PUT` | `/chats/{id}/auto-delete` | تایمر حذف خودکار: `{ seconds: 0\|3600\|86400\|604800\|2592000 }`. |
| 54 | `PUT` | `/chats/{id}/theme` | تم رنگی اختصاصی چت: `{ theme_color: "default"\|"ocean"\|"emerald"\|"rose"\|"amber"\|"violet" }`. |

## ۵. پیام‌های زمان‌بندی‌شده (Scheduled Messages — ۳ اندپوینت + فیلد `scheduled_at`)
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
| 61 | `GET` | `/chats/{id}/messages` | دریافت پیام‌ها با پشتیبانی از Pagination و Delta Sync: `?limit=40&before_id=&after_id=&since_edited_at=`. خروجی: `messages`, `updated_messages`, `deleted_message_ids`, `cleared_before_message_id`, `is_delta`, `has_more`, `max_peer_read_id`, `sync_time`. هر پیام دارای `delivery_status` (`sent\|delivered\|read`), `is_delivered`, `is_read`, `is_starred`, `is_silent`, `expires_at`, `views_count`, `reactions`, `reply_to`, `forwarded_from`, `media`, `poll`, `sender`, `sender_badges`. |
| 62 | `POST` | `/chats/{id}/messages` | ارسال پیام یا زمان‌بندی: `{ message_type: "text"\|"image_link"\|"video_link"\|"file_link"\|"contact"\|"auto", body?, media_url?, reply_to_id?, is_silent?, client_msg_id?, scheduled_at? }`. (اگر `scheduled_at` آینده ارسال شود، در `scheduled_messages` ذخیره و `scheduled: true` برمی‌گردد.) |
| 63 | `PUT` | `/messages/{id}` | ویرایش متن/کپشن پیام **خود کاربر**: `{ body }`. |
| 64 | `DELETE` | `/messages/{id}` | حذف دائمی واقعی پیام (`permanently_deleted: true`). |
| 65 | `GET` | `/chats/{id}/messages/search` | جستجوی سرورساید داخل یک چت: `?q=&limit=30`. |
| 66 | `POST` | `/chats/{id}/messages/forward` | فوروارد پیام به این چت: `{ message_id }`. |
| 67 | `POST` | `/chats/{id}/messages/bulk-delete` | حذف دائمی دسته‌جمعی (۱ تا ۱۰۰ پیام): `{ message_ids: [101, 102] }`. |
| 68 | `GET` | `/messages/starred` | فهرست تمام پیام‌های ستاره‌دار کاربر. |
| 69 | `POST` | `/messages/{id}/star` | افزودن یا حذف ستاره/بوکمارک روی پیام (Toggle). |
| 70 | `GET` | `/messages/{id}/readers` | لیست خوانندگان پیام (`readers[]` با `full_name`, `avatar_url`, `status_emoji`, `custom_title`, `seen_at`). |
| 71 | `POST` | `/messages/{id}/reactions` | ثبت یا برداشتن واکنش ایموجی: `{ emoji: "❤️" }`. |
| 72 | `POST` | `/chats/{id}/polls` | ساخت نظرسنجی یا آزمون (Quiz): `{ question, options: [2..10], is_anonymous?, allows_multiple?, is_quiz?, correct_option_index?, explanation?, is_silent?, reply_to_id?, client_msg_id? }`. |
| 73 | `POST` | `/messages/{id}/poll-vote` | ثبت/تغییر رأی: `{ option_indexes: [0] }` (آرایه خالی رأی را در نظرسنجی عادی پس می‌گیرد؛ در آزمون پس از ثبت قفل می‌شود). |
| 74 | `GET` | `/messages/{id}/poll-voters` | لیست رأی‌دهندگان هر گزینه در نظرسنجی عمومی (شامل `status_emoji`). |
| 75 | `POST` | `/messages/{id}/poll-close` | بستن دائمی نظرسنجی/آزمون. |

## ۸. جستجوی سراسری، کاوش کانال/گروه، رزولور آیدی، گزارش و تبلیغات (۷ اندپوینت)
| # | متد | مسیر | بدنه / توضیح |
|---|---|---|---|
| 76 | `GET` | `/search/global` | `?q=&limit=15` ← `{ query, users, groups, channels }`. |
| 77 | `GET` | `/channels/discover` | `?q=&type=all\|channel\|group&limit=30` ← `{ channels, groups, items }`. |
| 78 | `GET` | `/resolve` | `?username=@handle` (و همچنین مسیر کوتاه `GET /resolve/{username}`) ← تشخیص خودکار کاربر، گروه عمومی یا کانال عمومی. |
| 79 | `POST` | `/reports` | ثبت گزارش تخلف: `{ target_type: "message"\|"user"\|"chat"\|"channel", target_id, chat_id?, reason, details? }`. |
| 80 | `GET` | `/ads/active` | دریافت تبلیغات فعال برای بنر بالای لیست چت‌ها. |
| 81 | `POST` | `/ads/{id}/view` | ثبت یک‌باره بازدید تبلیغ در نشست فعلی. |
| 82 | `POST` | `/ads/{id}/click` | ثبت کلیک روی تبلیغ. |

*(نکته: مسیر `GET /resolve/{username}` به‌عنوان معادل مستقیم `GET /resolve?username=` نیز توسط روتر پشتیبانی می‌شود و مجموع کل دیسپچ‌های روتر ۸۳ مورد / ۸۲ اندپوینت کاربردی است.)*

---

# بخش ۶: چک‌لیست تحویل و کنترل کیفیت برای هوش مصنوعی

پیش از اتمام کار، حتماً تمام موارد زیر را بررسی و تأیید کنید:
- [ ] **تیک‌های پیام (`✓` / `✓✓` / `✓✓` آبی)**: در هر دو تم **تاریک و روشن** و روی **تمامی ۶ تم گفتگو (`default`, `ocean`, `emerald`, `rose`, `amber`, `violet`)** بررسی شود که تیک آبی دوتایی خوانده‌شده درون Micro-Pill کاملاً برجسته، شفاف و بدون کوچک‌ترین تداخل یا محوشدگی باشد.
- [ ] **راست‌به‌چپ کامل فارسی (RTL)** با فونت Vazirmatn در تمام صفحات، مودال‌ها، نوتیفیکیشن‌ها و تقویم/ساعت زمان‌بندی.
- [ ] **صفر دانلود خودکار مدیا و آواتار سنگین (`>1MB`)** و نمایش تار پیش‌فرض برای تمام لینک‌های عکس/ویدیو.
- [ ] **کش آفلاین Room + Delta Sync**: باز شدن آنی لیست چت‌ها و تاریخچه پیام‌ها، همگام‌سازی زنده `deleted_messages`, `chat_themes`, `chat_auto_delete`, `manual_unread_chats`, `active_chat_polls`, `active_chat_views`, `active_chat_pinned_message`, `active_ads` و `me_badges`.
- [ ] **حذف کامل پیام‌های حذف‌شده** (بدون نمایش باکس «این پیام حذف شد») و **ممنوعیت ویرایش پیام دیگران و نظرسنجی‌ها**.
- [ ] **حفاظت `FLAG_SECURE`** و مخفی‌کردن فوروارد/کپی/دانلود در چت‌های `protect_content == true`.
- [ ] **ارسال هم‌زمان هدرهای `Authorization` و `X-Auth-Token`** + پشتیبانی از Method Override در لایه OkHttp برای سازگاری ۱۰۰٪ با هاست اشتراکی.
- [ ] **مستندات مرجع تکمیلی موجود در پکیج**: برای تولید خودکار مدل‌ها و تست API، فایل‌های `android-api-docs/openapi.json` (OpenAPI 3.0.3 — ۷۰ مسیر)، `android-api-docs/postman_collection.json` (۱۳ پوشه) و `android-api-docs/ANDROID_API_DOCS.md` نیز همراه این پرامپت قابل استفاده هستند.
