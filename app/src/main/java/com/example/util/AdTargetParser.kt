package com.example.util

import com.example.data.model.AdDto

sealed interface ParsedTarget {
  data class Mention(val handle: String, val postId: Long? = null) : ParsedTarget
  data class Invite(val code: String) : ParsedTarget
  data class External(val url: String) : ParsedTarget
}

object AdTargetParser {
  private val POST_PERMALINK_REGEX =
    Regex("""#@([A-Za-z][A-Za-z0-9_]{1,31})/(\d+)""")
  private val HANDLE_HASH_REGEX =
    Regex("""#@([A-Za-z][A-Za-z0-9_]{1,31})(?![A-Za-z0-9_])""")
  private val BARE_MENTION_POST_REGEX =
    Regex("""^@([A-Za-z][A-Za-z0-9_]{1,31})(?:/(\d+))?$""")
  private val INVITE_HASH_REGEX =
    Regex("""#join=([A-Za-z0-9_\-]{3,128})""")

  fun parseAd(ad: AdDto): ParsedTarget {
    val kind = ad.targetKind?.trim()?.lowercase()
    val handle = ad.targetHandle?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
    val invite = ad.targetInviteCode?.trim()?.substringAfter("#join=")?.takeIf { it.isNotBlank() }
    if (kind == "invite" && invite != null) {
      return ParsedTarget.Invite(invite)
    }
    if (kind == "mention" && handle != null) {
      return ParsedTarget.Mention(handle)
    }
    return parseRawUrl(ad.targetUrl)
  }

  fun parseRawUrl(raw: String): ParsedTarget {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ParsedTarget.External("")

    INVITE_HASH_REGEX.find(trimmed)?.let { m ->
      return ParsedTarget.Invite(m.groupValues[1])
    }
    POST_PERMALINK_REGEX.find(trimmed)?.let { m ->
      return ParsedTarget.Mention(m.groupValues[1], m.groupValues[2].toLongOrNull())
    }
    HANDLE_HASH_REGEX.find(trimmed)?.let { m ->
      return ParsedTarget.Mention(m.groupValues[1], null)
    }
    BARE_MENTION_POST_REGEX.matchEntire(trimmed)?.let { m ->
      return ParsedTarget.Mention(m.groupValues[1], m.groupValues[2].toLongOrNull())
    }
    if (trimmed.startsWith("join=", ignoreCase = true)) {
      val code = trimmed.removePrefix("join=").trim()
      if (code.isNotEmpty()) return ParsedTarget.Invite(code)
    }
    val safeUrl = Formatters.resolveMediaUrl(trimmed) ?: trimmed
    return ParsedTarget.External(safeUrl)
  }
}
