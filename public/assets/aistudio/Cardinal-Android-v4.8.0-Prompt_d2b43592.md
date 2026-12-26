# Cardinal Messenger Android — v4.8.0 Master Upgrade Prompt
**(Shared Anime Card Deep-Link Fix • All 7 Sites v3.18.1 Parity • Native Anime-Ninja Guest HLS • F2MTV Dec 2026 `fdl` Engine • 2-Tier On-Device Disk Cache • Redesigned Episode & Quality Layout)**

> **Target Repo / Baseline:** `https://github.com/mhmdrdapaydar324-bit/apk` (currently `v4.7.1`, `versionCode = 471`, package `com.example`).
> **Scope:** Android app ONLY. Keep `applicationId = "com.aistudio.cardinal.mrxvkp"`, signing configs, existing messaging/calls/downloads/Red Badge lock intact. Bump to **`versionCode = 480`, `versionName = "4.8.0"`** in `app/build.gradle.kts`.
> **Hard Constraints:**
> 1. **Zero host scraping load:** ALL anime listing, searching, detail extraction, directory expansion, poster loading, streaming, and downloading MUST stay 100% on-device (direct from user's phone IP). Never route scraping through `best-zone.ir`.
> 2. **Red Badge Lock:** Non-Red-Badge users tapping a shared anime card in chat MUST ONLY see the locked preview modal (`LockedAnimePreviewDialog`: title, poster, rating/year, genres, synopsis — ZERO download/stream/source links or bookmark buttons).
> 3. **No security/access-control bypasses & no full third-party website WebView embeds:** Never bypass Anubis PoW or Anime-Ninja member-only (`keys[1]`) DRM, and never embed third-party anime sites in a full-page WebView as a substitute for native extraction.

---

## PART 1 — CRITICAL BUG FIX: Tapping a Shared Anime Card in Chat Opens «خانه» Home Instead of the Shared Anime

### Exact Root Cause Found in `v4.7.1`
1. In **`app/src/main/java/com/example/ui/screens/AnimeHomeScreen.kt` (lines 107–111)**:
   ```kotlin
   LaunchedEffect(state.hasAccess) {
     if (state.hasAccess) {
       viewModel.consumePendingSharedAnime()
     }
   }
   ```
2. In **`app/src/main/java/com/example/ui/viewmodel/AnimeHubViewModel.kt` (lines 162–188)**, `boot()` sets `hasAccess = true` immediately after `repo.getAnimeAccess()` returns — **BEFORE `repo.getAnimeSites()` finishes**, so `state.sites` is still `emptyList()`!
3. `LaunchedEffect(state.hasAccess)` fires immediately while `state.sites` is empty, calls `consumePendingSharedAnime()` (`AnimeHubViewModel.kt:734–746`), which **clears `AnimeShareCodec.pendingSharedAnimeToOpen = null`** and calls `openDetail(pending.siteKey, ...)`.
4. Inside `openDetail()` (`AnimeHubViewModel.kt:568`):
   ```kotlin
   val siteObj = currentSite(siteKey) ?: return
   ```
   Because `state.sites` is still empty (OR because a card shared from Web has a mirror domain / different `siteKey` casing), `currentSite(siteKey)` returns `null` and **silently returns**, leaving the user on the generic Anime Home screen with the pending card permanently lost!
5. Furthermore, if `AnimeHomeScreen` is reopened when `state.hasAccess` was already `true` in a retained ViewModel, `LaunchedEffect(state.hasAccess)` does NOT re-trigger.

### Exact Required Fix
1. **`app/src/main/java/com/example/ui/viewmodel/AnimeHubViewModel.kt`**:
   - Add a resilient helper **`resolveSiteForCard(siteKey: String, url: String, siteName: String = ""): AnimeSiteDto`** that resolves in 4 ordered steps:
     1. Exact case-insensitive match on `site.siteKey == siteKey` in `_uiState.value.sites`.
     2. Hostname match (ignoring leading `www.`) between `Uri.parse(url).host` and `Uri.parse(site.baseUrl).host`.
     3. Mirror/family hostname match:
        - `f2mtv|f2mn|f2medi|f2mb|myf2ms|my-f2m|f2mhd|film2med|film2media|myf2mi|tejaratban|mihanafzar|fardabin|kovir|dadenegar` → `f2mtv`
        - `anime-ninja|ninjaotaku` → `anime_ninja`
        - `animster` → `animster`
        - `animenub` → `animenub`
        - `animex` → `animex`
        - `zardfilm` → `zardfilm`
        - `hexdl` → `hexdl`
     4. Last-resort synthetic `AnimeSiteDto` constructed from `Uri.parse(url)` (`origin = "${uri.scheme}://${uri.host}"`, inferred `siteKey` from step 3 or `siteKey.ifBlank { "custom" }`, `name = siteName.ifBlank { uri.host.orEmpty() }`, `baseUrl = origin`) — so `openDetail()` **NEVER silently drops a valid URL**.
   - Update `openDetail(...)` to accept optional `siteOverride: AnimeSiteDto? = null`, resolve via `siteOverride ?: resolveSiteForCard(siteKey, url)`, and increment a **`detailReqSeq`** counter so rapid card clicks / closing the overlay never allow stale responses to overwrite the active detail screen.
   - Update **`consumePendingSharedAnime()`**:
     - Do **NOT** clear `AnimeShareCodec.pendingSharedAnimeToOpen` while `isCheckingAccess` is `true` OR while `_uiState.value.hasAccess && _uiState.value.sites.isEmpty()`! Wait until sites finish loading (unless `boot()` finished with an empty site list or error, in which case fall back to synthetic `AnimeSiteDto`).
     - Once ready, atomically pop `pending`, set `activeTab = AnimeHubTab.BROWSE`, update `selectedSiteKey` to the resolved site's `siteKey` (if present in `sites`), and immediately call:
       ```kotlin
       openDetail(
         siteKey = resolvedSite.siteKey,
         url = pending.url,
         fallbackTitle = pending.title,
         fallbackPoster = pending.poster,
         siteOverride = resolvedSite,
       )
       ```
   - Call `consumePendingSharedAnime()` directly inside **`boot()`** right after `sites` are populated in `_uiState` (so even without Compose recomposition timing luck, the shared anime opens instantaneously!).
   - Also keep a lightweight 5-minute in-memory timestamp (`lastMetaSyncMs`) in `AnimeHubViewModel` so reopening `AnimeHomeScreen` within 5 minutes skips redundant `repo.getAnimeAccess()` / `repo.getAnimeSites()` server calls (unless `forceRefresh = true`), reducing main-host hits to near-zero while still immediately calling `consumePendingSharedAnime()`.
2. **`app/src/main/java/com/example/ui/screens/AnimeHomeScreen.kt`**:
   - Replace `LaunchedEffect(state.hasAccess)` with:
     ```kotlin
     LaunchedEffect(state.hasAccess, state.isCheckingAccess, state.sites.size) {
       if (state.hasAccess && !state.isCheckingAccess) {
         viewModel.consumePendingSharedAnime()
       }
     }
     ```
   - Also add a `DisposableEffect(Unit)` or `LaunchedEffect(Unit)` check: when `AnimeHomeScreen` enters composition and `state.hasAccess && state.sites.isNotEmpty()`, immediately call `viewModel.consumePendingSharedAnime()` (handles returning from chat to an already-booted `AnimeHubViewModel`).
   - Make sure pressing Back inside `AnimeDetailOverlay` when opened from a shared chat card cleanly closes the overlay (and if background list for `selectedSiteKey` was not loaded yet, trigger `loadSiteContent(...)` silently so the user sees a populated catalog, never a blank screen).

---

## PART 2 — FULL AUDIT & FIXES FOR ALL 7 ANIME SITES (v3.18.1 Live-Verified Parity)

Update **`AnimeSiteHelpers.kt`**, **`OnDeviceAnimeParsers.kt`**, and **`OnDeviceAnimeEngine.kt`** with every live-verified fix below:

### 1. 🔥 Animex (`animex.ing`) — Poster/Title Mismatch Fix, Dedicated List Parser, Genre 404 Fix
- **Root cause of poster/title mismatch & wrong detail poster:**
  - Currently `parseList` routes `animex` to `parseGenericWpList`, whose loose selector (`article, .post, .item, .movie-item, .anime-card, .card, .entry`) can match outer wrapper `<article>` containers that contain nested `<article>` related-anime cards, mixing the outer poster with an inner card's title/URL!
  - On `animex.ing` single-anime detail pages, the anime's own cover image is **`img.postimgf` inside `.imgpost`** (and `meta[property="og:image"]`) — it does **NOT** have class `wp-post-image`! All `img.wp-post-image` elements on detail pages belong to **related/similar anime cards below**.
- **Required changes:**
  - Add a dedicated **`parseAnimexList(site: AnimeSiteDto, html: String, page: Int, isSearch: Boolean)`** in `OnDeviceAnimeParsers.kt` (stop sending `animex` to `parseGenericWpList`):
    - Select ONLY standalone anime cards with NO nested `<article>`:
      ```kotlin
      var cards = doc.select("""article.type-anime, article[id^="post-"]""").filter { it.selectFirst("article") == null }
      if (cards.isEmpty()) cards = doc.select("article").filter { it.selectFirst("article") == null }
      ```
    - Find the card's `/anime/<slug>/` link (skip `/anime/page/` and `/anime/feed/`).
    - Scope poster & title extraction to `val scopeEl = if (link.selectFirst("img") != null) link else card` (on `animex.ing`, both `<img>` and `<h2 class="entry-title">` sit inside the card's single `<a>`, making poster-to-title mismatch structurally impossible!).
    - Extract `poster` checking `data-lazy-src`, `data-src`, `data-original`, `src` (ignoring `data:image/svg+xml` lazy placeholders!).
    - Extract title from `scopeEl.selectFirst("h2.entry-title, h2, h3, h4")` → fallback `img.attr("alt")` → fallback `link.attr("title")` → fallback decoded URL slug.
    - Extract MAL rating from `.sjmrate`, episode badge from `.ghesmatd .epsse`, sub badge from `.subttt .epsse`, genres from `a[href*="/genrea/"]`.
  - In **`parseAnimexDetail`**:
    - Poster priority:
      1. `doc.selectFirst(".imgpost img, img.postimgf")` (reading `data-lazy-src` / `data-src` / `src`, skipping `data:image/`)
      2. `meta[property="og:image"]`
      3. Never select `img.wp-post-image` inside related/nested `<article>` cards!
  - In **`AnimeSiteHelpers.kt`** (`ANIMEX_PERSIAN_GENRES` line 55):
    - Fix 404 genre slug: change `"supernatural" to "ماوراءطبیعی"` → **`"supernatural" to "ماورا-طبیعی"`** (live-verified on `animex.ing`: 20 items). Keep `"shounen" to "پسرانه"` (live-verified: 20 items).

### 2. 🎬 F2MTV (`www.f2mtv.top` & Mirrors) — Dec 2026 `#downloads .fdl` Engine
- **Problem in `v4.7.1`:** `parseF2mtvDetail()` only handles the legacy `.download-season` / `.download-list` markup. Since Dec 2026, `f2mtv.top` switched to the new **`#downloads .fdl`** box where series episodes are stored inside a `<script type="application/json">` tuple block and movie downloads use `.fdl-tab` / `.fdl-list` / `section.fdl-q` / `.fdl-row`!
- **Required changes in `OnDeviceAnimeParsers.kt` (`parseF2mtvDetail`):**
  - **Add Layer 0 (`#downloads .fdl` parser) BEFORE legacy Layers 1–3:**
    - **Series JSON parser:** Look for `<script type="application/json">` inside `#downloads .fdl` (or any `.fdl` container). Parse JSON containing:
      - `bases`: object mapping `baseKey` → CDN base URL (e.g. `https://bnrhd3fvb374s4bkwzxm54xf.abrtech.top/pnot/...`).
      - `seasons`: array of season objects (`num` / `season`, `title`, `qualities[]` where each quality has `label` / `quality`, `encoder`, `edition` / `dub` / `sub`, and `items[]`).
      - Each tuple in `items[]`: `[epFrom, epTo, flag, sizeMB, durationMin, baseKey, relPath, playitId]`.
      - Construct direct URL by joining `bases[baseKey]` + `relPath` (normalized with single slash) and **appending `?v=<playitId>`** (or `&v=<playitId>`) whenever `playitId > 0` and URL lacks `[?&]v=` — this CDN verification token is required for direct downloads on `*.abrtech.top`!
      - Convert `sizeMB` cleanly (`>= 1024` → `X.XX گیگابایت`, else `N مگابایت` / `MB` / `GB`).
      - Label ranges cleanly (`epTo > epFrom` → `قسمت X تا Y`, else `قسمت X`).
    - **Movies `.fdl` DOM parser:** For `.fdl-list` / `section.fdl-q` / `.fdl-row` blocks:
      - Detect edition from parent tab/panel (`.fdl-tab`, `data-tab`, panel heading: `دوبله فارسی` / `زیرنویس فارسی چسبیده` / `زبان اصلی`).
      - Read quality, encoder, and file size from `.fdl-qh` / `.fdl-q-meta` / `.fdl-row`.
      - Extract direct download links from `a[download][href]`, `a.fdl-btn[href]`, `a[href*=".mkv"]`, `a[href*=".mp4"]` — **strictly skipping** `.require-login`, `?playit=`, `/profile/`, and any trailer URL!
  - **Strengthen Trailer Filter:** Also reject `_Trailer.mp4`, `.t.mp4`, `/trailers/`, and anything inside `<video>` or trailer containers.
  - **Bot-Challenge Guard (Anubis / Cloudflare):** If `html.length < 40_000` and contains `id="anubis_challenge"`, `anubis-main`, `cf-browser-verification`, or `<title>Just a moment...</title>`:
    - Do **NOT** cache this response in `detailCache` or disk cache!
    - Show a clear notice (`«سایت F2MTV در این لحظه چالش امنیتی موقت نمایش داد — چند ثانیه بعد روی تازه‌سازی بزنید یا صفحه اصلی منبع را باز کنید.»`), and **NEVER** emit a false "login required" message!
  - **Poster safety in `parseF2mtvDetail`:** Check `figure.entry-cover img` inside main article first, then `meta[property="og:image"]` (skipping related/sidebar images).

### 3. 🥷 Anime-Ninja (`watch.anime-ninja.org`) — Live `/api/search` + Native ExoPlayer Guest Key HLS Playback
- **Fix Search 404 (`AnimeSiteHelpers.kt:190` + `OnDeviceAnimeParsers.kt`):**
  - Change `buildSearchUrl` for `anime_ninja` from `$base/search?q=$q` (which returns `404`!) to **`$base/api/search?q=$q`**.
  - Add **`parseAnimeNinjaSearchJson(site: AnimeSiteDto, jsonText: String)`** in `OnDeviceAnimeParsers.kt` to parse `{"data": [{ "public_id", "en_slug", "title", "cover_image", "episodes", "format", ... }]}`:
    - Series URL: `"$base/watch/$publicId/$enSlug"`
    - Poster: `cover_image` (AniList URL — automatically works with `AnimePosterImage` Photon fallback!)
    - Badge: `"${toPersianDigits(episodes)} قسمت"` (or `"سینمایی"` if `format == "MOVIE"`).
  - In `OnDeviceAnimeParsers.parseList(...)`: when `site.siteKey == "anime_ninja"` and trimmed response starts with `{` or `[`, call `parseAnimeNinjaSearchJson`.
- **Add Shared-Parent Guard in `parseAnimeNinjaList`:** If an anchor's card container holds multiple distinct `/watch/{code}/{slug}` links, extract title & poster strictly from `a` itself so posters and titles never mix.
- **Native ExoPlayer Playback for Guest Key-Protected HLS (`animeninja-key://0`) — NO bypass, official guest API only:**
  - In `OnDeviceAnimeEngine.kt`:
    - Extend `ResolvedNinjaStream` with:
      ```kotlin
      data class ResolvedNinjaStream(
        val m3u8Url: String,
        val subtitleUrl: String = "",
        val directMp4Url: String = "",
        val keyProtected: Boolean = false,
        val playbackAccess: String = "full", // "full" | "preview" | "locked"
        val guestKeyBytes: Map<Int, ByteArray> = emptyMap(), // e.g., 0 -> 16-byte AES-128 key from /api/vod-key
      )
      ```
    - Extract `videoUuid` from `/stream/([0-9a-f-]{36})/master.m3u8` and `origin` from `watchUrl` (e.g. `https://watch.anime-ninja.org`).
    - When `keyProtected == true` and `videoUuid.isNotBlank()`:
      1. Call standard guest endpoint `GET $origin/api/vod/$videoUuid/key-tokens` with `Referer: $watchUrl` and `Accept: application/json`.
      2. Parse `keys` (JSON array of token strings, e.g. `keys[0]`) and `playback_access` (e.g. `"preview"`).
      3. For each returned guest token at index `i`, fetch the 16-byte binary key from `GET $origin/api/vod-key?t=${URLEncoder.encode(token, "UTF-8")}` with `Referer: $watchUrl`; if HTTP 200 and `bytes.size == 16`, store `guestKeyBytes[i] = bytes`.
      4. Do **NOT** attempt to bypass member-only keys (`keys[1]` if not returned to guests).
  - In **`AnimeHubViewModel.kt` (`openNativePlayer`)**:
    - If `!playableUrl.isNullOrBlank() && (!isKeyProtected || resolved.guestKeyBytes.isNotEmpty())`, launch **`AnimeVideoPlayerDialog`** natively with `guestKeyBytes = resolved.guestKeyBytes` and `playbackAccess = resolved.playbackAccess`!
    - Only fall back to `KeyProtectedNinjaInfo` dialog when `playableUrl.isNullOrBlank()` OR (`isKeyProtected && resolved.guestKeyBytes.isEmpty()`).
  - In **`AnimeVideoPlayerDialog.kt`**:
    - Accept `guestKeyBytes: Map<Int, ByteArray> = emptyMap()` and `playbackAccess: String = "full"`.
    - Wrap `httpFactory` in a small custom `DataSource.Factory` (`AnimeNinjaKeyAwareDataSource`) that intercepts URIs with scheme **`animeninja-key`**:
      - Parse key index `uri.host?.toIntOrNull()` (e.g. `animeninja-key://0` → `0`).
      - If `guestKeyBytes[idx]` exists (16 bytes), delegate `open/read/close` to Media3's `ByteArrayDataSource(keyBytes)` so ExoPlayer decrypts AES-128 HLS segments natively with full Persian `.vtt` subtitles!
      - If `guestKeyBytes[idx]` is missing (e.g. reaching segment boundary `animeninja-key://1` for member-only second half), throw a clean custom `IOException("MEMBER_KEY_REQUIRED")` and show an in-player friendly banner/card: *«پخش مهمان تا نیمه قسمت در دسترس است — برای ادامه می‌توانید ویدیو را در مرورگر باز کنید یا در Animster / Animex / AnimeNub جست‌وجو کنید»* with 1-tap action buttons.
    - When `playbackAccess == "preview"`, show a subtle non-intrusive pill in the player top bar: `پیش‌نمایش مهمان (تا نیمه قسمت)`.
  - Preserve portrait list poster in `openDetail()` when `anime_ninja` detail `og:image` is a wide `/banner/` image (`detail.poster.contains("/banner/")`).

### 4. ⚡ HexDL (`hexdl.com`) — Live Search Fix, Archive Path Fix, Vertical Poster
- **Fix Broken Search (`AnimeSiteHelpers.kt`):** `https://hexdl.com/?s=...` redirects to the homepage and returns 31 unrelated movies (Harry Potter, etc.).
  - Update `buildSearchUrl` for `hexdl`:
    ```kotlin
    "hexdl" -> "$base/wp-json/wp/v2/posts?search=$q&per_page=20&page=$safePage&_embed"
    ```
- **Fix List URL (`AnimeSiteHelpers.kt:153`):** Instead of hardcoding `$base/anime/` for `hexdl`, respect `site.listPath` defaulting to `/category/anime/` (`$base/category/anime/` and `$base/category/anime/page/$safePage/`).
- **Add shared `parseWpJsonList(site, jsonText, page)` in `OnDeviceAnimeParsers.kt`** for both `hexdl` and `zardfilm`:
  - Parse each WP REST post object: `title.rendered` (HTML-unescaped + `cleanTitle`), `link`, `_embedded["wp:featuredmedia"][0]["source_url"]` (fallback `yoast_head_json.og_image[0].url`), `excerpt.rendered`, and `wp:term` genres.
  - Because title, URL, and featured poster come from the exact same JSON post object, poster/title mismatch is 0%.
- **Poster in `parseHexdlDetail`:** Keep `meta[property="og:image"]` as Priority 1 (vertical `...-poster.jpg`, NOT the wide horizontal `...-wallpaper.jpg`!).

### 5. 💛 ZardFilm (`zardfilm.in`) — Correct Archive Path + Seamless WP-JSON Fallback
- **Fix List URL (`AnimeSiteHelpers.kt:153`):** Respect `site.listPath` (`/series/category/anime/`) instead of hardcoding `$base/anime/`.
- **Fix Search URL (`AnimeSiteHelpers.kt`):** Use `"$base/wp-json/wp/v2/posts?categories=46675,48&search=$q&per_page=20&page=$safePage&_embed"` (works reliably both with and without VPN!).
- **Automatic HTTP 451 fallback in `OnDeviceAnimeEngine.fetchList`:** If HTML fetch for `zardfilm` fails with HTTP 451 (user left VPN ON), automatically retry `$base/wp-json/wp/v2/posts?categories=46675,48&per_page=20&page=$page&_embed` and parse via `parseWpJsonList`!

### 6. 🌟 AnimeNub (`animenub.ir`) — Clean Titles, Safe Detail Poster, Per-Episode Online Streams
- **Clean Titles (`AnimeSiteHelpers.cleanTitle`):** Strip typo prefix `"دانلود انمیه "` and bare `"دانلود "` prefix (e.g. `"دانلود انمیه Naruto: Shippuuden"` → `"Naruto: Shippuuden"`, `"دانلود Naruto"` → `"Naruto"`). Also HTML-unescape entities (`&#8217;`, `&#8211;`, `&amp;`, etc.).
- **Safe Detail Poster (`parseAnimenubDetail`):** When falling back to `img.wp-post-image`, skip any image inside `header, nav, footer, aside, .sidebar, .related, .related-posts, .similar, .comments`.
- **Auto-attach per-episode `/playonline` streams:** If the page contains a `playonline?id={ID}` link and `.mkv` downloads were found, attach a clean `AnimeStreamLink` (`$base/playonline?id=$id&season=${dl.season}&ep=${dl.episode}`) for each episode that doesn't already have one.

### 7. 🌀 Animster (`animster.ir` / `animster.com`) + Generic WP Safety Guard
- Respect `site.baseUrl` dynamically (handles domain updates from Admin Panel without app rebuild).
- In **`parseGenericWpList`**:
  - Skip cards containing nested `<article>` elements.
  - **Shared-parent guard:** If `card` contains more than 1 distinct content link, scope `img` and `title` strictly to `link` itself so a wrapper `<div>` can NEVER mix poster A with title B!
  - Skip `data:image/` SVG placeholders in `img` attribute lookup (`data-lazy-src` → `data-src` → `data-original` → `src`).

---

## PART 3 — 2-TIER ON-DEVICE CACHE (RAM + DISK) & IN-FLIGHT REQUEST DEDUPLICATION

Upgrade **`app/src/main/java/com/example/data/anime/OnDeviceAnimeEngine.kt`**:
1. **Increase RAM `LruCache` TTLs:**
   - `LIST_CACHE_TTL_MS = 20L * 60L * 1000L` (20 minutes — up from 4 min)
   - `DETAIL_CACHE_TTL_MS = 60L * 60L * 1000L` (60 minutes — up from 10 min)
   - Increase `listCache` capacity to `40` and `detailCache` capacity to `35`.
2. **Add Tier-2 Lightweight Disk Cache (`init(context: Context)` called from `CardinalApplication.onCreate()`):**
   - Persist serialized `AnimeListResult` and `AnimeDetailResult` JSON payloads into `File(context.cacheDir, "cardinal_anime_cache_v48")` (keyed by SHA-256 hash of cache key, storing `{ts, data}`).
   - Enforce a max cap of **60 files** (evict oldest by `lastModified()` on write), skip entries `> 250 KB`, and **never** persist error results, empty lists, or bot-challenge detail pages.
   - `clearCache()` wipes both RAM `LruCache` and the disk cache directory (triggered when the user taps the Refresh `↻` button in Anime Home or Detail).
   - Because disk cache uses `cardinal_anime_cache_v48`, any stale/wrongly-cached posters from `v4.7.1` are automatically bypassed on upgrade!
3. **Add In-Flight Request Coalescing (`ConcurrentHashMap<String, Deferred<...>>`):**
   - Deduplicate concurrent identical calls to `fetchList`, `searchSite`, and `fetchDetail` so double-taps or parallel triggers issue only **1** HTTP request.
4. **Prevent Race Conditions in `AnimeHubViewModel.kt`:**
   - Add monotonic sequence counters `listReqSeq` (for `loadSiteContent` & `submitSearch`) and `detailReqSeq` (for `openDetail` & `closeDetail`) so late-arriving responses from an earlier site/search/card are silently ignored.

---

## PART 4 — REDESIGNED EPISODE & QUALITY LAYOUT + UI POLISH (`AnimeDetailOverlay.kt` & `AnimeHomeScreen.kt`)

### Problems Fixed in `AnimeDetailOverlay.kt`
- **Eliminate duplicate buttons in the Hero:** In `v4.7.1`, Bookmark appeared **3 times** (TopBar, beside poster, Quick Action Bar) and Refresh appeared **2 times**!
  - **New Clean Hero Layout:**
    - **TopBar (4 clean elements):** `← Back` | Source pill badge (`🔥 Animex`, `🎬 F2MTV`, etc.) | `↗ Open Source` | `↻ Refresh`.
    - **Poster + Info Row:** Crisp `2:3` portrait poster (`124dp × 184dp`, rounded `16.dp`, subtle elevation) + Title (max 3 lines) + compact glass meta pills (`★ Rating`, `📅 Year`, `X فصل • Y قسمت`, top genre chips).
    - **Single Unified Primary Action Bar:** Full-weight red gradient **`▶ شروع تماشا`** (when a playable stream/video exists) + **`📤 اشتراک‌گذاری`** + **`♥` Bookmark toggle** (ONLY ONCE!).
- **Season + Edition (Dub/Sub) + Quality + Sort Controls:**
  - **Season Tabs:** Clean pill row (`فصل ۱ (۱۲)`, `فصل ۲ (۲۴)`...) with smooth visual active state.
  - **Filter & Sort Bar:**
    - Quality filter chips (`همه کیفیت‌ها`, `1080p`, `720p`, `480p`, `x265`, ...).
    - **Edition filter chips** (shown automatically when the active season has BOTH `دوبله` and `زیرنویس` links): `همه نسخه‌ها` | `🎙 دوبله فارسی` | `💬 زیرنویس فارسی`.
    - **Sort toggle chip** (shown when season has `>= 6` episodes): `⬆️ از قسمت ۱` ⇄ `⬇️ جدیدترین قسمت` (essential for long series like One Piece / Naruto!).
  - **Batch Copy Bar:** Keep the clean emerald horizontal bar (`📋 کپی دسته‌ای برای ADM / IDM`: `همه 1080p (۱۲)`, `همه 720p (۱۲)`, + `⚡ استخراج و کپی همه پوشه‌ها` for Animex).
- **Modern Structured Episode Cards (`AnimeEpisodeBucketCard`) — Replacing the Cluttered `FlowRow`:**
  - **Separate "Server Folders" Card (Animex `?dir=`):** Render unextracted `isDir` folders in their own neat amber-bordered card above episodes (`📁 پوشه‌های سرور — برای نمایش قسمت‌ها استخراج کنید`) with a 1-tap `⚡ استخراج قسمت‌ها` button so folder links never clutter numbered episodes.
  - **Clean Episode Card Structure (for each episode bucket):**
    - **Single-line Header (no duplicate episode label!):**
      - Left/Start: Either `16:9` episode thumbnail with corner episode pill (when thumbnail exists, e.g. Anime-Ninja) OR a sleek numbered square badge (`۰۱`, `۰۲`, `۱۲` in Persian digits, or `🎬` for movies/full release).
      - Center: Clean title (`قسمت ۱` or `نسخه سینمایی / کامل`) + concise subtitle summary (`۳ کیفیت • دوبله و زیرنویس` or `پخش آنلاین + دانلود مستقیم`).
      - End: 1-tap circular/pill **Quick Play (`▶`)** button that immediately plays the best stream or direct video for that episode.
    - **Aligned Quality Rows (instead of ragged wrapped `FlowRow` chips!):**
      - Group each episode's direct downloads & online streams into uniform horizontal rows inside the card, separated by subtle `0.5.dp` hairlines:
        - **Start side:** Color-coded Quality Pill (`1080p` indigo, `720p` emerald, `480p` amber, `x265` cyan, `VOD`/`HLS` red) + concise metadata tags (`دوبله فارسی` / `زیرنویس فارسی` / `BluRay` / encoder) + File Size (`340 MB`).
        - **End side:** Compact, perfectly aligned action buttons (`40dp–44dp` touch targets with `minimumInteractiveComponentSize()`):
          - **`▶` Play** (ExoPlayer native / guest-key HLS / Chrome Custom Tab for HexDL)
          - **`⬇` Download** (transforms cleanly in-place into progress ring + `%` + cancel `✕`, and after completion into `پخش آفلاین` + `ذخیره در گالری`)
          - **`📋` Copy URL**
      - **Auto-collapse for huge quality lists:** If an episode has `> 4` quality rows (common on F2MTV with multiple dub/sub encoders), show the top 3 rows by default + an inline toggle button `نمایش X کیفیت دیگر ▾` so scrolling stays ultra-fast and compact.
  - Preserve `CardinalApplication.effectiveLowRam` / `effectiveUltraLowEnd` optimizations (no heavy blur/shadow modifiers, stable `LazyColumn` keys).
- **Polish in `AnimeHomeScreen.kt`:**
  - Add clean shimmer/skeleton placeholder cards during `isLoadingItems && items.isEmpty()` (matching the 2-column grid & showcase layout) instead of a bare centered spinner.
  - Show a subtle subtitle badge under «کاردینال انیمه» in the TopBar: `⚡ استخراج روی گوشی • ۰٪ فشار روی هاست`.

---

## PART 5 — TESTS & VERIFICATION BEFORE FINISHING

1. Bump **`versionCode = 480`** and **`versionName = "4.8.0"`** in `app/build.gradle.kts`.
2. Add/update JVM unit tests in `app/src/test/java/com/example/...` covering:
   - **Shared Anime Card click flow:** `consumePendingSharedAnime()` does NOT drop pending card while `sites` is empty, resolves mirror domains (`f2mn.top` → `f2mtv`), and opens `selectedDetail` once `sites` load.
   - **Animex parser:** `parseAnimexList` skips nested wrapper `<article>` (0 poster/title mismatch) and `parseAnimexDetail` picks `img.postimgf` / `og:image` over related anime's `img.wp-post-image`.
   - **Animex genre slug:** `buildListUrl(animex, 1, "supernatural")` encodes `ماورا-طبیعی`.
   - **F2MTV Dec 2026 `fdl` parser:** series JSON tuple with `?v=<playitId>` token, movie `.fdl-tab`/`.fdl-row`, 0 trailers (`_Trailer.mp4`/`.t.mp4`), Anubis challenge returns 0 links + challenge notice (no false login error).
   - **Anime-Ninja:** `/api/search?q=` JSON parser + guest key-token `ResolvedNinjaStream` parsing.
   - **HexDL & ZardFilm:** `parseWpJsonList` extracts exact matching title/URL/poster; `parseHexdlDetail` selects vertical `og:image` poster; `cleanTitle` strips `"دانلود انمیه "` and `"دانلود "`.
   - **2-Tier cache & coalescing:** `OnDeviceAnimeEngine` disk cache round-trip and `clearCache()`.
3. Run `./gradlew testDebugUnitTest assembleDebug` and verify 100% green build with zero compile/test failures.
