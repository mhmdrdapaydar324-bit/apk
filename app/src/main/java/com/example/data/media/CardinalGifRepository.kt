package com.example.data.media

import android.content.Context
import androidx.compose.runtime.Immutable
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class GifItem(
  val id: String,
  val url: String,
  val previewUrl: String = url,
  val title: String = "",
  val category: String = "all",
  val tags: List<String> = emptyList(),
  val isVideo: Boolean = false,
  val savedAt: Long = 0L,
)

class CardinalGifRepository(context: Context) {
  private val storageFile = File(context.applicationContext.filesDir, "saved_gifs_v1.json")
  private val lock = Any()

  private val _savedGifsFlow = MutableStateFlow<List<GifItem>>(emptyList())
  val savedGifsFlow: StateFlow<List<GifItem>> = _savedGifsFlow.asStateFlow()

  private val searchClient =
    OkHttpClient.Builder()
      .connectTimeout(3500L, TimeUnit.MILLISECONDS)
      .readTimeout(3500L, TimeUnit.MILLISECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()

  init {
    _savedGifsFlow.value = readSavedFromDisk()
  }

  val curatedGifs: List<GifItem> =
    listOf(
      // 😂 خنده (laugh)
      GifItem(
        id = "cur_laugh_1",
        url = "https://media.giphy.com/media/10JhviFuU2gWD6/giphy.gif",
        previewUrl = "https://media.giphy.com/media/10JhviFuU2gWD6/200w.gif",
        title = "خنده شدید",
        category = "laugh",
        tags = listOf("خنده", "شوخی", "فان", "laugh", "lol", "funny"),
      ),
      GifItem(
        id = "cur_laugh_2",
        url = "https://media.giphy.com/media/ZqlvCTNHpqrio/giphy.gif",
        previewUrl = "https://media.giphy.com/media/ZqlvCTNHpqrio/200w.gif",
        title = "مینیون خندان",
        category = "laugh",
        tags = listOf("خنده", "مینیون", "قهقهه", "laugh", "haha", "minion"),
      ),
      GifItem(
        id = "cur_laugh_3",
        url = "https://media.giphy.com/media/3oEjHAUOqG3lSS0f1C/giphy.gif",
        previewUrl = "https://media.giphy.com/media/3oEjHAUOqG3lSS0f1C/200w.gif",
        title = "خنده سگ",
        category = "laugh",
        tags = listOf("خنده", "بامزه", "حیوان", "laugh", "dog", "hehe"),
      ),
      GifItem(
        id = "cur_laugh_4",
        url = "https://media.giphy.com/media/GpyS1lJXJYupG/giphy.gif",
        previewUrl = "https://media.giphy.com/media/GpyS1lJXJYupG/200w.gif",
        title = "نتونستم جلو خنده‌ام بگیرم",
        category = "laugh",
        tags = listOf("خنده", "طنز", "laugh", "lol", "smile"),
      ),
      // ❤️ عشق (love)
      GifItem(
        id = "cur_love_1",
        url = "https://media.giphy.com/media/26BRv0ThflsHCqDrG/giphy.gif",
        previewUrl = "https://media.giphy.com/media/26BRv0ThflsHCqDrG/200w.gif",
        title = "قلب",
        category = "love",
        tags = listOf("عشق", "قلب", "دوستت دارم", "love", "heart"),
      ),
      GifItem(
        id = "cur_love_2",
        url = "https://media.giphy.com/media/l4pTdcifPZLpDjL1e/giphy.gif",
        previewUrl = "https://media.giphy.com/media/l4pTdcifPZLpDjL1e/200w.gif",
        title = "دوستت دارم",
        category = "love",
        tags = listOf("عشق", "قلب", "محبت", "love", "heart", "hug"),
      ),
      GifItem(
        id = "cur_love_3",
        url = "https://media.giphy.com/media/M90mJvfWfd5mbUuULX/giphy.gif",
        previewUrl = "https://media.giphy.com/media/M90mJvfWfd5mbUuULX/200w.gif",
        title = "قلب قرمز",
        category = "love",
        tags = listOf("عشق", "بغل", "قلب", "love", "cute"),
      ),
      // 👍 تایید (ok)
      GifItem(
        id = "cur_ok_1",
        url = "https://media.giphy.com/media/111ebonMs90YLu/giphy.gif",
        previewUrl = "https://media.giphy.com/media/111ebonMs90YLu/200w.gif",
        title = "عالیه",
        category = "ok",
        tags = listOf("تایید", "لایک", "اوکی", "ok", "thumbs up", "good", "approve"),
      ),
      GifItem(
        id = "cur_ok_2",
        url = "https://media.giphy.com/media/tIeCLkB8geYtW/giphy.gif",
        previewUrl = "https://media.giphy.com/media/tIeCLkB8geYtW/200w.gif",
        title = "باشه",
        category = "ok",
        tags = listOf("تایید", "باشه", "آفرین", "ok", "yes", "great"),
      ),
      GifItem(
        id = "cur_ok_3",
        url = "https://media.giphy.com/media/3o7abKhOpu0NwenH3O/giphy.gif",
        previewUrl = "https://media.giphy.com/media/3o7abKhOpu0NwenH3O/200w.gif",
        title = "لایک",
        category = "ok",
        tags = listOf("تایید", "لایک", "دمت گرم", "ok", "nice", "yes"),
      ),
      GifItem(
        id = "cur_ok_4",
        url = "https://media.giphy.com/media/l3q2XhfQ8oCkm1Ts4/giphy.gif",
        previewUrl = "https://media.giphy.com/media/l3q2XhfQ8oCkm1Ts4/200w.gif",
        title = "تشویق",
        category = "ok",
        tags = listOf("تشویق", "تایید", "آفرین", "clap", "applause", "bravo"),
      ),
      // 😮 واکنش (react)
      GifItem(
        id = "cur_react_1",
        url = "https://media.giphy.com/media/5VKbvrjxpVJCM/giphy.gif",
        previewUrl = "https://media.giphy.com/media/5VKbvrjxpVJCM/200w.gif",
        title = "واو",
        category = "react",
        tags = listOf("واکنش", "تعجب", "واو", "wow", "omg", "surprised"),
      ),
      GifItem(
        id = "cur_react_2",
        url = "https://media.giphy.com/media/aWPGuTlDqq2yc/giphy.gif",
        previewUrl = "https://media.giphy.com/media/aWPGuTlDqq2yc/200w.gif",
        title = "شوکه",
        category = "react",
        tags = listOf("واکنش", "شوک", "تعجب", "shocked", "omg", "react"),
      ),
      GifItem(
        id = "cur_react_3",
        url = "https://media.giphy.com/media/26ufdipQqU2lhNA4g/giphy.gif",
        previewUrl = "https://media.giphy.com/media/26ufdipQqU2lhNA4g/200w.gif",
        title = "مغز منفجر",
        category = "react",
        tags = listOf("واکنش", "عجب", "انفجار ذهن", "mind blown", "wow"),
      ),
      GifItem(
        id = "cur_react_4",
        url = "https://media.giphy.com/media/3o7527pa7qs9kCG78A/giphy.gif",
        previewUrl = "https://media.giphy.com/media/3o7527pa7qs9kCG78A/200w.gif",
        title = "چی؟",
        category = "react",
        tags = listOf("واکنش", "چی", "سوال", "what", "huh", "confused"),
      ),
      // 🐱 بامزه (cute)
      GifItem(
        id = "cur_cute_1",
        url = "https://media.giphy.com/media/JIX9t2j0ZTN9S/giphy.gif",
        previewUrl = "https://media.giphy.com/media/JIX9t2j0ZTN9S/200w.gif",
        title = "گربه تایپیست",
        category = "cute",
        tags = listOf("گربه", "بامزه", "کیوت", "cat", "cute", "typing"),
      ),
      GifItem(
        id = "cur_cute_2",
        url = "https://media.giphy.com/media/mlvseq9yvZhba/giphy.gif",
        previewUrl = "https://media.giphy.com/media/mlvseq9yvZhba/200w.gif",
        title = "گربه منتظر",
        category = "cute",
        tags = listOf("گربه", "بامزه", "انتظار", "cat", "cute", "waiting"),
      ),
      GifItem(
        id = "cur_cute_3",
        url = "https://media.giphy.com/media/MDJ9IbxxvDUQM/giphy.gif",
        previewUrl = "https://media.giphy.com/media/MDJ9IbxxvDUQM/200w.gif",
        title = "بوس گربه",
        category = "cute",
        tags = listOf("گربه", "بامزه", "عشق", "cat", "cute", "kiss"),
      ),
    )

  fun saveGif(item: GifItem) {
    val cleanUrl = item.url.trim()
    if (cleanUrl.isBlank()) return
    val normalized =
      item.copy(
        id = item.id.ifBlank { "saved_${cleanUrl.hashCode()}" },
        url = cleanUrl,
        previewUrl = item.previewUrl.ifBlank { cleanUrl },
        savedAt = System.currentTimeMillis(),
      )
    synchronized(lock) {
      val updated =
        (listOf(normalized) + _savedGifsFlow.value.filterNot { it.url == cleanUrl })
          .take(MAX_SAVED_GIFS)
      _savedGifsFlow.value = updated
      writeSavedToDisk(updated)
    }
  }

  fun removeSavedGif(url: String) {
    val cleanUrl = url.trim()
    synchronized(lock) {
      val updated = _savedGifsFlow.value.filterNot { it.url == cleanUrl }
      _savedGifsFlow.value = updated
      writeSavedToDisk(updated)
    }
  }

  fun isGifSaved(url: String): Boolean {
    val cleanUrl = url.trim()
    return _savedGifsFlow.value.any { it.url == cleanUrl }
  }

  suspend fun searchOnlineGifs(query: String): List<GifItem> =
    withContext(Dispatchers.IO) {
      val clean = query.trim()
      if (clean.length < 2) return@withContext emptyList()
      runCatching {
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val endpoint =
          "https://api.giphy.com/v1/gifs/search?api_key=dc6zaTOxFJmzC&q=$encoded&limit=18&rating=g"
        val req = Request.Builder().url(endpoint).get().build()
        searchClient.newCall(req).execute().use { res ->
          if (!res.isSuccessful) return@withContext emptyList()
          val raw = res.body?.string().orEmpty()
          if (raw.isBlank()) return@withContext emptyList()
          val root = JSONObject(raw)
          val data = root.optJSONArray("data") ?: return@withContext emptyList()
          val out = ArrayList<GifItem>(data.length())
          for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val images = obj.optJSONObject("images") ?: continue
            val original = images.optJSONObject("original")
            val fixed = images.optJSONObject("fixed_width_small") ?: images.optJSONObject("fixed_width")
            val fullUrl = original?.optString("url").orEmpty().ifBlank { fixed?.optString("url").orEmpty() }
            if (fullUrl.isBlank()) continue
            val previewUrl = fixed?.optString("url").orEmpty().ifBlank { fullUrl }
            val title = obj.optString("title", "").trim()
            val id = obj.optString("id", "online_$i")
            out.add(
              GifItem(
                id = "ol_$id",
                url = fullUrl,
                previewUrl = previewUrl,
                title = title,
                category = "all",
                tags = listOf(clean.lowercase(Locale.ROOT)),
              )
            )
          }
          out
        }
      }.getOrDefault(emptyList())
    }

