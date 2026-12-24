package com.example.util

import com.example.data.model.AdDto

sealed interface ParsedTarget {
  data class Mention(val handle: String, val postId: Long? = null) : ParsedTarget
  data class Invite(val code: String, val postId: Long = 0L) : ParsedTarget
  data class External(val url: String) : ParsedTarget
}

object AdTargetParser {
  private val TRAILING_PUNCT_CHARS = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '»', '"', '\'', '،', '؛')

  private val POST_PERMALINK_REGEX =
    Regex("""#@([A-Za-z][A-Za-z0-9_]{1,31})/(\d+)""", RegexOption.IGNORE_CASE)
  private val HANDLE_HASH_REGEX =
    Regex("""#@([A-Za-z][A-Za-z0-9_]{1,31})(?![A-Za-z0-9_])""", RegexOption.IGNORE_CASE)
  private val BARE_MENTION_POST_REGEX =
    Regex("""^@([A-Za-z][A-Za-z0-9_]{1,31})(?:/(\d+))?$""", RegexOption.IGNORE_CASE)
  private val INVITE_PARAM_REGEX =
    Regex("""(?:[#?&]join=|(?:/chats)?/invite/)([A-Za-z0-9_-]{4,128})(?:/(\d+))?""", RegexOption.IGNORE_CASE)
  private val INVITE_TME_PLUS_REGEX =
    Regex("""(?:https?://)?t\.me/\+([A-Za-z0-9_-]{4,128})(?:/(\d+))?""", RegexOption.IGNORE_CASE)
  private val BARE_JOIN_REGEX =
    Regex("""^join=([A-Za-z0-9_-]{4,128})(?:/(\d+))?""", RegexOption.IGNORE_CASE)

  private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\uFEFF]")
  private val VALID_INVITE_CODE_REGEX = Regex("^[A-Za-z0-9_-]{4,64}$")

  fun trimTrailingPunctuation(raw: String): String =
    INVISIBLE_CHARS_REGEX.replace(raw, "").trim().trimEnd(*TRAILING_PUNCT_CHARS)

  fun extractInviteCode(raw: String): String {
    val trimmed = trimTrailingPunctuation(raw)
    if (trimmed.isEmpty()) return ""
    INVITE_PARAM_REGEX.find(trimmed)?.let {
      val cand = trimTrailingPunctuation(it.groupValues[1]).substringBefore('?').substringBefore('/').take(64)
      if (VALID_INVITE_CODE_REGEX.matches(cand)) return cand
    }
    INVITE_TME_PLUS_REGEX.find(trimmed)?.let {
      val cand = trimTrailingPunctuation(it.groupValues[1]).substringBefore('?').substringBefore('/').take(64)
      if (VALID_INVITE_CODE_REGEX.matches(cand)) return cand
    }
    BARE_JOIN_REGEX.find(trimmed)?.let {
      val cand = trimTrailingPunctuation(it.groupValues[1]).substringBefore('?').substringBefore('/').take(64)
      if (VALID_INVITE_CODE_REGEX.matches(cand)) return cand
    }
    val cleaned =
      trimmed
        .substringAfter("#join=", missingDelimiterValue = trimmed)
        .substringAfter("?join=", missingDelimiterValue = trimmed)
        .substringAfter("&join=", missingDelimiterValue = trimmed)
        .substringAfter("/invite/", missingDelimiterValue = trimmed)
        .substringBefore('?')
        .substringBefore('/')
        .substringBefore('&')
        .substringBefore('#')
        .trimEnd(*TRAILING_PUNCT_CHARS)
        .trim()
    return if (VALID_INVITE_CODE_REGEX.matches(cleaned)) cleaned else ""
  }

  fun parseAd(ad: AdDto): ParsedTarget {
    val kind = ad.targetKind?.trim()?.lowercase()
    val rawHandle = ad.targetUsername?.takeIf { it.isNotBlank() } ?: ad.targetHandle
    val handle = rawHandle?.trim()?.removePrefix("@")?.let { trimTrailingPunctuation(it) }?.takeIf { it.isNotBlank() }
    val inviteRaw = ad.targetInviteCode?.trim()?.takeIf { it.isNotBlank() }
    val invite = inviteRaw?.let { extractInviteCode(it) }?.takeIf { it.isNotBlank() }
    if (kind == "invite" && invite != null) {
      return ParsedTarget.Invite(invite, ad.targetPostId?.takeIf { it > 0L } ?: 0L)
    }
    if ((kind == "mention" || kind == "channel_post" || kind == "username") && handle != null) {
      return ParsedTarget.Mention(handle, ad.targetPostId?.takeIf { it > 0L })
    }
    if (invite != null) {
      return ParsedTarget.Invite(invite, ad.targetPostId?.takeIf { it > 0L } ?: 0L)
    }
    if (handle != null) {
      return ParsedTarget.Mention(handle, ad.targetPostId?.takeIf { it > 0L })
    }
    return parseRawUrl(ad.targetUrl)
  }

  fun parseRawUrl(raw: String): ParsedTarget {
    val trimmed = trimTrailingPunctuation(raw)
    if (trimmed.isEmpty()) return ParsedTarget.External("")

    INVITE_PARAM_REGEX.find(trimmed)?.let { m ->
      val code = trimTrailingPunctuation(m.groupValues[1])
      val postId = m.groupValues.getOrNull(2)?.toLongOrNull()?.takeIf { it > 0L } ?: 0L
      if (code.isNotEmpty()) return ParsedTarget.Invite(code, postId)
    }
    INVITE_TME_PLUS_REGEX.find(trimmed)?.let { m ->
      val code = trimTrailingPunctuation(m.groupValues[1])
      val postId = m.groupValues.getOrNull(2)?.toLongOrNull()?.takeIf { it > 0L } ?: 0L
      if (code.isNotEmpty()) return ParsedTarget.Invite(code, postId)
    }
    BARE_JOIN_REGEX.find(trimmed)?.let { m ->
      val code = trimTrailingPunctuation(m.groupValues[1])
      val postId = m.groupValues.getOrNull(2)?.toLongOrNull()?.takeIf { it > 0L } ?: 0L
      if (code.isNotEmpty()) return ParsedTarget.Invite(code, postId)
    }
    POST_PERMALINK_REGEX.find(trimmed)?.let { m ->
      return ParsedTarget.Mention(
        trimTrailingPunctuation(m.groupValues[1]),
        m.groupValues[2].toLongOrNull()?.takeIf { it > 0L },
      )
    }
    HANDLE_HASH_REGEX.find(trimmed)?.let { m ->
      return ParsedTarget.Mention(trimTrailingPunctuation(m.groupValues[1]), null)
    }
    BARE_MENTION_POST_REGEX.matchEntire(trimmed)?.let { m ->
      return ParsedTarget.Mention(
        trimTrailingPunctuation(m.groupValues[1]),
        m.groupValues[2].toLongOrNull()?.takeIf { it > 0L },
      )
    }
    val safeUrl = Formatters.resolveMediaUrl(trimmed) ?: trimmed
    return ParsedTarget.External(safeUrl)
  }
}
