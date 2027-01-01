package com.example.ai.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class HushyarCredentials(
  val session: String,
  val tourist: String,
  val createdAt: Long,
)

/**
 * Stores PolyBuzz session & tourist tokens encrypted with AndroidKeyStore AES-256-GCM.
 * Never logs session, tourist, or Cookie values, and never falls back to plaintext storage.
 */
class HushyarSecureTokenStore(context: Context) {

  private val prefs =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  @Volatile private var cached: HushyarCredentials? = null
  @Volatile private var cacheLoaded = false

  fun save(credentials: HushyarCredentials): Boolean {
    val cleanSession = credentials.session.trim()
    val cleanTourist = credentials.tourist.trim()
    if (cleanSession.isEmpty() || cleanTourist.isEmpty()) return false
    return runCatching {
      val encSession = encrypt(cleanSession)
      val encTourist = encrypt(cleanTourist)
      prefs.edit()
        .putString(KEY_SESSION_CT, encSession.ciphertext)
        .putString(KEY_SESSION_IV, encSession.iv)
        .putString(KEY_TOURIST_CT, encTourist.ciphertext)
        .putString(KEY_TOURIST_IV, encTourist.iv)
        .putLong(KEY_CREATED_AT, credentials.createdAt)
        .apply()
      cached = credentials.copy(session = cleanSession, tourist = cleanTourist)
      cacheLoaded = true
      true
    }.getOrDefault(false)
  }

  fun load(): HushyarCredentials? {
    if (cacheLoaded) return cached
    synchronized(this) {
      if (cacheLoaded) return cached
      val loaded = runCatching {
        val sCt = prefs.getString(KEY_SESSION_CT, null) ?: return@runCatching null
        val sIv = prefs.getString(KEY_SESSION_IV, null) ?: return@runCatching null
        val tCt = prefs.getString(KEY_TOURIST_CT, null) ?: return@runCatching null
        val tIv = prefs.getString(KEY_TOURIST_IV, null) ?: return@runCatching null
        val createdAt = prefs.getLong(KEY_CREATED_AT, 0L)
        val session = decrypt(EncryptedPayload(sCt, sIv)).trim()
        val tourist = decrypt(EncryptedPayload(tCt, tIv)).trim()
        if (session.isEmpty() || tourist.isEmpty()) null
        else HushyarCredentials(session = session, tourist = tourist, createdAt = createdAt)
      }.getOrNull()
      cached = loaded
      cacheLoaded = true
      return loaded
    }
  }

  fun clear() {
    synchronized(this) {
      cached = null
      cacheLoaded = true
      prefs.edit().clear().apply()
    }
  }

  fun hasCredentials(): Boolean = load() != null

  private data class EncryptedPayload(val ciphertext: String, val iv: String)

  private fun getOrCreateKey(): SecretKey {
    val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing
    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
        KEY_ALIAS,
        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
      )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun encrypt(plaintext: String): EncryptedPayload {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
    val ivBytes = cipher.iv
    val ctBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
    return EncryptedPayload(
      ciphertext = Base64.encodeToString(ctBytes, Base64.NO_WRAP),
      iv = Base64.encodeToString(ivBytes, Base64.NO_WRAP),
    )
  }

  private fun decrypt(payload: EncryptedPayload): String {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    val ivBytes = Base64.decode(payload.iv, Base64.NO_WRAP)
    val ctBytes = Base64.decode(payload.ciphertext, Base64.NO_WRAP)
    val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, ivBytes)
    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
    return String(cipher.doFinal(ctBytes), Charsets.UTF_8)
  }

  companion object {
    const val PREFS_NAME = "hushyar_ai_secure_prefs"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "cardinal_hushyar_token_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128

    private const val KEY_SESSION_CT = "s_ct"
    private const val KEY_SESSION_IV = "s_iv"
    private const val KEY_TOURIST_CT = "t_ct"
    private const val KEY_TOURIST_IV = "t_iv"
    private const val KEY_CREATED_AT = "c_at"
  }
}
