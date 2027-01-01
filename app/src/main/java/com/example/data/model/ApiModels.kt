package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

object CardinalConstants {
  const val BASE_URL = "https://best-zone.ir/messenger/api/v1/"
  const val INVITE_URL_PREFIX = "https://best-zone.ir/messenger/#join="
  const val MAX_CACHE_MESSAGES_PER_CHAT = 120

  val AVAILABLE_REACTIONS =
    listOf(
      "❤️",
      "👍",
      "👎",
      "🔥",
      "🥰",
      "👏",
      "🇮🇷",
      "😁",
      "🤔",
      "🤯",
      "😱",
      "🤬",
      "😢",
      "🎉",
      "🤩",
      "💯",
    )

  val SLOW_MODE_OPTIONS = listOf(0, 10, 30, 60, 300, 900, 3600)

  val AUTO_DELETE_OPTIONS = listOf(0, 3600, 86400, 604800, 2592000)

  val CHAT_THEME_KEYS = listOf("default", "ocean", "emerald", "rose", "amber", "violet")

  val WALLPAPER_KEYS = listOf(
    "default",
    "doodle",
    "ocean",
    "sunset",
    "midnight",
    "emerald",
    "aurora",
    "nebula",
    "sakura",
  )

  val EMOJI_STATUS_PRESETS = listOf(
    "👑", "💎", "⭐", "🔥", "⚡", "🎯", "🚀", "💻",
    "🎧", "☕", "🎮", "🎨", "📚", "🌙", "✨", "❤️",
    "😎", "🤫", "🧠", "🏆", "🇮🇷", "🛡️", "🎵", "🌿",
  )

  val FOLDER_ICONS = listOf("📁", "💼", "👨‍👩‍👧‍👦", "🎮", "📰", "⭐", "🔒", "🛒", "🎓", "💬")

  val ADMIN_PERMISSION_KEYS =
    listOf(
      "can_change_info",
      "can_view_members",
      "can_view_admins",
      "can_pin_messages",
      "can_post_messages",
      "can_edit_messages",
      "can_delete_messages",
      "can_invite_users",
      "can_invite_via_link",
      "can_restrict_members",
      "can_promote_members",
      "can_manage_voice_chats",
    )
}

@JsonClass(generateAdapter = true)
data class ApiEnvelope<T>(
  val ok: Boolean = false,
  val message: String? = null,
  val data: T? = null,
  @Json(name = "error_code") val errorCode: String? = null,
  val errors: Map<String, Any?>? = null,
  @Json(name = "server_time") val serverTime: String? = null,
)

@JsonClass(generateAdapter = true)
data class MediaPolicyDto(
  @Json(name = "link_only") val linkOnly: Boolean = true,
  @Json(name = "blur_by_default") val blurByDefault: Boolean = true,
  @Json(name = "zero_auto_download") val zeroAutoDownload: Boolean = true,
  @Json(name = "avatar_heavy_threshold_bytes") val avatarHeavyThresholdBytes: Long = 1048576L,
)

@JsonClass(generateAdapter = true)
data class HealthDto(
  val app: String? = null,
  @Json(name = "name_fa") val nameFa: String? = null,
  val version: String? = null,
  @Json(name = "api_version") val apiVersion: String? = null,
  @Json(name = "base_url") val baseUrl: String? = null,
  val database: String? = null,
  @Json(name = "schema_version") val schemaVersion: String? = null,
  @Json(name = "media_policy") val mediaPolicy: MediaPolicyDto? = null,
)

@JsonClass(generateAdapter = true)
data class RegistrationStatusDto(
  @Json(name = "registration_allowed") val registrationAllowed: Boolean = true,
  @Json(name = "capacity_enabled") val capacityEnabled: Boolean = false,
  val enabled: Boolean? = null,
  val allowed: Boolean? = null,
  @Json(name = "is_full") val isFull: Boolean = false,
  val quota: Int = 0,
  val used: Int = 0,
  val remaining: Int? = null,
  val message: String? = null,
  @Json(name = "inactive_purge_days") val inactivePurgeDays: Int = 30,
  @Json(name = "min_username_length") val minUsernameLength: Int = 6,
) {
  val effectiveEnabled: Boolean get() = enabled ?: capacityEnabled
  val effectiveAllowed: Boolean get() = allowed ?: registrationAllowed
  val isRegistrationBlocked: Boolean
    get() = effectiveEnabled && (!effectiveAllowed || isFull || (remaining != null && remaining <= 0))
}

@JsonClass(generateAdapter = true)
data class UserDto(
  val id: Long,
  @Json(name = "full_name") val fullName: String = "",
  val phone: String? = null,
  val username: String? = null,
  val bio: String? = null,
  @Json(name = "birth_date") val birthDate: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null,
  @Json(name = "avatar_is_heavy") val avatarIsHeavy: Boolean = false,
  @Json(name = "avatar_color") val avatarColor: String? = null,
  @Json(name = "is_online") val isOnline: Boolean = false,
  @Json(name = "last_seen_at") val lastSeenAt: String? = null,
  @Json(name = "last_seen_hidden") val lastSeenHidden: Boolean = false,
  @Json(name = "is_contact") val isContact: Boolean = false,
  @Json(name = "has_phone_access") val hasPhoneAccess: Boolean = false,
  @Json(name = "can_share_contact") val canShareContact: Boolean = true,
  @Json(name = "custom_name") val customName: String? = null,
  @Json(name = "original_full_name") val originalFullName: String? = null,
  @Json(name = "saved_at") val savedAt: String? = null,
  @Json(name = "blocked_at") val blockedAt: String? = null,
  @Json(name = "inactive_delete_days") val inactiveDeleteDays: Int? = null,
  @Json(name = "group_invite_privacy") val groupInvitePrivacy: String? = null,
  @Json(name = "phone_privacy") val phonePrivacy: String? = null,
  @Json(name = "last_seen_privacy") val lastSeenPrivacy: String? = null,
  @Json(name = "avatar_privacy") val avatarPrivacy: String? = null,
  @Json(name = "birthday_privacy") val birthdayPrivacy: String? = null,
  @Json(name = "forward_privacy") val forwardPrivacy: String? = null,
  @Json(name = "call_privacy") val callPrivacy: String = "contacts",
  @Json(name = "can_call") val canCall: Boolean? = null,
  @Json(name = "is_verified_blue") val isVerifiedBlue: Boolean = false,
  @Json(name = "is_premium_yellow") val isPremiumYellow: Boolean = false,
  @Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long = 0L,
  @Json(name = "can_access_anime_home") val canAccessAnimeHome: Boolean = false,
  @Json(name = "is_support_bot") val isSupportBot: Boolean = false,
  @Json(name = "status_emoji") val statusEmoji: String? = null,
  @Json(name = "yellow_badge_expires_at") val yellowBadgeExpiresAt: String? = null,
  @Json(name = "ban_type") val banType: String? = null,
  @Json(name = "ban_expires_at") val banExpiresAt: String? = null,
  @Json(name = "is_blocked_by_me") val isBlockedByMe: Boolean = false,
  @Json(name = "has_blocked_me") val hasBlockedMe: Boolean = false,
  @Json(name = "owned_groups_channels_count") val ownedGroupsChannelsCount: Int? = null,
  @Json(name = "max_owned_groups_channels") val maxOwnedGroupsChannels: Int? = null,
  @Json(name = "created_at") val createdAt: String? = null,
  // Member / Ban extra fields returned in chat member & ban lists:
  val role: String? = null,
  @Json(name = "custom_title") val customTitle: String? = null,
  val permissions: Map<String, Boolean>? = null,
  @Json(name = "promoted_by") val promotedBy: Long? = null,
  @Json(name = "joined_at") val joinedAt: String? = null,
  @Json(name = "seen_at") val seenAt: String? = null,
  val reason: String? = null,
  @Json(name = "banned_by_name") val bannedByName: String? = null,
  @Json(name = "banned_at") val bannedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
  val token: String,
  @Json(name = "token_type") val tokenType: String? = null,
  @Json(name = "expires_at") val expiresAt: String? = null,
  @Json(name = "session_id") val sessionId: Long? = null,
  val user: UserDto,
)

