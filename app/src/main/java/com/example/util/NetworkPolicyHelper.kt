package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DownloadPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CardinalNetworkType {
  WIFI,
  MOBILE,
  OFFLINE,
}

object NetworkPolicyHelper {
  private val registerLock = Any()
  @Volatile private var isCallbackRegistered = false
  private val _networkTypeFlow = MutableStateFlow(CardinalNetworkType.OFFLINE)
  private val networkTypeReadOnlyFlow: StateFlow<CardinalNetworkType> = _networkTypeFlow.asStateFlow()

  fun networkTypeFlow(context: Context): StateFlow<CardinalNetworkType> {
    ensureCallbackRegistered(context.applicationContext)
    return networkTypeReadOnlyFlow
  }

  private fun ensureCallbackRegistered(appContext: Context) {
    if (isCallbackRegistered) return
    synchronized(registerLock) {
      if (isCallbackRegistered) return
      _networkTypeFlow.value = currentNetworkType(appContext)
      val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      if (cm != null) {
        val callback = object : ConnectivityManager.NetworkCallback() {
          override fun onAvailable(network: Network) {
            _networkTypeFlow.value = currentNetworkType(appContext)
          }

          override fun onLost(network: Network) {
            _networkTypeFlow.value = currentNetworkType(appContext)
          }

          override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _networkTypeFlow.value = currentNetworkType(appContext)
          }
        }
        val registered = runCatching {
          val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
          cm.registerNetworkCallback(req, callback)
          true
        }.getOrDefault(false)
        if (registered) {
          isCallbackRegistered = true
        }
      }
    }
  }

  fun currentNetworkType(context: Context): CardinalNetworkType {
    return runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return CardinalNetworkType.OFFLINE
      val active = cm.activeNetwork ?: return CardinalNetworkType.OFFLINE
      val caps = cm.getNetworkCapabilities(active) ?: return CardinalNetworkType.OFFLINE
      if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
        return CardinalNetworkType.OFFLINE
      }
      when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
          caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> {
          if (cm.isActiveNetworkMetered) CardinalNetworkType.MOBILE else CardinalNetworkType.WIFI
        }
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
          caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> CardinalNetworkType.MOBILE
        cm.isActiveNetworkMetered -> CardinalNetworkType.MOBILE
        else -> CardinalNetworkType.WIFI
      }
    }.getOrDefault(CardinalNetworkType.OFFLINE)
  }

  private fun withinMaxSize(sizeBytes: Long?, maxMb: Int): Boolean {
    val sz = sizeBytes ?: return true
    if (sz <= 0L) return true
    val limitBytes = maxMb.coerceIn(1, 200).toLong() * 1024L * 1024L
    return sz <= limitBytes
  }

  fun shouldAutoDownloadImage(
    prefs: DownloadPreferences,
    networkType: CardinalNetworkType,
    sizeBytes: Long? = null,
  ): Boolean {
    if (!withinMaxSize(sizeBytes, prefs.autoDownloadMaxMb)) return false
    return when (networkType) {
      CardinalNetworkType.WIFI -> prefs.autoDownloadImagesWifi
      CardinalNetworkType.MOBILE -> prefs.autoDownloadMobileData
      CardinalNetworkType.OFFLINE -> false
    }
  }

  fun shouldAutoDownloadVoice(
    prefs: DownloadPreferences,
    networkType: CardinalNetworkType,
    sizeBytes: Long? = null,
  ): Boolean {
    if (!withinMaxSize(sizeBytes, prefs.autoDownloadMaxMb)) return false
    return when (networkType) {
      CardinalNetworkType.WIFI -> prefs.autoDownloadVoiceWifi
      CardinalNetworkType.MOBILE -> prefs.autoDownloadMobileData
      CardinalNetworkType.OFFLINE -> false
    }
  }

  fun shouldPrefetchMedia(
    prefs: DownloadPreferences,
    networkType: CardinalNetworkType,
    isWifiAllowed: Boolean = prefs.autoDownloadImagesWifi,
  ): Boolean {
    return when (networkType) {
      CardinalNetworkType.WIFI -> isWifiAllowed
      CardinalNetworkType.MOBILE -> prefs.autoDownloadMobileData
      CardinalNetworkType.OFFLINE -> false
    }
  }
}

@Composable
fun rememberCardinalNetworkType(): State<CardinalNetworkType> {
  val context = LocalContext.current.applicationContext
  return NetworkPolicyHelper.networkTypeFlow(context).collectAsStateWithLifecycle()
}