  private fun readSavedFromDisk(): List<GifItem> =
    runCatching {
      if (!storageFile.exists()) return emptyList()
      val arr = JSONArray(storageFile.readText(Charsets.UTF_8))
      val result = ArrayList<GifItem>(arr.length())
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val url = obj.optString("url").trim()
        if (url.isBlank()) continue
        val tagsArr = obj.optJSONArray("tags")
        val tags =
          if (tagsArr != null) {
            (0 until tagsArr.length()).mapNotNull { idx ->
              tagsArr.optString(idx).takeIf { it.isNotBlank() }
            }
          } else {
            emptyList()
          }
        result.add(
          GifItem(
            id = obj.optString("id", "saved_${url.hashCode()}"),
            url = url,
            previewUrl = obj.optString("previewUrl", url).ifBlank { url },
            title = obj.optString("title", ""),
            category = obj.optString("category", "all"),
            tags = tags,
            isVideo = obj.optBoolean("isVideo", false),
            savedAt = obj.optLong("savedAt", 0L),
          )
        )
      }
      result.take(MAX_SAVED_GIFS)
    }.getOrDefault(emptyList())

  private fun writeSavedToDisk(items: List<GifItem>) {
    runCatching {
      val arr = JSONArray()
      items.take(MAX_SAVED_GIFS).forEach { item ->
        val obj = JSONObject()
        obj.put("id", item.id)
        obj.put("url", item.url)
        obj.put("previewUrl", item.previewUrl)
        obj.put("title", item.title)
        obj.put("category", item.category)
        obj.put("isVideo", item.isVideo)
        obj.put("savedAt", item.savedAt)
        val tagsArr = JSONArray()
        item.tags.forEach { tagsArr.put(it) }
        obj.put("tags", tagsArr)
        arr.put(obj)
      }
      val parent = storageFile.parentFile
      if (parent != null && !parent.exists()) parent.mkdirs()
      val tmpFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
      tmpFile.writeText(arr.toString(), Charsets.UTF_8)
      if (!tmpFile.renameTo(storageFile)) {
        storageFile.writeText(arr.toString(), Charsets.UTF_8)
        tmpFile.delete()
      }
    }
  }

  companion object {
    private const val MAX_SAVED_GIFS = 100
  }
}
