# Cardinal Messenger Android — v4.8.1 Hotfix & Full Audit Prompt
**(Animex Title/Genres/Episodes/Player Fix • Broken Group Share Card Fix • F2MTV Dec 2026 Exact JSON Keys & Poster Fix • AnimeNub Native Online Playback Fix • Anime-Ninja Play & Download Fix • Clean User-Facing UI Copy)**

> **Target Repo / Baseline:** `https://github.com/mhmdrdapaydar324-bit/apk` (currently commit `a41d907`, `v4.8.0`, `versionCode = 480`, package `com.example`).
> **Scope:** Android app ONLY. Keep `applicationId = "com.aistudio.cardinal.mrxvkp"`, signing configs, and all existing features intact. Bump to **`versionCode = 481`, `versionName = "4.8.1"`** in `app/build.gradle.kts`, and bump **`DISK_CACHE_DIR_NAME = "cardinal_anime_cache_v481"`** in `OnDeviceAnimeEngine.kt` so corrupted `v4.8.0` cached entries (empty titles / wrong posters / 0 links) are invalidated immediately on upgrade.
> **Hard Constraints:**
> 1. Keep 100% on-device extraction under the hood (zero host scraping load) — **WITHOUT EVER mentioning "on-device", "on your phone", "0% host load", or "using your internet" in any user-facing text!**
> 2. Keep the Red Badge lock strict for non-Red-Badge users.
> 3. Never bypass security challenges or member-only DRM keys.

---

## PART 1 — GLOBAL UI COPY CLEANUP (Remove ALL "On-Device / Phone Extraction / Host Load" Texts)

The user explicitly requested that **NO screen in the app** should reveal internal extraction/caching mechanics or say "روی گوشی", "روی دستگاه", "فشار روی هاست", "فشار روی سرور", or "استخراج روی گوشی". Replace every single occurrence below (and grep the entire `app/src/main/java/com/example/` tree to confirm zero remain in Anime screens):

1. **`app/src/main/java/com/example/ui/screens/AnimeHomeScreen.kt`**:
   - **Line 200:** Remove `"⚡ استخراج روی گوشی • ۰٪ فشار روی هاست"` completely (either remove that subtitle `Text` or replace with clean `"آرشیو انیمه، فیلم و سریال"`).
   - **Line 718:** Replace `"برای دسترسی به دنیای انیمه، فیلم و سریال با استخراج مستقیم روی گوشی شما، اشتراک تیک قرمز کاردینال نیاز است."` → **`"برای دسترسی به دنیای انیمه، فیلم و سریال، اشتراک تیک قرمز کاردینال نیاز است."`**
   - **Line 735:** Replace `LockedFeatureRow(Icons.Rounded.Bolt, "پردازش ۱۰۰٪ روی گوشی شما بدون فشار روی سرور")` → **`LockedFeatureRow(Icons.Rounded.Bolt, "دسترسی سریع و یکپارچه به ۷ منبع برتر انیمه")`**
   - **Line 1471:** Replace `"در حال استخراج مستقیم روی گوشی…"` → **`"در حال بارگذاری…"`**
2. **`app/src/main/java/com/example/ui/screens/AnimeDetailOverlay.kt`**:
   - **Line 500:** Replace `"در حال استخراج قسمت‌ها و لینک‌ها روی گوشی…"` → **`"در حال دریافت اطلاعات و لینک‌ها…"`**
3. Audit `OnDeviceAnimeParsers.kt`, `AnimeHubViewModel.kt`, `AnimeVideoPlayerDialog.kt`, and `AnimeShareComponents.kt` to ensure no user-visible notice or toast mentions "روی گوشی", "روی دستگاه", "هاست", or "اینترنت شما".

---

## PART 2 — FIX ANIMEX: Empty Title, Fake 66 Menu Genres, Broken Chat Share Card, Missing Episode Numbers, and Broken Player