@JsonClass(generateAdapter = true)
data class SessionDto(
  val id: Long,
  @Json(name = "device_name") val deviceName: String? = null,
  val platform: String? = null,
  @Json(name = "ip_address") val ipAddress: String? = null,
  @Json(name = "is_current") val isCurrent: Boolean = false,
  @Json(name = "last_used_at") val lastUsedAt: String? = null,
  @Json(name = "expires_at") val expiresAt: String? = null,
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class MemberPermissionsDto(
  @Json(name = "can_view_members") val canViewMembers: Boolean = true,
  @Json(name = "can_view_admins") val canViewAdmins: Boolean = true,
  @Json(name = "can_send_messages") val canSendMessages: Boolean = true,
  @Json(name = "can_add_members") val canAddMembers: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class PinnedMessageDto(
  val id: Long,
  @Json(name = "sender_name") val senderName: String? = null,
  @Json(name = "message_type") val messageType: String? = null,
  @Json(name = "preview_text") val previewText: String? = null,
)

@JsonClass(generateAdapter = true)
data class LastMessageDto(
  val id: Long,
  @Json(name = "sender_id") val senderId: Long? = null,
  @Json(name = "sender_name") val senderName: String? = null,
  @Json(name = "message_type") val messageType: String? = null,
  val body: String? = null,
  @Json(name = "preview_text") val previewText: String? = null,
  @Json(name = "is_mine") val isMine: Boolean = false,
  @Json(name = "is_delivered") val isDelivered: Boolean = false,
  @Json(name = "is_read") val isRead: Boolean = false,
  @Json(name = "is_silent") val isSilent: Boolean = false,
  @Json(name = "is_starred") val isStarred: Boolean = false,
  @Json(name = "delivery_status") val deliveryStatus: String? = null,
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class TypingUserDto(
  @Json(name = "user_id") val userId: Long,
  @Json(name = "full_name") val fullName: String = "",
)

@JsonClass(generateAdapter = true)
data class ChatDto(
  val id: Long,
  val type: String,
  val title: String? = null,
  val description: String? = null,
  @Json(name = "channel_username") val channelUsername: String? = null,
  @Json(name = "is_public") val isPublic: Boolean = false,
  @Json(name = "is_mandatory") val isMandatory: Boolean = false,
  @Json(name = "is_support_bot") val isSupportBot: Boolean = false,
  @Json(name = "is_verified_blue") val isVerifiedBlue: Boolean = false,
  @Json(name = "is_premium_yellow") val isPremiumYellow: Boolean = false,
  @Json(name = "yellow_badge_expires_at") val yellowBadgeExpiresAt: String? = null,
  @Json(name = "yellow_badge_from_owner") val yellowBadgeFromOwner: Boolean = false,
  @Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "is_banned") val isBanned: Boolean = false,
  @Json(name = "ban_reason") val banReason: String? = null,
  @Json(name = "banned_at") val bannedAt: String? = null,
  @Json(name = "invite_code") val inviteCode: String? = null,
  @Json(name = "members_can_see_invite_link") val membersCanSeeInviteLink: Boolean = false,
  @Json(name = "can_view_invite_link") val canViewInviteLink: Boolean = false,
  @Json(name = "can_manage_invite_link") val canManageInviteLink: Boolean = false,
  @Json(name = "history_visible") val historyVisible: Boolean = true,
  @Json(name = "allow_glass_messages") val allowGlassMessages: Boolean = true,
  @Json(name = "slow_mode_seconds") val slowModeSeconds: Int = 0,
  @Json(name = "auto_delete_seconds") val autoDeleteSeconds: Int = 0,
  @Json(name = "theme_color") val themeColor: String = "default",
  @Json(name = "scheduled_count") val scheduledCount: Int = 0,
  @Json(name = "member_permissions") val memberPermissions: MemberPermissionsDto? = null,
  @Json(name = "can_view_members") val canViewMembers: Boolean? = null,
  @Json(name = "can_view_admins") val canViewAdmins: Boolean? = null,
  @Json(name = "reactions_mode") val reactionsMode: String = "all",
  @Json(name = "allowed_reactions") val allowedReactions: List<String>? = null,
  @Json(name = "sign_messages") val signMessages: Boolean = false,
  @Json(name = "protect_content") val protectContent: Boolean = false,
  @Json(name = "can_post") val canPost: Boolean = true,
  @Json(name = "my_role") val myRole: String? = null,
  @Json(name = "my_permissions") val myPermissions: Map<String, Boolean>? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null,
  @Json(name = "avatar_is_heavy") val avatarIsHeavy: Boolean = false,
  @Json(name = "avatar_color") val avatarColor: String? = null,
  val peer: UserDto? = null,
  @Json(name = "is_blocked_by_me") val isBlockedByMe: Boolean = false,
  @Json(name = "has_blocked_me") val hasBlockedMe: Boolean = false,
  @Json(name = "member_count") val memberCount: Int = 0,
  @Json(name = "online_count") val onlineCount: Int? = null,
  @Json(name = "is_muted") val isMuted: Boolean = false,
  @Json(name = "is_pinned") val isPinned: Boolean = false,
  @Json(name = "pinned_at") val pinnedAt: String? = null,
  @Json(name = "is_archived") val isArchived: Boolean = false,
  @Json(name = "is_marked_unread") val isMarkedUnread: Boolean = false,
  @Json(name = "unread_count") val unreadCount: Int = 0,
  @Json(name = "unread_mentions_count") val unreadMentionsCount: Int = 0,
  @Json(name = "unread_mention_message_ids") val unreadMentionMessageIds: List<Long> = emptyList(),
  @Json(name = "unread_reactions_count") val unreadReactionsCount: Int = 0,
  @Json(name = "unread_reaction_message_ids") val unreadReactionMessageIds: List<Long> = emptyList(),
  @Json(name = "last_read_message_id") val lastReadMessageId: Long? = null,
  @Json(name = "max_peer_read_id") val maxPeerReadId: Long? = null,
  @Json(name = "max_peer_delivered_id") val maxPeerDeliveredId: Long? = null,
  @Json(name = "pinned_message") val pinnedMessage: PinnedMessageDto? = null,
  @Json(name = "last_message") val lastMessage: LastMessageDto? = null,
  @Json(name = "typing_users") val typingUsers: List<TypingUserDto>? = null,
  @Json(name = "last_message_at") val lastMessageAt: String? = null,
  @Json(name = "created_at") val createdAt: String? = null,
  @Json(name = "banned_count") val bannedCount: Int? = null,
  val members: List<UserDto>? = null,
  @Json(name = "members_total") val membersTotal: Int? = null,
  @Json(name = "members_has_more") val membersHasMore: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class MessageSenderDto(
  val id: Long,
  @Json(name = "full_name") val fullName: String = "",
  val username: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null,
  @Json(name = "avatar_is_heavy") val avatarIsHeavy: Boolean = false,
  @Json(name = "avatar_color") val avatarColor: String? = null,
  @Json(name = "is_verified_blue") val isVerifiedBlue: Boolean = false,
  @Json(name = "is_premium_yellow") val isPremiumYellow: Boolean = false,
  @Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long = 0L,
  @Json(name = "can_access_anime_home") val canAccessAnimeHome: Boolean = false,
  @Json(name = "is_support_bot") val isSupportBot: Boolean = false,
  @Json(name = "status_emoji") val statusEmoji: String? = null,
  @Json(name = "custom_title") val customTitle: String? = null,
  @Json(name = "yellow_badge_expires_at") val yellowBadgeExpiresAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class MediaDto(
  val url: String,
  val type: String = "file",
  val format: String? = null,
  val mime: String? = null,
  @Json(name = "size_bytes") val sizeBytes: Long? = null,
  val filename: String? = null,
  @Json(name = "blur_by_default") val blurByDefault: Boolean = true,
  @Json(name = "auto_download") val autoDownload: Boolean = false,
  @Json(name = "is_voice") val isVoice: Boolean = false,
  @Json(name = "is_gif") val isGif: Boolean = false,
  @Json(name = "duration_sec") val durationSec: Int? = null,
  val waveform: List<Int>? = null,
  @Json(name = "thumb") val thumb: String? = null,
  @Json(name = "thumb_url") val thumbUrl: String? = null,
  @Json(name = "width") val width: Int? = null,
  @Json(name = "height") val height: Int? = null,
) {
  val declaredAspectRatio: Float?
    get() {
      val w = width ?: return null
      val h = height ?: return null
      return if (w > 0 && h > 0) w.toFloat() / h.toFloat() else null
    }
  val isAudioOrVoice: Boolean
    get() {
      if (isVoice) return true
      val ext =
        format?.lowercase()?.trim()
          ?: filename?.substringAfterLast('.', "")?.lowercase()?.trim()
          ?: url.substringBefore('?').substringAfterLast('.', "").lowercase().trim()
      return ext in AUDIO_EXTENSIONS
    }

  val isGifMedia: Boolean
    get() {
      if (isGif) return true
      if (type.equals("gif", ignoreCase = true)) return true
      val mimeLower = mime?.lowercase()?.trim().orEmpty()
      if (mimeLower.startsWith("image/gif")) return true
      val ext =
        format?.lowercase()?.trim()?.trimStart('.')
          ?: filename?.substringAfterLast('.', "")?.lowercase()?.trim()
          ?: url.substringBefore('?').substringAfterLast('.', "").lowercase().trim()
      return ext == "gif"
    }

  companion object {
    private val AUDIO_EXTENSIONS =
      setOf("m4a", "ogg", "opus", "mp3", "wav", "aac", "flac", "mid", "midi")
  }
}

@JsonClass(generateAdapter = true)
data class ContactCardDto(
  @Json(name = "user_id") val userId: Long,
  @Json(name = "full_name") val fullName: String = "",
  val phone: String? = null,
  val username: String? = null,
  @Json(name = "avatar_color") val avatarColor: String? = null,
)

@JsonClass(generateAdapter = true)
data class ReplyPreviewDto(
  val id: Long,
  @Json(name = "sender_id") val senderId: Long? = null,
  @Json(name = "sender_name") val senderName: String? = null,
  @Json(name = "message_type") val messageType: String? = null,
  val body: String? = null,
)

@JsonClass(generateAdapter = true)
data class ForwardInfoDto(
  @Json(name = "user_id") val userId: Long? = null,
  val username: String? = null,
  val name: String? = null,
  @Json(name = "chat_id") val chatId: Long? = null,
  @Json(name = "chat_type") val chatType: String? = null,         // "channel" | "group" | null
  @Json(name = "chat_title") val chatTitle: String? = null,
  @Json(name = "chat_username") val chatUsername: String? = null,
  @Json(name = "is_public") val isPublic: Boolean = false,
  @Json(name = "is_member") val isMember: Boolean = false,
  @Json(name = "message_id") val messageId: Long? = null,
  @Json(name = "can_open") val canOpen: Boolean = false,
  @Json(name = "target_kind") val targetKind: String = "none",    // "channel_post" | "group_post" | "user" | "none"
)

@JsonClass(generateAdapter = true)
data class ReactionDto(
  val emoji: String,
  val count: Int = 0,
  @Json(name = "reacted_by_me") val reactedByMe: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class PollOptionDto(
  val index: Int = 0,
  val text: String = "",
  val votes: Int = 0,
  val percent: Int = 0,
  @Json(name = "voted_by_me") val votedByMe: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class PollDto(
  val id: Long? = null,
  val question: String = "",
  val options: List<PollOptionDto> = emptyList(),
  @Json(name = "total_voters") val totalVoters: Int = 0,
  @Json(name = "total_votes") val totalVotes: Int = 0,
  @Json(name = "is_anonymous") val isAnonymous: Boolean = true,
  @Json(name = "allows_multiple") val allowsMultiple: Boolean = false,
  @Json(name = "is_quiz") val isQuiz: Boolean = false,
  @Json(name = "correct_option_index") val correctOptionIndex: Int? = null,
  val explanation: String? = null,
  @Json(name = "is_closed") val isClosed: Boolean = false,
  @Json(name = "my_votes") val myVotes: List<Int> = emptyList(),
) {
  val effectiveTotalVoters: Int
    get() {
      val explicit = maxOf(totalVoters, totalVotes)
      if (explicit > 0) return explicit
      return if (allowsMultiple) {
        options.maxOfOrNull { it.votes } ?: 0
      } else {
        options.sumOf { it.votes }
      }
    }
}

@JsonClass(generateAdapter = true)
data class MessageDto(
  val id: Long,
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "sender_id") val senderId: Long? = null,
  val sender: MessageSenderDto? = null,
  @Json(name = "message_type") val messageType: String = "text",
  val body: String? = null,
  val media: MediaDto? = null,
  val contact: ContactCardDto? = null,
  val poll: PollDto? = null,
  @Json(name = "reply_to_id") val replyToId: Long? = null,
  @Json(name = "reply_to") val replyTo: ReplyPreviewDto? = null,
  @Json(name = "forwarded_from") val forwardedFrom: ForwardInfoDto? = null,
  val reactions: List<ReactionDto>? = null,
  @Json(name = "views_count") val viewsCount: Int = 0,
  @Json(name = "is_mine") val isMine: Boolean = false,
  @Json(name = "is_delivered") val isDelivered: Boolean = false,
  @Json(name = "is_read") val isRead: Boolean = false,
  @Json(name = "is_silent") val isSilent: Boolean = false,
  @Json(name = "is_starred") val isStarred: Boolean = false,
  @Json(name = "delivery_status") val deliveryStatus: String? = null,
  @Json(name = "is_edited") val isEdited: Boolean = false,
  @Json(name = "is_deleted") val isDeleted: Boolean = false,
  @Json(name = "edited_at") val editedAt: String? = null,
  @Json(name = "expires_at") val expiresAt: String? = null,
  @Json(name = "scheduled_at") val scheduledAt: String? = null,
  @Json(name = "created_at") val createdAt: String? = null,
  @Json(name = "chat_title") val chatTitle: String? = null,
  @Json(name = "chat_type") val chatType: String? = null,
)

@JsonClass(generateAdapter = true)
data class AdDto(
  val id: Long,
  val title: String = "",
  val description: String? = null,
  @Json(name = "image_url") val imageUrl: String? = null,
  @Json(name = "target_url") val targetUrl: String = "",
  @Json(name = "target_kind") val targetKind: String? = null,       // "mention" | "invite" | "external"
  @Json(name = "target_handle") val targetHandle: String? = null,
  @Json(name = "target_username") val targetUsername: String? = null,
  @Json(name = "target_post_id") val targetPostId: Long? = null,
  @Json(name = "target_invite_code") val targetInviteCode: String? = null,
  @Json(name = "max_views") val maxViews: Int? = null,
  @Json(name = "views_count") val viewsCount: Int = 0,
  @Json(name = "clicks_count") val clicksCount: Int = 0,
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class DiscoverChannelDto(
  val id: Long,
  val type: String = "channel",
  val title: String = "",
  val description: String? = null,
  @Json(name = "channel_username") val channelUsername: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null,
  @Json(name = "avatar_is_heavy") val avatarIsHeavy: Boolean = false,
  @Json(name = "avatar_color") val avatarColor: String? = null,
  @Json(name = "subscriber_count") val subscriberCount: Int = 0,
  @Json(name = "member_count") val memberCount: Int? = null,
  @Json(name = "is_joined") val isJoined: Boolean = false,
  @Json(name = "is_verified_blue") val isVerifiedBlue: Boolean = false,
  @Json(name = "is_premium_yellow") val isPremiumYellow: Boolean = false,
  @Json(name = "yellow_badge_expires_at") val yellowBadgeExpiresAt: String? = null,
  @Json(name = "yellow_badge_from_owner") val yellowBadgeFromOwner: Boolean = false,
  @Json(name = "is_banned") val isBanned: Boolean = false,
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class BadgeStatusDto(
  @Json(name = "is_verified_blue") val isVerifiedBlue: Boolean = false,
  @Json(name = "is_premium_yellow") val isPremiumYellow: Boolean = false,
  @Json(name = "yellow_badge_expires_at") val yellowBadgeExpiresAt: String? = null,
  @Json(name = "yellow_badge_from_owner") val yellowBadgeFromOwner: Boolean = false,
  @Json(name = "is_premium_red") val isPremiumRed: Boolean? = null,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long? = null,
  @Json(name = "can_access_anime_home") val canAccessAnimeHome: Boolean? = null,
  @Json(name = "status_emoji") val statusEmoji: String? = null,
)

@JsonClass(generateAdapter = true)
data class DeletedMessageRefDto(
  val id: Long,
  @Json(name = "chat_id") val chatId: Long,
)

@JsonClass(generateAdapter = true)
data class OnlineUserStatusDto(
  @Json(name = "is_online") val isOnline: Boolean = false,
  @Json(name = "last_seen_at") val lastSeenAt: String? = null,
  @Json(name = "last_seen_hidden") val lastSeenHidden: Boolean = false,
  @Json(name = "is_verified_blue") val isVerifiedBlue: Boolean? = null,
  @Json(name = "is_premium_yellow") val isPremiumYellow: Boolean? = null,
  @Json(name = "is_premium_red") val isPremiumRed: Boolean? = null,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long? = null,
  @Json(name = "can_access_anime_home") val canAccessAnimeHome: Boolean? = null,
  @Json(name = "status_emoji") val statusEmoji: String? = null,
  @Json(name = "yellow_badge_expires_at") val yellowBadgeExpiresAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class UnreadMentionInfoDto(
  val count: Int = 0,
  @Json(name = "message_ids") val messageIds: List<Long> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class MarkMentionReadRequest(
  @Json(name = "message_id") val messageId: Long,
)

@JsonClass(generateAdapter = true)
data class MarkMentionReadResponseDto(
  @Json(name = "chat_id") val chatId: Long? = null,
  @Json(name = "unread_mentions_count") val unreadMentionsCount: Int = 0,
  @Json(name = "unread_mention_message_ids") val unreadMentionMessageIds: List<Long> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class UnreadReactionInfoDto(
  val count: Int = 0,
  @Json(name = "total_reactions") val totalReactions: Int = 0,
  @Json(name = "message_ids") val messageIds: List<Long> = emptyList(),
  @Json(name = "latest_emoji") val latestEmoji: String = "❤️",
  @Json(name = "latest_reactor_name") val latestReactorName: String = "",
)

@JsonClass(generateAdapter = true)
data class MarkReactionReadRequest(
  @Json(name = "message_id") val messageId: Long? = null,
  @Json(name = "message_ids") val messageIds: List<Long>? = null,
  @Json(name = "mark_all") val markAll: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class MarkReactionReadResponseDto(
  @Json(name = "chat_id") val chatId: Long? = null,
  @Json(name = "unread_reactions_count") val unreadReactionsCount: Int = 0,
  @Json(name = "total_unread_reactions") val totalUnreadReactions: Int = 0,
  @Json(name = "unread_reaction_message_ids") val unreadReactionMessageIds: List<Long> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SyncResponseDto(
  @Json(name = "new_messages") val newMessages: List<MessageDto> = emptyList(),
  @Json(name = "updated_messages") val updatedMessages: List<MessageDto> = emptyList(),
  @Json(name = "deleted_messages") val deletedMessages: List<DeletedMessageRefDto> = emptyList(),
  @Json(name = "deleted_message_ids") val deletedMessageIds: List<Long> = emptyList(),
  @Json(name = "active_chat_reactions")
  val activeChatReactions: Map<String, List<ReactionDto>> = emptyMap(),
  @Json(name = "active_chat_views")
  val activeChatViews: Map<String, Int> = emptyMap(),
  @Json(name = "active_chat_polls")
  val activeChatPolls: Map<String, PollDto> = emptyMap(),
  @Json(name = "active_chat_pinned_message")
  val activeChatPinnedMessage: PinnedMessageDto? = null,
  @Json(name = "active_chat_sender_badges")
  val activeChatSenderBadges: Map<String, BadgeStatusDto> = emptyMap(),
  @Json(name = "me_badges") val meBadges: BadgeStatusDto? = null,
  @Json(name = "chat_badges") val chatBadges: Map<String, BadgeStatusDto> = emptyMap(),
  @Json(name = "chat_auto_delete") val chatAutoDelete: Map<String, Int> = emptyMap(),
  @Json(name = "chat_themes") val chatThemes: Map<String, String> = emptyMap(),
  @Json(name = "manual_unread_chats") val manualUnreadChats: List<Long> = emptyList(),
  @Json(name = "latest_message_id") val latestMessageId: Long = 0L,
  @Json(name = "read_receipts") val readReceipts: Map<String, Long> = emptyMap(),
  @Json(name = "delivery_receipts") val deliveryReceipts: Map<String, Long> = emptyMap(),
  val typing: Map<String, List<TypingUserDto>> = emptyMap(),
  @Json(name = "unread_counts") val unreadCounts: Map<String, Int> = emptyMap(),
  @Json(name = "unread_mentions_by_chat")
  val unreadMentionsByChat: Map<String, UnreadMentionInfoDto> = emptyMap(),
  @Json(name = "unread_reactions_by_chat")
  val unreadReactionsByChat: Map<String, UnreadReactionInfoDto> = emptyMap(),
  @Json(name = "online_users") val onlineUsers: Map<String, OnlineUserStatusDto> = emptyMap(),
  @Json(name = "group_online_counts") val groupOnlineCounts: Map<String, Int> = emptyMap(),
  @Json(name = "active_ads") val activeAds: List<AdDto>? = null,
  @Json(name = "incoming_call") val incomingCall: CallSummaryDto? = null,
  @Json(name = "active_chat_calls") val activeChatCalls: Map<String, CallSummaryDto> = emptyMap(),
  @Json(name = "sync_time") val syncTime: String? = null,
)

@JsonClass(generateAdapter = true)
data class MessagesResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "is_delta") val isDelta: Boolean = false,
  val messages: List<MessageDto> = emptyList(),
  @Json(name = "updated_messages") val updatedMessages: List<MessageDto> = emptyList(),
  @Json(name = "deleted_message_ids") val deletedMessageIds: List<Long> = emptyList(),
  @Json(name = "sender_badges") val senderBadges: Map<String, BadgeStatusDto> = emptyMap(),
  @Json(name = "cleared_before_message_id") val clearedBeforeMessageId: Long = 0L,
  @Json(name = "has_more") val hasMore: Boolean = false,
  @Json(name = "is_around") val isAround: Boolean = false,
  @Json(name = "around_id") val aroundId: Long? = null,
  @Json(name = "target_found") val targetFound: Boolean? = null,
  @Json(name = "has_more_before") val hasMoreBefore: Boolean? = null,
  @Json(name = "has_more_after") val hasMoreAfter: Boolean? = null,
  @Json(name = "earliest_message_id") val earliestMessageId: Long? = null,
  @Json(name = "oldest_id") val oldestId: Long? = null,
  @Json(name = "newest_id") val newestId: Long? = null,
  @Json(name = "max_peer_read_id") val maxPeerReadId: Long? = null,
  @Json(name = "max_peer_delivered_id") val maxPeerDeliveredId: Long? = null,
  @Json(name = "my_last_read_message_id") val myLastReadMessageId: Long? = null,
  @Json(name = "my_unread_count") val myUnreadCount: Int? = null,
  @Json(name = "active_chat_reactions") val activeChatReactions: Map<String, List<ReactionDto>> = emptyMap(),
  @Json(name = "sync_time") val syncTime: String? = null,
)

@JsonClass(generateAdapter = true)
data class ChatPreviewDto(
  val id: Long,
  val type: String = "channel",
  val title: String = "",
  val description: String? = null,
  @Json(name = "channel_username") val channelUsername: String? = null,
  @Json(name = "is_public") val isPublic: Boolean = true,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null,
  @Json(name = "avatar_is_heavy") val avatarIsHeavy: Boolean = false,
  @Json(name = "avatar_color") val avatarColor: String? = null,
  @Json(name = "member_count") val memberCount: Int = 0,
  @Json(name = "is_verified_blue") val isVerifiedBlue: Boolean = false,
  @Json(name = "is_premium_yellow") val isPremiumYellow: Boolean = false,
  @Json(name = "yellow_badge_expires_at") val yellowBadgeExpiresAt: String? = null,
  @Json(name = "yellow_badge_from_owner") val yellowBadgeFromOwner: Boolean = false,
  @Json(name = "is_banned") val isBanned: Boolean = false,
  @Json(name = "ban_reason") val banReason: String? = null,
)

@JsonClass(generateAdapter = true)
data class PublicChatPreviewResponseDto(
  @Json(name = "is_member") val isMember: Boolean = false,
  @Json(name = "is_preview") val isPreview: Boolean = true,
  val chat: ChatDto? = null,
  val messages: List<MessageDto> = emptyList(),
  @Json(name = "has_more") val hasMore: Boolean = false,
  @Json(name = "invite_code") val inviteCode: String? = null,
  @Json(name = "around_id") val aroundId: Long? = null,
  @Json(name = "target_found") val targetFound: Boolean? = null,
  @Json(name = "has_more_before") val hasMoreBefore: Boolean? = null,
  @Json(name = "has_more_after") val hasMoreAfter: Boolean? = null,
  @Json(name = "oldest_id") val oldestId: Long? = null,
  @Json(name = "newest_id") val newestId: Long? = null,
)

@JsonClass(generateAdapter = true)
data class ResolveResponseDto(
  @Json(name = "entity_type") val entityType: String,
  val username: String? = null,
  @Json(name = "is_self") val isSelf: Boolean = false,
  val user: UserDto? = null,
  @Json(name = "existing_chat_id") val existingChatId: Long? = null,
  @Json(name = "existing_chat_has_messages") val existingChatHasMessages: Boolean = false,
  @Json(name = "is_member") val isMember: Boolean = false,
  @Json(name = "is_banned") val isBanned: Boolean = false,
  val chat: ChatDto? = null,
  @Json(name = "chat_preview") val chatPreview: ChatPreviewDto? = null,
)

// Wrapper Data Payloads
@JsonClass(generateAdapter = true)
data class UserWrapperDto(
  val user: UserDto,
  @Json(name = "existing_chat_id") val existingChatId: Long? = null,
  @Json(name = "existing_chat_has_messages") val existingChatHasMessages: Boolean = false,
)

fun ChatDto.canChangeChatSettings(): Boolean =
  type == "private" || type == "saved" || myRole == "owner" || (myPermissions?.get("can_change_info") == true)

@JsonClass(generateAdapter = true)
data class MeResponseDto(
  val user: UserDto,
  @Json(name = "owned_groups_channels_count") val ownedGroupsChannelsCount: Int = 0,
  @Json(name = "max_owned_groups_channels") val maxOwnedGroupsChannels: Int = 20,
)

@JsonClass(generateAdapter = true) data class SessionsWrapperDto(val sessions: List<SessionDto> = emptyList())

@JsonClass(generateAdapter = true) data class ContactsWrapperDto(val contacts: List<UserDto> = emptyList())

@JsonClass(generateAdapter = true) data class ContactWrapperDto(val contact: UserDto)

@JsonClass(generateAdapter = true) data class UsersWrapperDto(val users: List<UserDto> = emptyList())

@JsonClass(generateAdapter = true)
data class BlockedUsersWrapperDto(
  @Json(name = "blocked_users") val blockedUsers: List<UserDto> = emptyList()
)

@JsonClass(generateAdapter = true) data class ChatsWrapperDto(val chats: List<ChatDto> = emptyList())

@JsonClass(generateAdapter = true)
data class ChatWrapperDto(
  val chat: ChatDto,
  val created: Boolean? = null,
  @Json(name = "members_total") val membersTotal: Int? = null,
  @Json(name = "members_has_more") val membersHasMore: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class MembersPageResponseDto(
  @Json(name = "chat_id") val chatId: Long = 0L,
  val members: List<UserDto> = emptyList(),
  val count: Int = 0,
  val total: Int = 0,
  @Json(name = "has_more") val hasMore: Boolean = false,
  @Json(name = "next_offset") val nextOffset: Int = 0,
  @Json(name = "can_view_members") val canViewMembers: Boolean? = null,
  @Json(name = "can_view_admins") val canViewAdmins: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class DiscoverChannelsWrapperDto(
  val channels: List<DiscoverChannelDto> = emptyList(),
  val groups: List<DiscoverChannelDto> = emptyList(),
  val items: List<DiscoverChannelDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GlobalSearchResponseDto(
  val query: String = "",
  val users: List<UserDto> = emptyList(),
  val groups: List<DiscoverChannelDto> = emptyList(),
  val channels: List<DiscoverChannelDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class MessageWrapperDto(
  val message: MessageDto,
  val deduplicated: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SearchMessagesWrapperDto(val messages: List<MessageDto> = emptyList())

@JsonClass(generateAdapter = true)
data class MediaGalleryWrapperDto(
  @Json(name = "chat_id") val chatId: Long,
  val filter: String? = null,
  val count: Int = 0,
  @Json(name = "has_more") val hasMore: Boolean = false,
  @Json(name = "next_before_id") val nextBeforeId: Long? = null,
  @Json(name = "media_messages") val mediaMessages: List<MessageDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ReactionToggleResponseDto(
  @Json(name = "message_id") val messageId: Long,
  val action: String? = null,
  val emoji: String? = null,
  val reactions: List<ReactionDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class InviteLinkResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "invite_code") val inviteCode: String,
)

@JsonClass(generateAdapter = true)
data class ChatBansWrapperDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "banned_users") val bannedUsers: List<UserDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class PinnedWrapperDto(
  @Json(name = "pinned_message") val pinnedMessage: PinnedMessageDto? = null
)

@JsonClass(generateAdapter = true)
data class MuteResponseDto(@Json(name = "chat_id") val chatId: Long, @Json(name = "is_muted") val isMuted: Boolean)

@JsonClass(generateAdapter = true)
data class ReadResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "last_read_message_id") val lastReadMessageId: Long? = null,
  @Json(name = "unread_count") val unreadCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class ClearHistoryResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "cleared_before_message_id") val clearedBeforeMessageId: Long = 0L,
  @Json(name = "for_both") val forBoth: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class AddMembersResponseDto(
  @Json(name = "added_user_ids") val addedUserIds: List<Long> = emptyList(),
  @Json(name = "blocked_count") val blockedCount: Int = 0,
)

@JsonClass(generateAdapter = true) data class AdsWrapperDto(val ads: List<AdDto> = emptyList())

@JsonClass(generateAdapter = true)
data class ReportResponseDto(@Json(name = "report_id") val reportId: Long, val status: String? = null)

@JsonClass(generateAdapter = true)
data class LogoutResponseDto(@Json(name = "logged_out") val loggedOut: Boolean = true)

@JsonClass(generateAdapter = true)
data class DeletedResponseDto(val deleted: Boolean = true)

@JsonClass(generateAdapter = true)
data class PasswordChangedDto(@Json(name = "password_changed") val passwordChanged: Boolean = true)

@JsonClass(generateAdapter = true)
data class GenericActionResponseDto(
  @Json(name = "revoked_count") val revokedCount: Int? = null,
  @Json(name = "revoked_session_id") val revokedSessionId: Long? = null,
  @Json(name = "deleted_contact_id") val deletedContactId: Long? = null,
  @Json(name = "blocked_user_id") val blockedUserId: Long? = null,
  @Json(name = "unblocked_user_id") val unblockedUserId: Long? = null,
  @Json(name = "is_blocked") val isBlocked: Boolean? = null,
  @Json(name = "left_chat_id") val leftChatId: Long? = null,
  @Json(name = "deleted_chat_id") val deletedChatId: Long? = null,
  @Json(name = "removed_user_id") val removedUserId: Long? = null,
  @Json(name = "new_owner_id") val newOwnerId: Long? = null,
  @Json(name = "banned_user_id") val bannedUserId: Long? = null,
  @Json(name = "unbanned_user_id") val unbannedUserId: Long? = null,
  @Json(name = "deleted_message_id") val deletedMessageId: Long? = null,
  @Json(name = "permanently_deleted") val permanentlyDeleted: Boolean? = null,
  @Json(name = "chat_id") val chatId: Long? = null,
  val tracked: Boolean? = null,
)

// Request Bodies
@JsonClass(generateAdapter = true)
data class RegisterRequest(
  val phone: String,
  @Json(name = "full_name") val fullName: String,
  val password: String,
  val username: String? = null,
  @Json(name = "device_name") val deviceName: String? = null,
  val platform: String = "android",
)

@JsonClass(generateAdapter = true)
data class LoginRequest(
  val phone: String,
  val password: String,
  @Json(name = "device_name") val deviceName: String? = null,
  val platform: String = "android",
)

@JsonClass(generateAdapter = true)
data class UpdateProfileRequest(
  @Json(name = "full_name") val fullName: String? = null,
  val bio: String? = null,
  val username: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null,
  @Json(name = "birth_date") val birthDate: String? = null,
  @Json(name = "phone_privacy") val phonePrivacy: String? = null,
  @Json(name = "last_seen_privacy") val lastSeenPrivacy: String? = null,
  @Json(name = "avatar_privacy") val avatarPrivacy: String? = null,
  @Json(name = "birthday_privacy") val birthdayPrivacy: String? = null,
  @Json(name = "forward_privacy") val forwardPrivacy: String? = null,
  @Json(name = "call_privacy") val callPrivacy: String? = null,
  @Json(name = "group_invite_privacy") val groupInvitePrivacy: String? = null,
)

@JsonClass(generateAdapter = true)
data class DeleteAccountRequest(val password: String)

@JsonClass(generateAdapter = true)
data class ChangePasswordRequest(
  @Json(name = "current_password") val currentPassword: String,
  @Json(name = "new_password") val newPassword: String,
  @Json(name = "revoke_other_sessions") val revokeOtherSessions: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class ChangePhoneRequest(
  @Json(name = "current_password") val currentPassword: String,
  @Json(name = "new_phone") val newPhone: String,
)

@JsonClass(generateAdapter = true)
data class AddContactRequest(
  val phone: String? = null,
  val username: String? = null,
  @Json(name = "user_id") val userId: Long? = null,
  @Json(name = "custom_name") val customName: String? = null,
)

@JsonClass(generateAdapter = true)
data class StartPrivateChatRequest(
  @Json(name = "peer_user_id") val peerUserId: Long? = null,
  val phone: String? = null,
  val username: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreateGroupRequest(
  val title: String,
  val description: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null,
  @Json(name = "is_public") val isPublic: Boolean = false,
  val username: String? = null,
  @Json(name = "allow_glass_messages") val allowGlassMessages: Boolean = true,
  @Json(name = "member_ids") val memberIds: List<Long>? = null,
)

@JsonClass(generateAdapter = true)
data class CreateChannelRequest(
  val title: String,
  val description: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null,
  val username: String? = null,
  @Json(name = "is_public") val isPublic: Boolean = true,
  @Json(name = "subscriber_ids") val subscriberIds: List<Long>? = null,
)

@JsonClass(generateAdapter = true)
data class UpdateChatRequest(
  val title: String? = null,
  val description: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null,
  @Json(name = "is_public") val isPublic: Boolean? = null,
  @Json(name = "channel_username") val channelUsername: String? = null,
  @Json(name = "history_visible") val historyVisible: Boolean? = null,
  @Json(name = "allow_glass_messages") val allowGlassMessages: Boolean? = null,
  @Json(name = "slow_mode_seconds") val slowModeSeconds: Int? = null,
  @Json(name = "member_permissions") val memberPermissions: MemberPermissionsDto? = null,
  @Json(name = "reactions_mode") val reactionsMode: String? = null,
  @Json(name = "allowed_reactions") val allowedReactions: List<String>? = null,
  @Json(name = "sign_messages") val signMessages: Boolean? = null,
  @Json(name = "protect_content") val protectContent: Boolean? = null,
  @Json(name = "members_can_see_invite_link") val membersCanSeeInviteLink: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class AddMembersRequest(
  @Json(name = "user_ids") val userIds: List<Long>? = null,
  @Json(name = "user_id") val userId: Long? = null,
  val phone: String? = null,
)

@JsonClass(generateAdapter = true)
data class AdminPromoteRequest(
  @Json(name = "user_id") val userId: Long,
  val role: String,
  @Json(name = "custom_title") val customTitle: String? = null,
  val permissions: Map<String, Boolean>? = null,
)

@JsonClass(generateAdapter = true)
data class TransferOwnerRequest(@Json(name = "target_user_id") val targetUserId: Long)

@JsonClass(generateAdapter = true)
data class BanMemberRequest(@Json(name = "user_id") val userId: Long, val reason: String? = null)

@JsonClass(generateAdapter = true)
data class MarkReadRequest(@Json(name = "last_read_message_id") val lastReadMessageId: Long? = null)

@JsonClass(generateAdapter = true)
data class TypingRequest(@Json(name = "is_typing") val isTyping: Boolean = true)

@JsonClass(generateAdapter = true)
data class MuteRequest(@Json(name = "is_muted") val isMuted: Boolean? = null)

@JsonClass(generateAdapter = true)
data class PinChatRequest(@Json(name = "is_pinned") val isPinned: Boolean? = null)

@JsonClass(generateAdapter = true)
data class PinChatResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "is_pinned") val isPinned: Boolean = false,
  @Json(name = "pinned_at") val pinnedAt: String? = null,
  @Json(name = "is_archived") val isArchived: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class PinMessageRequest(
  @Json(name = "message_id") val messageId: Long,
  @Json(name = "pin_for_both") val pinForBoth: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class UnpinMessageRequest(
  @Json(name = "unpin_for_both") val unpinForBoth: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class BulkDeleteMessagesRequest(
  @Json(name = "message_ids") val messageIds: List<Long>,
)

@JsonClass(generateAdapter = true)
data class BulkDeleteResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "deleted_message_ids") val deletedMessageIds: List<Long> = emptyList(),
  @Json(name = "skipped_message_ids") val skippedMessageIds: List<Long> = emptyList(),
  @Json(name = "deleted_count") val deletedCount: Int = 0,
  @Json(name = "permanently_deleted") val permanentlyDeleted: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class MediaThumbResponseDto(
  @Json(name = "msg_id") val msgId: Long = 0L,
  val thumb: String? = null,
  val width: Int? = null,
  val height: Int? = null,
)

@JsonClass(generateAdapter = true)
data class SaveMediaThumbRequest(
  @Json(name = "msg_id") val msgId: Long,
  val thumb: String? = null,
  val width: Int? = null,
  val height: Int? = null,
)

@JsonClass(generateAdapter = true)
data class ClearHistoryRequest(@Json(name = "for_both") val forBoth: Boolean = false)

@JsonClass(generateAdapter = true)
data class SendMessageRequest(
  @Json(name = "message_type") val messageType: String = "text",
  val body: String? = null,
  @Json(name = "media_url") val mediaUrl: String? = null,
  @Json(name = "media_type") val mediaType: String? = null,
  @Json(name = "media_filename") val mediaFilename: String? = null,
  @Json(name = "media_size_bytes") val mediaSizeBytes: Long? = null,
  @Json(name = "is_voice") val isVoice: Boolean? = null,
  @Json(name = "is_gif") val isGif: Boolean? = null,
  @Json(name = "duration_sec") val durationSec: Int? = null,
  val waveform: List<Int>? = null,
  @Json(name = "media_thumb") val mediaThumb: String? = null,
  @Json(name = "media_width") val mediaWidth: Int? = null,
  @Json(name = "media_height") val mediaHeight: Int? = null,
  @Json(name = "contact_user_id") val contactUserId: Long? = null,
  @Json(name = "reply_to_id") val replyToId: Long? = null,
  @Json(name = "is_silent") val isSilent: Boolean = false,
  @Json(name = "scheduled_at") val scheduledAt: String? = null,
  @Json(name = "client_msg_id") val clientMsgId: String? = null,
)

@JsonClass(generateAdapter = true)
data class ForwardMessageRequest(@Json(name = "message_id") val messageId: Long)

@JsonClass(generateAdapter = true)
data class ReactionToggleRequest(val emoji: String)

@JsonClass(generateAdapter = true)
data class EditMessageRequest(val body: String)

@JsonClass(generateAdapter = true)
data class ReportRequest(
  @Json(name = "target_type") val targetType: String,
  @Json(name = "target_id") val targetId: Long,
  @Json(name = "chat_id") val chatId: Long? = null,
  val reason: String,
  val details: String? = null,
)

// ==================== v3.4.1 New DTOs ====================

@JsonClass(generateAdapter = true)
data class EmojiStatusRequest(
  val emoji: String? = null,
  @Json(name = "duration_minutes") val durationMinutes: Int? = null,
)

@JsonClass(generateAdapter = true)
data class EmojiStatusResponseDto(
  @Json(name = "status_emoji") val statusEmoji: String? = null,
  @Json(name = "expires_at") val expiresAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ArchiveChatRequest(val archived: Boolean)

@JsonClass(generateAdapter = true)
data class ArchiveChatResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "is_archived") val isArchived: Boolean = false,
  @Json(name = "is_pinned") val isPinned: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class MarkUnreadRequest(val unread: Boolean)

@JsonClass(generateAdapter = true)
data class MarkUnreadResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "is_marked_unread") val isMarkedUnread: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class AutoDeleteRequest(val seconds: Int)

@JsonClass(generateAdapter = true)
data class AutoDeleteResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "auto_delete_seconds") val autoDeleteSeconds: Int = 0,
)

@JsonClass(generateAdapter = true)
data class ChatThemeRequest(@Json(name = "theme_color") val themeColor: String)

@JsonClass(generateAdapter = true)
data class ChatThemeResponseDto(
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "theme_color") val themeColor: String = "default",
)

@JsonClass(generateAdapter = true)
data class StarMessageRequest(val starred: Boolean = true)

@JsonClass(generateAdapter = true)
data class StarMessageResponseDto(
  @Json(name = "message_id") val messageId: Long? = null,
  @Json(name = "is_starred") val isStarred: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class StarredMessagesWrapperDto(
  @Json(name = "starred_messages") val starredMessages: List<MessageDto> = emptyList(),
  val messages: List<MessageDto> = emptyList(),
) {
  val allMessages: List<MessageDto> get() = starredMessages.ifEmpty { messages }
}

@JsonClass(generateAdapter = true)
data class MessageReaderDto(
  val id: Long? = null,
  @Json(name = "user_id") val userId: Long? = null,
  @Json(name = "full_name") val fullName: String = "",
  val username: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_is_heavy") val avatarIsHeavy: Boolean = false,
  @Json(name = "avatar_color") val avatarColor: String? = null,
  @Json(name = "is_verified_blue") val isVerifiedBlue: Boolean = false,
  @Json(name = "is_premium_yellow") val isPremiumYellow: Boolean = false,
  @Json(name = "yellow_badge_expires_at") val yellowBadgeExpiresAt: String? = null,
  @Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "status_emoji") val statusEmoji: String? = null,
  @Json(name = "custom_title") val customTitle: String? = null,
  @Json(name = "seen_at") val seenAt: String? = null,
) {
  val effectiveId: Long get() = userId ?: id ?: 0L
}

@JsonClass(generateAdapter = true)
data class ReadersWrapperDto(
  val readers: List<MessageReaderDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ScheduledMessageDto(
  val id: Long,
  @Json(name = "chat_id") val chatId: Long? = null,
  @Json(name = "message_type") val messageType: String = "text",
  val body: String? = null,
  @Json(name = "media_url") val mediaUrl: String? = null,
  @Json(name = "is_silent") val isSilent: Boolean = false,
  @Json(name = "scheduled_at") val scheduledAt: String? = null,
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ScheduledWrapperDto(
  @Json(name = "scheduled_messages") val scheduledMessages: List<ScheduledMessageDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ChatFolderDto(
  val id: Long,
  val title: String = "",
  val icon: String = "📁",
  @Json(name = "chat_ids") val chatIds: List<Long> = emptyList(),
  @Json(name = "sort_order") val sortOrder: Int = 0,
)

@JsonClass(generateAdapter = true)
data class FoldersWrapperDto(
  val folders: List<ChatFolderDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class FolderWrapperDto(
  val folder: ChatFolderDto,
)

@JsonClass(generateAdapter = true)
data class SaveFolderRequest(
  val id: Long? = null,
  val title: String,
  val icon: String = "📁",
  @Json(name = "chat_ids") val chatIds: List<Long> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CreatePollRequest(
  val question: String,
  val options: List<String>,
  @Json(name = "is_anonymous") val isAnonymous: Boolean = true,
  @Json(name = "allows_multiple") val allowsMultiple: Boolean = false,
  @Json(name = "is_quiz") val isQuiz: Boolean = false,
  @Json(name = "correct_option_index") val correctOptionIndex: Int? = null,
  val explanation: String? = null,
  @Json(name = "is_silent") val isSilent: Boolean = false,
  @Json(name = "reply_to_id") val replyToId: Long? = null,
  @Json(name = "client_msg_id") val clientMsgId: String? = null,
)

@JsonClass(generateAdapter = true)
data class PollVoteRequest(
  @Json(name = "option_indexes") val optionIndexes: List<Int>,
)

@JsonClass(generateAdapter = true)
data class PollWrapperDto(
  val poll: PollDto,
  @Json(name = "message_id") val messageId: Long? = null,
)

@JsonClass(generateAdapter = true)
data class PollVoterDto(
  @Json(name = "user_id") val userId: Long? = null,
  val id: Long? = null,
  @Json(name = "full_name") val fullName: String = "",
  val username: String? = null,
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "avatar_is_heavy") val avatarIsHeavy: Boolean = false,
  @Json(name = "avatar_color") val avatarColor: String? = null,
  @Json(name = "is_verified_blue") val isVerifiedBlue: Boolean = false,
  @Json(name = "is_premium_yellow") val isPremiumYellow: Boolean = false,
  @Json(name = "yellow_badge_expires_at") val yellowBadgeExpiresAt: String? = null,
  @Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "status_emoji") val statusEmoji: String? = null,
  @Json(name = "voted_at") val votedAt: String? = null,
) {
  val effectiveId: Long get() = userId ?: id ?: 0L
}

@JsonClass(generateAdapter = true)
data class PollOptionVotersDto(
  val index: Int = 0,
  val text: String = "",
  val voters: List<PollVoterDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class PollVotersWrapperDto(
  @Json(name = "options") val options: List<PollOptionVotersDto> = emptyList(),
  val voters: Map<String, List<PollVoterDto>> = emptyMap(),
)

// ==================== v3.7.4 Saved GIFs Sync DTOs ====================

@JsonClass(generateAdapter = true)
data class SavedGifDto(
  val id: Long = 0L,
  @Json(name = "url") val url: String? = null,
  @Json(name = "media_url") val mediaUrl: String? = null,
  @Json(name = "type") val type: String? = null,
  @Json(name = "media_type") val mediaType: String? = null,
  @Json(name = "filename") val filename: String? = null,
  @Json(name = "media_filename") val mediaFilename: String? = null,
  @Json(name = "format") val format: String? = null,
  @Json(name = "media_format") val mediaFormat: String? = null,
  @Json(name = "mime") val mime: String? = null,
  @Json(name = "media_mime") val mediaMime: String? = null,
  @Json(name = "size_bytes") val sizeBytes: Long? = null,
  @Json(name = "media_size_bytes") val mediaSizeBytes: Long? = null,
  @Json(name = "duration_sec") val durationSec: Double? = null,
  @Json(name = "is_video") val isVideo: Boolean? = null,
  val thumb: String? = null,
  val width: Int? = null,
  val height: Int? = null,
  @Json(name = "created_at") val createdAt: String? = null,
) {
  val effectiveUrl: String
    get() = (url?.takeIf { it.isNotBlank() } ?: mediaUrl.orEmpty()).trim()

  val effectiveFilename: String?
    get() = filename?.takeIf { it.isNotBlank() } ?: mediaFilename?.takeIf { it.isNotBlank() }

  val effectiveFormat: String?
    get() = format?.takeIf { it.isNotBlank() } ?: mediaFormat?.takeIf { it.isNotBlank() }

  val effectiveMime: String?
    get() = mime?.takeIf { it.isNotBlank() } ?: mediaMime?.takeIf { it.isNotBlank() }

  val effectiveSizeBytes: Long?
    get() = sizeBytes ?: mediaSizeBytes

  val effectiveType: String?
    get() = type?.takeIf { it.isNotBlank() } ?: mediaType?.takeIf { it.isNotBlank() }

  val effectiveDurationSec: Int
    get() = durationSec?.let { kotlin.math.round(it).toInt().coerceAtLeast(0) } ?: 0

  val effectiveIsVideo: Boolean
    get() =
      isVideo == true ||
        effectiveType.equals("video", ignoreCase = true) ||
        effectiveMime.orEmpty().startsWith("video/", ignoreCase = true)
}

@JsonClass(generateAdapter = true)
data class SavedGifsResponse(
  val gifs: List<SavedGifDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SaveGifResponse(
  val gif: SavedGifDto? = null,
)

@JsonClass(generateAdapter = true)
data class SaveGifRequest(
  @Json(name = "url") val url: String,
  @Json(name = "media_url") val mediaUrl: String,
  @Json(name = "type") val type: String? = null,
  @Json(name = "media_type") val mediaType: String? = null,
  @Json(name = "filename") val filename: String? = null,
  @Json(name = "media_filename") val mediaFilename: String? = null,
  @Json(name = "format") val format: String? = null,
  @Json(name = "media_format") val mediaFormat: String? = null,
  @Json(name = "mime") val mime: String? = null,
  @Json(name = "media_mime") val mediaMime: String? = null,
  @Json(name = "size_bytes") val sizeBytes: Long? = null,
  @Json(name = "media_size_bytes") val mediaSizeBytes: Long? = null,
  @Json(name = "duration_sec") val durationSec: Double? = null,
  @Json(name = "is_video") val isVideo: Boolean = false,
  val thumb: String? = null,
  val width: Int? = null,
  val height: Int? = null,
)

@JsonClass(generateAdapter = true)
data class DeleteGifRequest(
  val id: Long? = null,
  @Json(name = "url") val url: String? = null,
  @Json(name = "media_url") val mediaUrl: String? = null,
)

// Pure P2P WebRTC Calls (Voice / Video / Group / Channel)
@JsonClass(generateAdapter = true)
data class IceServerDto(
  val urls: List<String> = emptyList(),
  val username: String? = null,
  val credential: String? = null,
)

@JsonClass(generateAdapter = true)
data class CallParticipantDto(
  @Json(name = "user_id") val userId: Long,
  val username: String? = "",
  @Json(name = "full_name") val fullName: String = "",
  @Json(name = "avatar_url") val avatarUrl: String? = null,
  @Json(name = "role") val role: String = "member",
  @Json(name = "chat_role") val chatRole: String = "member",
  val state: String = "joined",
  @Json(name = "can_speak") val canSpeak: Boolean = true,
  @Json(name = "hand_raised") val handRaised: Boolean = false,
  @Json(name = "is_muted") val isMuted: Boolean = false,
  @Json(name = "is_video_on") val isVideoOn: Boolean = false,
  @Json(name = "is_online") val isOnline: Boolean = true,
  @Json(name = "joined_at") val joinedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CallSummaryDto(
  val id: Long,
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "chat_title") val chatTitle: String = "",
  @Json(name = "chat_type") val chatType: String = "private",
  @Json(name = "chat_avatar_url") val chatAvatarUrl: String? = null,
  @Json(name = "call_type") val callType: String = "voice",
  val status: String = "ringing",
  @Json(name = "initiator_id") val initiatorId: Long = 0L,
  @Json(name = "initiator_name") val initiatorName: String = "",
  @Json(name = "initiator_avatar_url") val initiatorAvatarUrl: String? = null,
  @Json(name = "participant_count") val participantCount: Int = 0,
  @Json(name = "started_at") val startedAt: String? = null,
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CallDetailDto(
  val id: Long,
  @Json(name = "chat_id") val chatId: Long,
  @Json(name = "chat_title") val chatTitle: String = "",
  @Json(name = "chat_type") val chatType: String = "private",
  @Json(name = "chat_avatar_url") val chatAvatarUrl: String? = null,
  @Json(name = "call_type") val callType: String = "voice",
  val status: String = "active",
  @Json(name = "initiator_id") val initiatorId: Long = 0L,
  @Json(name = "is_admin") val isAdmin: Boolean = false,
  @Json(name = "can_manage") val canManage: Boolean = false,
  @Json(name = "my_state") val myState: String? = null,
  @Json(name = "is_kicked") val isKicked: Boolean = false,
  @Json(name = "can_speak") val canSpeak: Boolean = true,
  val participants: List<CallParticipantDto> = emptyList(),
  @Json(name = "ice_servers") val iceServers: List<IceServerDto> = emptyList(),
  @Json(name = "started_at") val startedAt: String? = null,
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CallSignalDto(
  val id: Long = 0L,
  @Json(name = "from_user_id") val fromUserId: Long,
  @Json(name = "to_user_id") val toUserId: Long,
  val type: String,
  val payload: String = "",
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CallActionResponseDto(
  val ok: Boolean = true,
  val call: CallDetailDto? = null,
  @Json(name = "call_summary") val callSummary: CallSummaryDto? = null,
  val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class CallPollResponseDto(
  val call: CallDetailDto? = null,
  val status: String = "active",
  val participants: List<CallParticipantDto> = emptyList(),
  val signals: List<CallSignalDto> = emptyList(),
  @Json(name = "latest_signal_id") val latestSignalId: Long = 0L,
  @Json(name = "ice_servers") val iceServers: List<IceServerDto> = emptyList(),
  @Json(name = "can_manage") val canManage: Boolean = false,
  @Json(name = "my_state") val myState: String? = null,
  @Json(name = "is_kicked") val isKicked: Boolean = false,
  @Json(name = "ended_reason") val endedReason: String? = null,
)

@JsonClass(generateAdapter = true)
data class ActiveCallsResponseDto(
  @Json(name = "active_calls") val activeCalls: List<CallSummaryDto> = emptyList(),
  val call: CallSummaryDto? = null,
  @Json(name = "incoming_call") val incomingCall: CallSummaryDto? = null,
)

@JsonClass(generateAdapter = true)
data class StartCallRequest(
  @Json(name = "call_type") val callType: String = "voice",
)

@JsonClass(generateAdapter = true)
data class JoinCallRequest(
  @Json(name = "is_video_on") val isVideoOn: Boolean = false,
  @Json(name = "is_muted") val isMuted: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class LeaveCallRequest(
  @Json(name = "end_for_all") val endForAll: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SendCallSignalRequest(
  @Json(name = "to_user_id") val toUserId: Long,
  @Json(name = "type") val type: String,
  @Json(name = "signal_type") val signalType: String = type,
  val payload: String,
)

@JsonClass(generateAdapter = true)
data class UpdateCallStateRequest(
  @Json(name = "is_muted") val isMuted: Boolean? = null,
  @Json(name = "is_video_on") val isVideoOn: Boolean? = null,
  @Json(name = "hand_raised") val handRaised: Boolean? = null,
  @Json(name = "target_user_id") val targetUserId: Long? = null,
  @Json(name = "can_speak") val canSpeak: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class KickCallParticipantRequest(
  @Json(name = "target_user_id") val targetUserId: Long,
  @Json(name = "user_id") val userId: Long = targetUserId,
)



