package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private const val WEBVIEW_MOBILE_USER_AGENT =
  "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private const val WEBVIEW_DESKTOP_USER_AGENT =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private val BROWSER_EXTRA_HEADERS = mapOf(
  "Accept-Language" to "fa-IR,fa;q=0.9,en-US;q=0.8,en;q=0.7",
)

internal fun isSafeHttpUrl(url: String?): Boolean {
  if (url.isNullOrBlank()) return false
  val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return false
  val scheme = parsed.scheme?.lowercase() ?: return false
  return (scheme == "http" || scheme == "https") && !parsed.host.isNullOrBlank()
}

internal fun openInChromeCustomTab(context: Context, url: String): Boolean {
  val trimmed = url.trim()
  if (!isSafeHttpUrl(trimmed)) return false
  val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false

  val preferredPackages =
    listOf(
      "com.android.chrome",
      "com.chrome.beta",
      "com.chrome.dev",
      "com.brave.browser",
      "com.microsoft.emmx",
      "org.mozilla.firefox",
    )
  val customTabsPackage =
    runCatching {
      CustomTabsClient.getPackageName(context, preferredPackages, false)
        ?: CustomTabsClient.getPackageName(context, null)
    }.getOrNull() ?: return false

  return runCatching {
    val colorScheme =
      CustomTabColorSchemeParams.Builder()
        .setToolbarColor(0xFF0F172A.toInt())
        .setNavigationBarColor(0xFF000000.toInt())
        .build()
    val customTabsIntent =
      CustomTabsIntent.Builder()
        .setDefaultColorSchemeParams(colorScheme)
        .setShowTitle(true)
        .setUrlBarHidingEnabled(true)
        .setShareState(CustomTabsIntent.SHARE_STATE_ON)
        .setInstantAppsEnabled(false)
        .build()
    customTabsIntent.intent.setPackage(customTabsPackage)
    if (context !is Activity) {
      customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    customTabsIntent.launchUrl(context, uri)
    true
  }.getOrDefault(false)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CardinalMediaWebViewDialog(
  url: String,
  title: String,
  onDismiss: () -> Unit,
  onStartDownload: (() -> Unit)? = null,
  refererUrl: String = "",
  onDownloadIntercepted: ((downloadUrl: String, suggestedName: String?, mimeType: String?) -> Unit)? = null,
) {
  val context = LocalContext.current
  val safeUrl = remember(url) { url.trim().takeIf { isSafeHttpUrl(it) } }
  val loadHeaders = remember(refererUrl) {
    if (refererUrl.startsWith("http", ignoreCase = true)) {
      BROWSER_EXTRA_HEADERS + ("Referer" to refererUrl.trim())
    } else {
      BROWSER_EXTRA_HEADERS
    }
  }
  val hostLabel = remember(safeUrl) {
    safeUrl?.let { runCatching { Uri.parse(it).host?.removePrefix("www.") }.getOrNull() }.orEmpty()
  }

  var loadProgress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(safeUrl != null) }
  var loadError by remember { mutableStateOf<String?>(if (safeUrl == null) "آدرس قابل نمایش در حالت وب نیست." else null) }
  var isDesktopMode by remember { mutableStateOf(false) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var customFullscreenView by remember { mutableStateOf<View?>(null) }
  var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

  fun openInExternalBrowser() {
    val target = safeUrl ?: return
    if (!openInChromeCustomTab(context, target)) {
      runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
      }
    }
  }

  val lifecycleOwner = LocalLifecycleOwner.current

  fun destroyWebViewOnce(wv: WebView?) {
    if (wv == null) return
    if (webViewRef === wv) webViewRef = null
    runCatching {
      wv.stopLoading()
      wv.onPause()
      wv.setDownloadListener(null)
      wv.webChromeClient = null
      wv.webViewClient = WebViewClient()
      wv.loadUrl("about:blank")
      (wv.parent as? ViewGroup)?.removeView(wv)
      wv.destroy()
    }
  }

  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, event ->
      val wv = webViewRef ?: return@LifecycleEventObserver
      when (event) {
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> runCatching { wv.onPause() }
        Lifecycle.Event.ON_RESUME -> runCatching { wv.onResume() }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(obs)
      runCatching { customViewCallback?.onCustomViewHidden() }
      customFullscreenView = null
      customViewCallback = null
      runCatching { CookieManager.getInstance().flush() }
      destroyWebViewOnce(webViewRef)
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .background(Color.Black)
          .systemBarsPadding()
          .testTag("cardinal_media_webview_dialog"),
    ) {
      if (safeUrl != null) {
        Column(modifier = Modifier.fillMaxSize()) {
          Surface(
            color = Color(0xFF0F172A),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("webview_close_btn"),
              ) {
                Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
              }
              Column(
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
              ) {
                Text(
                  text = title.ifBlank { "نمایش در حالت وب" },
                  color = Color.White,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (hostLabel.isNotBlank()) {
                  Text(
                    text = hostLabel,
                    color = Color.White.copy(alpha = 0.65f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              IconButton(
                onClick = {
                  val nextDesktop = !isDesktopMode
                  isDesktopMode = nextDesktop
                  loadError = null
                  isLoading = true
                  webViewRef?.let { wv ->
                    wv.settings.userAgentString =
                      if (nextDesktop) WEBVIEW_DESKTOP_USER_AGENT else WEBVIEW_MOBILE_USER_AGENT
                    wv.settings.useWideViewPort = true
                    wv.settings.loadWithOverviewMode = true
                    wv.loadUrl(wv.url?.takeIf { isSafeHttpUrl(it) } ?: safeUrl, loadHeaders)
                  }
                },
                modifier = Modifier.testTag("webview_ua_toggle_btn"),
              ) {
                Icon(
                  imageVector = if (isDesktopMode) Icons.Rounded.Smartphone else Icons.Rounded.DesktopWindows,
                  contentDescription = if (isDesktopMode) "حالت موبایل" else "حالت دسکتاپ",
                  tint = Color.White,
                )
              }
              IconButton(
                onClick = {
                  loadError = null
                  isLoading = true
                  webViewRef?.reload()
                },
                modifier = Modifier.testTag("webview_refresh_btn"),
              ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "بارگذاری مجدد", tint = Color.White)
              }
              if (onStartDownload != null) {
                IconButton(
                  onClick = onStartDownload,
                  modifier = Modifier.testTag("webview_download_btn"),
                ) {
                  Icon(Icons.Rounded.Download, contentDescription = "دانلود", tint = Color.White)
                }
              }
              IconButton(
                onClick = { openInExternalBrowser() },
                modifier = Modifier.testTag("webview_open_external_btn"),
              ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = "باز کردن در مرورگر", tint = Color.White)
              }
            }
          }

          if (isLoading && loadProgress in 1..99) {
            LinearProgressIndicator(
              progress = { loadProgress / 100f },
              color = Color(0xFF38BDF8),
              trackColor = Color.White.copy(alpha = 0.14f),
              modifier = Modifier.fillMaxWidth().height(2.5.dp),
            )
          }

          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
              modifier = Modifier.fillMaxSize(),
              factory = { ctx ->
                WebView(ctx).apply {
                  setBackgroundColor(AndroidColor.BLACK)
                  runCatching {
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)
                  }
                  settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = false
                    allowContentAccess = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = WEBVIEW_MOBILE_USER_AGENT
                  }
                  setDownloadListener { dlUrl, _, contentDisposition, mimeType, _ ->
                    val cleanDl = dlUrl.orEmpty().trim()
                    if (cleanDl.startsWith("http", ignoreCase = true) && onDownloadIntercepted != null) {
                      val guessed = runCatching {
                        URLUtil.guessFileName(cleanDl, contentDisposition, mimeType)
                      }.getOrNull()
                      onDownloadIntercepted(cleanDl, guessed, mimeType)
                    } else {
                      onStartDownload?.invoke()
                    }
                  }
                  webChromeClient =
                    object : WebChromeClient() {
                      override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        loadProgress = newProgress
                        isLoading = newProgress < 100
                      }

                      override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        if (view == null) {
                          callback?.onCustomViewHidden()
                          return
                        }
                        if (customFullscreenView != null) {
                          callback?.onCustomViewHidden()
                          return
                        }
                        customFullscreenView = view
                        customViewCallback = callback
                      }

                      override fun onHideCustomView() {
                        customFullscreenView = null
                        runCatching { customViewCallback?.onCustomViewHidden() }
                        customViewCallback = null
                      }
                    }
                  webViewClient =
                    object : WebViewClient() {
                      override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                      ): Boolean {
                        val reqUrl = request?.url?.toString()
                        // Strictly allow only http/https navigation inside the WebView
                        return !isSafeHttpUrl(reqUrl)
                      }

                      override fun onPageFinished(view: WebView?, url: String?) {
                        isLoading = false
                        runCatching { CookieManager.getInstance().flush() }
                      }

                      override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                      ) {
                        if (request?.isForMainFrame == true) {
                          isLoading = false
                          loadError = "بارگذاری صفحه با خطا مواجه شد. اتصال اینترنت را بررسی کنید."
                        }
                      }
                    }
                  webViewRef = this
                  loadUrl(safeUrl, loadHeaders)
                }
              },
              onRelease = { view ->
                runCatching {
                  customFullscreenView = null
                  customViewCallback?.onCustomViewHidden()
                  customViewCallback = null
                }
                destroyWebViewOnce(view)
              },
            )

            loadError?.let { msg ->
              Surface(
                color = Color.Black.copy(alpha = 0.86f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
              ) {
                Column(
                  modifier = Modifier.padding(20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = Color(0xFFFCA5A5),
                    modifier = Modifier.size(34.dp),
                  )
                  Text(
                    text = msg,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                  )
                  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                      onClick = {
                        loadError = null
                        isLoading = true
                        webViewRef?.loadUrl(safeUrl, loadHeaders)
                      },
                      modifier = Modifier.testTag("webview_retry_btn"),
                    ) {
                      Text("تلاش مجدد")
                    }
                    OutlinedButton(
                      onClick = { openInExternalBrowser() },
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                      border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    ) {
                      Text("مرورگر گوشی")
                    }
                  }
                }
              }
            }
          }
        }
      } else {
        Column(
          modifier = Modifier.align(Alignment.Center).padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = Color(0xFFFCA5A5),
            modifier = Modifier.size(36.dp),
          )
          Text(
            text = loadError ?: "آدرس نامعتبر است.",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
          )
          Button(onClick = onDismiss) {
            Text("بستن")
          }
        }
      }

      customFullscreenView?.let { fsView ->
        AndroidView(
          modifier = Modifier.fillMaxSize().background(Color.Black),
          factory = { ctx ->
            FrameLayout(ctx).apply {
              (fsView.parent as? ViewGroup)?.removeView(fsView)
              addView(
                fsView,
                FrameLayout.LayoutParams(
                  ViewGroup.LayoutParams.MATCH_PARENT,
                  ViewGroup.LayoutParams.MATCH_PARENT,
                ),
              )
            }
          },
          onRelease = { frame ->
            frame.removeAllViews()
          },
        )
      }
    }
  }
}