### Root Causes Diagnosed Live on `https://animex.ing/anime/toaru-anbu-no-item/` + `v4.8.0` Source
1. **Why Animex shared cards had `"title":""` and 66 fake alphabetical genres (`["آشپزی","آموزشی","آیدل",...]`), rendering as RAW JSON in group chats:**
   - In **`OnDeviceAnimeParsers.kt:2099`**, `stripChrome(doc)` runs `doc.select("header, nav, footer, aside, ...").remove()`.
   - On `animex.ing`, `<h1 class="singletitle">Toaru Anbu no Item</h1>`, `<img class="postimgf">`, AND `<span class="timeradif">` (the 4 real genres: `اکشن، علمی-تخیلی، فانتزی، قدرتی`) are ALL inside **`article > section.topinterface > header.container`**!
   - `stripChrome(doc)` deleted `<article>`'s own `<header>`, leaving `doc.selectFirst("h1") == null` (`title = ""`), deleting `img.postimgf`, and causing `doc.select("a[href*='/genrea/']")` to scrape the 66-item site navigation dropdown (`.mobdropdown-container` / `.row .column`)!
   - Then `AnimeShareCodec.decodeOrNull()` (`AnimeShareCodec.kt:59`) checked `if (title.isBlank() || url.isBlank()) return null`, which broke card rendering and printed raw `[[CARDINAL_ANIME_CARD_V1]]{...}` text inside the group chat!
2. **Why Animex downloads had NO episode numbers (`episode = 0`) and missing file sizes:**
   - Real files in `rdl1.whispersunderthemoon.cloud/?dir=...` are named:
     `Toaru Anbu no Item - 01.[SS][1080p][x265][MixFlixTop].mkv` (and AnimeNub uses `... - 01-FaL33.[SS][1080][x265][AnimeNub].mkv`).
   - `AnimeSiteHelpers.extractEpisode()` ONLY matched `S01E01`, `EP01`, and `قسمت ۱` — it NEVER matched the standard anime filename pattern ` - 01.` / ` - 02.`!
   - `parseAnimexDirectory()` only read size from `a.parent()?.text()`, missing `160.60MB` located inside `a.text()` itself, and only auto-extracted 3 directories while leaving already-extracted directories cluttering the amber "Server Folders" card.
3. **Why Animex playback failed in `AnimeVideoPlayerDialog`:**
   - Animex files are `.mkv` with `x265` (HEVC) / `10bit` / `[SS]` SoftSub tracks. `ExoPlayer.Builder(context)` did NOT configure `DefaultRenderersFactory` with `setEnableDecoderFallback(true)`, and sent unnecessary `Origin: https://animex.ing` + `Referer` headers to third-party file CDNs (`whispersunderthemoon.cloud`).

### Exact Required Fixes
1. **`app/src/main/java/com/example/data/anime/OnDeviceAnimeParsers.kt`**:
   - **Fix `stripChrome(doc)` globally (fixes Animex + every WordPress site!):**
     ```kotlin
     private fun stripChrome(doc: Document) {
       // CRITICAL: NEVER delete <header> inside <article> or <main> (single posts put <h1>, cover image, and genres there!)
       doc.select(
         "body > header, header.site-header, header#masthead, header[role=banner], " +
           "nav, footer, aside, .sidebar, .related, .related-posts, .similar, " +
           ".comments, #comments, .mobdropdown-container, script[src], style"
       ).remove()
     }
     ```
   - Add helper **`extractSafeDetailTitle(doc: Document, url: String)`** and use it across ALL detail parsers (`parseAnimexDetail`, `parseF2mtvDetail`, `parseHexdlDetail`, `parseZardfilmDetail`, `parseAnimenubDetail`, `parseAnimeNinjaDetail`):
     1. `doc.selectFirst("h1.singletitle, h1.entry-title, h1.post_title, article h1, main h1, h1")?.text()?.trim()`
     2. `doc.selectFirst("""meta[property="og:title"]""")?.attr("content")?.trim()` (strip site suffixes like ` - انیمکس`, ` | انیمه ناب`, ` - فیلم2مدیا`)
     3. `doc.title().trim()` (strip site suffixes)
     4. Decoded last path segment of `url` with `-`/`_` turned into Title Case words.
     - Pass through `AnimeSiteHelpers.cleanTitle(...)`.
   - **Fix `parseAnimexDetail` genres:**
     ```kotlin
     val ownGenres = doc.select("""span.timeradif a[href*="/genrea/"], .sectiontwo a[href*="/genrea/"], article header a[href*="/genrea/"]""")
     val genrePool = if (ownGenres.isNotEmpty()) ownGenres else {
       doc.select("""a[href*="/genrea/"]""").filter { a ->
         a.closest(".mobdropdown-container, .row .column, nav, .menu, footer, aside, .sidebar") == null
       }
     }
     val genres = genrePool.map { it.text().trim() }.filter { it.isNotBlank() }.distinct().take(8)
     ```
   - **Fix `parseAnimexDirectory`:**
     - Read file size from `AnimeSiteHelpers.extractSize("${a.text()} ${a.parent()?.text().orEmpty()}")`.
     - Parse episode number from `decodedFile` FIRST (`AnimeSiteHelpers.extractEpisode(decodedFile, fallback = AnimeSiteHelpers.extractEpisode(text, fallback = 0))`) so `Toaru Anbu no Item - 01.[SS][1080p][x265].mkv` cleanly yields **`episode = 1`** (`قسمت ۱`)!
     - Also detect `[SS]` as `"زیرنویس (سافت‌ساب)"`, `[HS]` as `"زیرنویس چسبیده"`, `[DUB]` as `"دوبله فارسی"`.
2. **`app/src/main/java/com/example/data/anime/OnDeviceAnimeEngine.kt`**:
   - In `fetchDetail` for `animex`: auto-extract up to **6** `?dir=` folders in parallel (e.g. `1080 x265`, `720 x265`, `480`, Season 2, etc.).
   - Track which `dir.url` values yielded `>= 1` extracted file and **remove those already-extracted `isDir = true` entries** from `combinedDl` (keep `isDir` ONLY for directories that were NOT yet extracted or yielded 0 files). Update `notice` to `""` when all directories were auto-extracted cleanly!
3. **`app/src/main/java/com/example/data/anime/AnimeSiteHelpers.kt`**:
   - **Upgrade `extractEpisode(raw, fallback)`** to recognize standard anime release filenames (fixes **Animex AND AnimeNub** simultaneously!):
     - Keep `S01E01`, `قسمت X`, `EP X` first.
     - Add:
       ```kotlin
       private val EP_DASH_RE = Regex("""(?:^|[\s._])-\s*0*(\d{1,4})(?:v\d)?(?:\s*[-.\[\(\s]|$)""", RegexOption.IGNORE_CASE)
       private val EP_BEFORE_EXT_RE = Regex("""(?:^|[\s._\[])0*(\d{1,3})(?:v\d)?\.(?:mkv|mp4|avi|webm)\b""", RegexOption.IGNORE_CASE)
       ```
       Reject candidate numbers in `setOf(360, 480, 540, 720, 1080, 2160)` or years `1980..2035`.
   - **Upgrade `extractQuality(raw, fallback)`** to also recognize bracketed/path resolutions WITHOUT `p` (`[1080]`, `[720]`, `[480]`, `[4k]`, `/1080 `, `/720 `, `/480`) and normalize them to `"2160p"`, `"1080p"`, `"720p"`, `"480p"`.
   - **Upgrade `extractSubType(raw)`** to recognize `[SS]` / `softsub` → `"زیرنویس فارسی"`, `[HS]` / `hardsub` → `"زیرنویس چسبیده"`, `[DUB]` / `دوبله` → `"دوبله فارسی"`.
   - Add helper **`titleFromUrlSlug(url: String): String`** for clean fallback titles (`https://animex.ing/anime/toaru-anbu-no-item/` → `"Toaru Anbu No Item"`).
4. **`app/src/main/java/com/example/data/anime/AnimeShareCodec.kt` + `AnimeHubViewModel.kt` + `AnimeHomeScreen.kt` + `AnimeShareComponents.kt`**:
   - In **`AnimeShareCodec.decodeOrNull`**: NEVER return `null` just because `title` is empty! If `url.isNotBlank()` and `title.isBlank()`, automatically recover `title = AnimeSiteHelpers.titleFromUrlSlug(url).ifBlank { siteName.ifBlank { "انیمه" } }` so **even already-sent broken messages in group chats render as proper cards immediately**!
   - In **`AnimeShareCodec.encode`**: also guard `val safeTitle = card.title.trim().ifBlank { AnimeSiteHelpers.titleFromUrlSlug(card.url).ifBlank { card.siteName.ifBlank { "انیمه" } } }`.
   - In **`AnimeHubViewModel.openDetail`**: set `effectiveTitle = detail.title.takeIf { it.isNotBlank() && !it.equals(detail.siteName, true) } ?: fallbackTitle.ifBlank { AnimeSiteHelpers.titleFromUrlSlug(detail.url) }` and save it into `selectedDetail`!
   - In **`AnimeHomeScreen.kt` (`onShare`)**: pass `title = detail.title.ifBlank { state.detailFallbackTitle }.ifBlank { AnimeSiteHelpers.titleFromUrlSlug(detail.url) }`.
   - In **`AnimeShareComponents.kt`**: derive `siteBaseUrl` from `card.url`'s origin (`scheme://host`) instead of passing `""` to `AnimePosterImage` so chat card posters always have the right `Referer`.
5. **`app/src/main/java/com/example/ui/screens/AnimeVideoPlayerDialog.kt`** (fixes playback for Animex, AnimeNub, F2MTV, HexDL `.mkv`/`x265`!):
   - Configure Media3 with **`DefaultRenderersFactory(context).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER).setEnableDecoderFallback(true)`** passed to `ExoPlayer.Builder(context, renderersFactory)`!
   - For direct file downloads (`.mkv` / `.mp4` on non-Anime-Ninja hosts such as `whispersunderthemoon.cloud`, `gamenub.ir`, `abrtech.top`): do **NOT** send an `Origin` header (many nginx file CDNs reject non-CORS GETs with `Origin`), and if the first attempt fails with `ERROR_CODE_IO_BAD_HTTP_STATUS` or `ERROR_CODE_IO_NETWORK_CONNECTION_FAILED` while `Referer` was set, **automatically retry once cleanly WITHOUT `Referer`** before surfacing an error!
   - On codec/playback error, display clear 1-tap buttons: **`▶ پخش با پلیر خارجی (MX Player / VLC)`** + **`↻ تلاش مجدد`** (and if `onOpenInWebView != null`, WebView option).

---

## PART 3 — FIX F2MTV: Wrong Poster from Another Anime + Zero Download Links

### Exact Root Causes Found in `v4.8.0` (`OnDeviceAnimeParsers.kt:1098–1236`)
1. **Why ZERO download links appeared on F2MTV:**
   - `v4.8.0` Layer 0 looked for JSON keys **`"bases"`**, **`"qualities"`**, **`"items"`**, **`"label"`**, **`"encoder"`** — **NONE of those keys exist in Film2Media's Dec 2026 JSON!**
   - The **ACTUAL live JSON schema** on `f2mtv.top` (verified working in Web `v3.19.0`) is:
     ```json
     {
       "base": { "0": "https://...abrtech.top/..." },
       "seasons": [
         {
           "types": {
             "sub": [ { "q": "1080p", "spec": "x265 10bit", "eps": [[epFrom, epTo, flag, sizeMb, dur, baseKey, relPath, playitId], ...] } ],
             "dub": [ { "q": "720p",  "spec": "...",        "eps": [...] } ],
             "more": [ ... ]
           }
         }
       ]
     }
     ```
2. **Why clicking an F2MTV anime showed ANOTHER anime's poster with the first anime's title:**
   - In `parseF2mtvDetail` (line 1098), `doc.selectFirst("article figure.entry-cover img, main figure.entry-cover img, figure.entry-cover img")` matched the FIRST `figure.entry-cover img` inside a **top slider / recommended / sidebar / related-posts widget** inside `<main>`!

### Exact Required Fixes in `OnDeviceAnimeParsers.kt` (`parseF2mtvList` & `parseF2mtvDetail`)
1. **Fix F2MTV Detail Poster (`parseF2mtvDetail`):**
   - **Priority 1:** `meta[property="og:image"]` (always matches the exact post opened!).
   - **Priority 2 (only if `og:image` is blank):** find `figure.entry-cover img` that is **NOT** inside `header, nav, footer, aside, .sidebar, .related, .related-posts, .similar, .slider, .carousel, .swiper, .owl-carousel, .widget, .comments`.
   - Also in **`parseF2mtvList`**: skip any card inside `.slider, .carousel, .swiper, .owl-carousel, aside, .sidebar, .related` and skip outer wrapper `<article>` containers that hold nested `<article>` elements!
   - In **`AnimeHubViewModel.openDetail`**: if `detail.siteKey == "f2mtv"` and `fallbackPoster` is non-blank while `detail.poster` is blank (or looks like a generic site logo), keep `fallbackPoster`.
2. **Fix F2MTV Layer 0A JSON Parser (Exact Dec 2026 Schema!):**
   - Scan `<script type="application/json">` inside `#downloads`, `.fdl`, or document (with raw HTML regex fallback for `<script[^>]*type=["']application/json["'][^>]*>([\s\S]*?)</script>` containing `"seasons"` AND `"base"`).
   - Read tab titles from `button.fdl-tab[data-type]` (`dub` → `دوبله فارسی`, `sub`/`hardsub` → `زیرنویس فارسی چسبیده`, `softsub` → `زیرنویس فارسی`, `more` → `صوت دوبله فارسی`) and season titles from `button.fdl-season[data-season]`.
   - Read **`val baseMap = root.optJSONObject("base") ?: root.optJSONObject("bases") ?: continue`** (support `"base"` FIRST, fallback `"bases"`!).
   - Find `fallbackBase` = first `http(s)://` string value inside `baseMap`.
   - Loop `sIdx` over `root.optJSONArray("seasons")`:
     - Extract `seasonNum` from `seasonLabels[sIdx]` or `seasonObj.optInt("num", sIdx + 1)`.
     - Read **`val typesObj = seasonObj.optJSONObject("types")`** and iterate over every key (`sub`, `dub`, `hardsub`, `softsub`, `more`, ...):
       - For each `qObj` in `typesObj.optJSONArray(typeKey)`:
         - `val qName = cleanJsonStr(qObj, "q").ifBlank { cleanJsonStr(qObj, "label") }`
         - `val spec = cleanJsonStr(qObj, "spec").ifBlank { cleanJsonStr(qObj, "encoder") }`
         - `val epsArr = qObj.optJSONArray("eps") ?: qObj.optJSONArray("items") ?: continue`
         - For each `tuple` in `epsArr` (`length >= 7`):
           - `epFrom = tuple.optInt(0, 0)`, `epTo = tuple.optInt(1, epFrom)`, `sizeMb = tuple.optDouble(3, 0.0)`, `baseKey = tuple.opt(5)?.toString().orEmpty().trim()`, `relPath = tuple.optString(6, "").trim()`, `playitId = if (tuple.length() >= 8) tuple.optLong(7, 0L) else 0L`.
           - Resolve `cdnBase = baseMap.optString(baseKey).ifBlank { fallbackBase }`.
           - Build URL via `joinUrlAndToken(cdnBase, relPath, playitId)` (appending `?v=$playitId` when `playitId > 0L`!).
           - Deduplicate using `url.replace(Regex("[?&]v=\\d+"), "")`.
3. **Add Layer 0A-DOM Fallback + Layer 4 Safe Raw HTML Fallback:**
   - **Layer 0A-DOM (if `downloads.isEmpty()`):** parse `#downloads ul.fdl-eps li.fdl-ep` reading `a.fdl-dl[href]`, `a.fdl-main[href]`, `button[data-copy]`, `button[data-km]`.
   - Keep **Layer 0B (movies `section.fdl-q` / `.fdl-row`)**, **Layer 1 (legacy `.download-season`)**, **Layer 2 (legacy `.download-list`)**, and **Layer 3 (broad non-trailer links including `data-copy`/`data-km`)**.
   - **Layer 4 (if still empty):** strip `<video[\s\S]*?</video>` from `html`, unescape `\/`, scan `https?://[^"'\s<>]+\.(?:mkv|mp4|m3u8)(?:\?[^"'\s<>]*)?`, skip all trailers via `isF2mTrailer`, and record valid links!

---

## PART 4 — FIX ANIMENUB: Online Streaming Broken

### Exact Root Causes Found Live on `https://animenub.ir/playonline?id=13319&season=1&ep=1` + `v4.8.0` Source
1. Because `extractEpisode()` returned `0` for `dl2.gamenub.ir/... - 01-FaL33.[SS][1080][x265][AnimeNub].mkv`, `parseAnimenubDetail` generated **`/playonline?id=13319&season=1&ep=0`** (`ep=0` is invalid!).
2. The page's raw `<a href="/playonline?id=13319&row=1">` has `season_no = 0, episode_no = 0` (renders an empty player!).
3. Opening `/playonline` in `CardinalMediaWebViewDialog` attempts to play a `.mkv` inside Chromium WebView (which fails on Matroska/HEVC codecs and blocks mixed content).
4. **Live discovery:** Fetching `/playonline?id=13319&season=1&ep=1` directly returns a dedicated **H.264 (non-`x265`) playable file** on `dl2.gamenub.ir` (e.g. `Tensei shitara Ken Deshita - 01-FaL33.[SS][480][AnimeNub].mkv`) specifically prepared for online streaming!

### Exact Required Fixes
1. **`OnDeviceAnimeParsers.kt` (`parseAnimenubDetail`):**
   - Ignore raw `/playonline` links that have `row=` without `ep=` or have `ep <= 0`.
   - With fixed `extractEpisode()` and `extractQuality()`, every `dl*.gamenub.ir` download gets its exact `season`, `episode` (`1, 2, ...`), and `quality` (`2160p`, `1080p`, `720p`, `480p`).
   - For each valid episode (`ep >= 1`) when `playOnlineId.isNotBlank()`, emit an `AnimeStreamLink` with `url = "$base/playonline?id=$playOnlineId&season=$s&ep=$ep"`, `quality = "پخش آنلاین"`, **`playerType = "animenub_play"`**.
2. **`OnDeviceAnimeEngine.kt`:**
   - Add **`suspend fun resolveAnimenubStream(playOnlineUrl: String, referer: String): Pair<String, String>?`** (returns `mediaUrl to subtitleUrl`):
     - Fetch `playOnlineUrl` HTML with `Referer: referer`.
     - Unescape `\/` and scan for `https?://[^"'\s<>]+\.(?:m3u8|mp4|mkv)(?:\?[^"'\s<>]*)?` (prioritizing `.m3u8` → `.mp4` → non-`x265` `gamenub.ir` `.mkv` → any `gamenub.ir` `.mkv`).
     - Also scan for `.vtt` subtitle URL (skipping storyboard/sprite).
3. **`AnimeHubViewModel.kt` (`openNativePlayer`) & `AnimeDetailOverlay.kt` (`launchStream`):**
   - Route `stream.playerType == "animenub_play"` to `openNativePlayer(stream)`!
   - Inside `openNativePlayer(stream)`, when `playerType == "animenub_play"`:
     1. Resolve `OnDeviceAnimeEngine.resolveAnimenubStream(stream.url, referer = detailUrl)`.
     2. If a direct playable URL was found → launch **`AnimeVideoPlayerDialog` natively** with that URL + subtitle!
     3. Else if the same episode has a direct `dl*.gamenub.ir` download in `selectedDetail` (preferring non-`x265`, then `480p`/`720p`) → launch **`AnimeVideoPlayerDialog` natively** with it!
     4. Else fall back to opening `stream.url` in Chrome Custom Tab / `CardinalMediaWebViewDialog`.
4. **`CardinalMediaWebViewDialog.kt`**:
   - Change `mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW` → `WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE` so embedded HTML5 players never silently drop HTTP/HTTPS media subresources.

---

## PART 5 — FIX ANIME-NINJA: Neither Play Nor Download Works!

### Exact Root Causes Found Live on `https://watch.anime-ninja.org/watch/sp5e8/naruto/1` + `v4.8.0` Source
1. **Wrong Hardcoded `Referer` in TWO files:**
   - `OnDeviceAnimeEngine.kt:676` AND `AnimeVideoPlayerDialog.kt:175–178` both hardcoded **`"https://www.anime-ninja.com/"`** — whereas the live site & VOD key API are on **`https://watch.anime-ninja.org/`**!
2. **Broken `checkNinjaHlsKeyProtected()` Gate (`OnDeviceAnimeEngine.kt:674, 718–724`):**
   - Because `checkNinjaHlsKeyProtected()` sent the wrong `Referer`, fetching `master.m3u8` failed and returned **`false`**!
   - That caused `if (isKeyProtected)` to be **SKIPPED COMPLETELY**, leaving `guestKeyBytes = emptyMap()`!
   - ExoPlayer then loaded `master.m3u8`, requested `animeninja-key://0`, saw empty `guestKeyBytes`, and instantly aborted playback with `MEMBER_KEY_REQUIRED` at `00:00`!
3. **Stale ExoPlayer `remember` key (`AnimeVideoPlayerDialog.kt:154`):**
   - `remember(streamUrl, isHls, subtitleUrl, refererUrl)` omitted `guestKeyBytes`!
4. **Broken Download Button (`AnimeDetailOverlay.kt:1032`):**
   - Clicking the Download icon on an Anime-Ninja episode called `onPlayNative(stream)` when `guestKeyBytes.isNotEmpty()`, doing NO download at all (and then failing playback due to Bug #1/#2!).

### Exact Required Fixes
1. **`OnDeviceAnimeEngine.kt` (`resolveAnimeNinjaStream` & `fetchBytes`):**
   - Always derive `origin` from `watchUrl` (e.g. `"https://watch.anime-ninja.org"`, never hardcode `anime-ninja.com`!).
   - Pass BOTH `Referer: cleanUrl` AND `Origin: origin` when fetching `$origin/api/vod/$videoUuid/key-tokens` and `$origin/api/vod-key?t=...`!
   - **CRITICAL:** Remove the fragile gate where `checkNinjaHlsKeyProtected() == false` skips key fetching! Whenever `fixedM3u8` has a `videoUuid` (`NINJA_VOD_UUID_RE`), **ALWAYS** call `GET $origin/api/vod/$videoUuid/key-tokens` first:
     - Parse `keys[]` and `playback_access` (note: live response is `{"keys":[...], "iphone_hls_token":"...", "iphone_hls_entry":"master.m3u8", "playback_access":"preview"}`).
     - Fetch every returned guest key token via `GET $origin/api/vod-key?t=$encoded` (`Referer: cleanUrl`, `Origin: origin`). Store each valid 16-byte key in `guestKeyBytes[idx]`.
     - Set `isKeyProtected = guestKeyBytes.isNotEmpty() || checkNinjaHlsKeyProtected(fixedM3u8, referer = "$origin/")`.
     - Only mark `playbackAccess = "locked"` if `isKeyProtected && guestKeyBytes.isEmpty()`.
   - Update `fetchBytes(url, referer, origin)` so `Origin` header is sent alongside `Referer` and redirects are followed cleanly.
2. **`AnimeVideoPlayerDialog.kt` & `AnimeHomeScreen.kt`:**
   - Fix `effectiveReferer` for `anime-ninja` streams to derive from `refererUrl` (which `AnimeHomeScreen.kt` passes as `watchUrl`'s origin, defaulting to **`"https://watch.anime-ninja.org/"`** — NEVER `"https://www.anime-ninja.com/"`!).
   - Update `remember` key to: `remember(streamUrl, isHls, subtitleUrl, refererUrl, guestKeyBytes)`.
   - Also keep `Referer` + `Origin` headers on `DefaultHttpDataSource` for `anime-ninja` streams.
3. **`AnimeDetailOverlay.kt` & `AnimeHomeScreen.kt` (Fix Anime-Ninja Download Action!):**
   - When the user taps the **Download icon** on an Anime-Ninja episode:
     - If `resolved?.directMp4Url` is non-blank → start `downloadManager.download(...)` immediately!
     - Otherwise (since Anime-Ninja serves encrypted HLS `.m3u8` streams without direct `.mp4` downloads), open a clean **Anime-Ninja Download Sheet / Dialog** (`ninjaDownloadDialogInfo`) with 3 real working buttons:
       1. **`⚡ دریافت فایل دانلود مستقیم (MP4/MKV) از Animex / AnimeNub / Animster`** (triggers `viewModel.searchAlternativeSitesForTitle(title, watchUrl)` in 1 tap!)
       2. **`⬇ دانلود زیرنویس فارسی (.vtt)`** (when `subtitleUrl.isNotBlank()`, downloads immediately with `downloadManager`!)
       3. **`📋 کپی لینک استریم (HLS)`** (copies `m3u8Url` to clipboard with toast confirmation) + **`🌐 باز کردن در مرورگر`**.
     - NEVER silently call `onPlayNative` when the user tapped Download!

---

## PART 6 — FULL AUDIT CHECKLIST & UNIT TESTS BEFORE FINISHING

1. Bump **`versionCode = 481`**, **`versionName = "4.8.1"`** in `app/build.gradle.kts`, and **`DISK_CACHE_DIR_NAME = "cardinal_anime_cache_v481"`** in `OnDeviceAnimeEngine.kt`.
2. In `AnimeDetailOverlay.kt`: sanitize download filename (`dl.quality.replace(Regex("[^a-zA-Z0-9._-]"), "_")`) so qualities like `"1080p x265"` produce clean filenames (`Title_S1_E1_1080p_x265.mkv`).
3. Add/update unit tests in `app/src/test/java/com/example/data/anime/AnimeHubV48Test.kt` proving:
   - **Animex real HTML structure (`article > section.topinterface > header > h1.singletitle` + `img.postimgf` + `span.timeradif` + `.mobdropdown-container` with 66 fake genres):** `parseDetail` extracts exact title `"Toaru Anbu no Item"`, exact poster, and ONLY the 4 real genres (NOT `"آشپزی"`/`"آموزشی"`!).
   - **Animex & AnimeNub episode/quality filename extraction:**
     - `extractEpisode("Toaru Anbu no Item - 01.[SS][1080p][x265][MixFlixTop].mkv")` == `1`
     - `extractEpisode("Tensei shitara Ken Deshita - 01-FaL33.[SS][1080][x265][AnimeNub].mkv")` == `1`
     - `extractQuality("...[1080][x265]...")` == `"1080p"`
     - `parseAnimexDirectory` extracts `episode = 1`, `size = "160.60 MB"`, `quality = "1080p x265"`.
   - **Broken Shared Card Recovery (`AnimeShareCodec.decodeOrNull`):** decoding the exact payload with `"title":""` and `url="https://animex.ing/anime/toaru-anbu-no-item/"` returns a valid `SharedAnimeCard` with `title == "Toaru Anbu No Item"` (NOT `null`!).
   - **F2MTV Dec 2026 EXACT JSON schema (`"base"` + `"seasons"[].types.sub[].{q, spec, eps}`):** extracts direct CDN URLs with `?v=<playitId>`, ignores slider `figure.entry-cover` in favor of `og:image`, and filters out `_Trailer.mp4`.
   - **AnimeNub:** ignores `/playonline?id=13319&row=1` and `ep=0`, attaches `playerType = "animenub_play"` with `season=1&ep=1` for extracted episode 1.
   - **Anime-Ninja:** parses live `/api/vod/{uuid}/key-tokens` payload (`{"keys":[...],"iphone_hls_token":"...","playback_access":"preview"}`) and uses `https://watch.anime-ninja.org/` origin/referer (zero references to `anime-ninja.com`!).
   - **Zero leaked strings:** verify none of the forbidden user-facing phrases remain in `AnimeHomeScreen.kt` or `AnimeDetailOverlay.kt`.
4. Run `./gradlew testDebugUnitTest assembleDebug` and verify 100% pass with zero warnings/errors.
