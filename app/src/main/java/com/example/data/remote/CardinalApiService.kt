package com.example.data.remote

import com.example.data.model.*
import retrofit2.Response
import retrofit2.http.*

interface CardinalApiService {

  // 5.1 Health
  @GET("health") suspend fun getHealth(): Response<ApiEnvelope<HealthDto>>

  // 5.2 Auth & Sessions
  @GET("auth/registration-status")
  suspend fun getRegistrationStatus(): Response<ApiEnvelope<RegistrationStatusDto>>

  @POST("auth/register")
  suspend fun register(@Body body: RegisterRequest): Response<ApiEnvelope<AuthResponseDto>>

  @POST("auth/login")
  suspend fun login(@Body body: LoginRequest): Response<ApiEnvelope<AuthResponseDto>>

  @POST("auth/logout")
  suspend fun logout(): Response<ApiEnvelope<LogoutResponseDto>>

  @GET("auth/sessions")
  suspend fun getSessions(): Response<ApiEnvelope<SessionsWrapperDto>>

  @DELETE("auth/sessions/{target}")
  suspend fun revokeSession(
    @Path("target") target: String
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  // 5.3 Users, Profile, Contacts, Search, Heartbeat, Block
  @GET("users/me") suspend fun getMe(): Response<ApiEnvelope<MeResponseDto>>

  @PUT("users/me")
  suspend fun updateMe(@Body body: UpdateProfileRequest): Response<ApiEnvelope<UserWrapperDto>>

  @PUT("users/me/emoji-status")
  suspend fun updateEmojiStatus(
    @Body body: EmojiStatusRequest
  ): Response<ApiEnvelope<EmojiStatusResponseDto>>

  @POST("users/me/delete")
  suspend fun deleteAccount(@Body body: DeleteAccountRequest): Response<ApiEnvelope<DeletedResponseDto>>

  @HTTP(method = "DELETE", path = "users/me", hasBody = true)
  suspend fun deleteAccountDelete(@Body body: DeleteAccountRequest): Response<ApiEnvelope<DeletedResponseDto>>

  @PUT("users/me/password")
  suspend fun changePassword(
    @Body body: ChangePasswordRequest
  ): Response<ApiEnvelope<PasswordChangedDto>>

  @PUT("users/me/phone")
  suspend fun changePhone(@Body body: ChangePhoneRequest): Response<ApiEnvelope<UserWrapperDto>>

  @GET("users/contacts")
  suspend fun getContacts(
    @Query("q") query: String? = null,
    @Query("limit") limit: Int = 60,
  ): Response<ApiEnvelope<ContactsWrapperDto>>

  @POST("users/contacts")
  suspend fun addContact(@Body body: AddContactRequest): Response<ApiEnvelope<ContactWrapperDto>>

  @DELETE("users/contacts/{id}")
  suspend fun deleteContact(
    @Path("id") id: Long
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @GET("users/search")
  suspend fun searchUsers(
    @Query("q") query: String? = null,
    @Query("limit") limit: Int = 25,
  ): Response<ApiEnvelope<UsersWrapperDto>>

  @GET("users/blocked")
  suspend fun getBlockedUsers(): Response<ApiEnvelope<BlockedUsersWrapperDto>>

  @POST("users/heartbeat")
  suspend fun heartbeat(): Response<ApiEnvelope<OnlineUserStatusDto>>

  @POST("users/{id}/block")
  suspend fun blockUser(@Path("id") id: Long): Response<ApiEnvelope<GenericActionResponseDto>>

  @DELETE("users/{id}/block")
  suspend fun unblockUser(@Path("id") id: Long): Response<ApiEnvelope<GenericActionResponseDto>>

  @GET("users/{id}")
  suspend fun getUser(@Path("id") id: Long): Response<ApiEnvelope<UserWrapperDto>>

  // 5.4 Chats, Groups, Channels, Admins, Invite, Bans
  @GET("chats") suspend fun getChats(): Response<ApiEnvelope<ChatsWrapperDto>>

  @POST("chats/private")
  suspend fun startPrivateChat(
    @Body body: StartPrivateChatRequest
  ): Response<ApiEnvelope<ChatWrapperDto>>

  @POST("chats/group")
  suspend fun createGroup(@Body body: CreateGroupRequest): Response<ApiEnvelope<ChatWrapperDto>>

  @POST("chats/channel")
  suspend fun createChannel(@Body body: CreateChannelRequest): Response<ApiEnvelope<ChatWrapperDto>>

  @GET("channels/discover")
  suspend fun discoverChannels(
    @Query("q") query: String? = null,
    @Query("type") type: String = "all",
    @Query("limit") limit: Int = 30,
  ): Response<ApiEnvelope<DiscoverChannelsWrapperDto>>

  @GET("search/global")
  suspend fun searchGlobal(
    @Query("q") query: String,
    @Query("limit") limit: Int = 15,
  ): Response<ApiEnvelope<GlobalSearchResponseDto>>

  @GET("chats/{id}/preview")
  suspend fun previewPublicChat(
    @Path("id") id: Long,
    @Query("limit") limit: Int = 25,
    @Query("around_id") aroundId: Long? = null,
  ): Response<ApiEnvelope<PublicChatPreviewResponseDto>>

  @POST("chats/{id}/join")
  suspend fun joinChat(
    @Path("id") id: Long,
    @Body body: Map<String, String> = emptyMap(),
  ): Response<ApiEnvelope<ChatWrapperDto>>

  @POST("chats/{id}/leave")
  suspend fun leaveChat(@Path("id") id: Long): Response<ApiEnvelope<GenericActionResponseDto>>

  @GET("chats/{id}")
  suspend fun getChatDetail(
    @Path("id") id: Long,
    @Query("members_limit") membersLimit: Int? = null,
  ): Response<ApiEnvelope<ChatWrapperDto>>

  @GET("chats/{id}/members")
  suspend fun getChatMembers(
    @Path("id") id: Long,
    @Query("limit") limit: Int = 20,
    @Query("offset") offset: Int = 0,
    @Query("q") query: String? = null,
  ): Response<ApiEnvelope<MembersPageResponseDto>>

  @PUT("chats/{id}")
  suspend fun updateChat(
    @Path("id") id: Long,
    @Body body: UpdateChatRequest,
  ): Response<ApiEnvelope<ChatWrapperDto>>

  @DELETE("chats/{id}")
  suspend fun deleteChat(@Path("id") id: Long): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("chats/{id}/members")
  suspend fun addMembers(
    @Path("id") id: Long,
    @Body body: AddMembersRequest,
  ): Response<ApiEnvelope<AddMembersResponseDto>>

  @DELETE("chats/{id}/members/{uid}")
  suspend fun removeMember(
    @Path("id") id: Long,
    @Path("uid") uid: Long,
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("chats/{id}/admins")
  suspend fun setAdmin(
    @Path("id") id: Long,
    @Body body: AdminPromoteRequest,
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("chats/{id}/transfer-owner")
  suspend fun transferOwner(
    @Path("id") id: Long,
    @Body body: TransferOwnerRequest,
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("chats/{id}/invite-link")
  suspend fun regenerateInviteLink(
    @Path("id") id: Long
  ): Response<ApiEnvelope<InviteLinkResponseDto>>

  @GET("chats/invite/{code}")
  suspend fun previewByInvite(
    @Path("code") code: String,
    @Query("around_id") aroundId: Long? = null,
  ): Response<ApiEnvelope<PublicChatPreviewResponseDto>>

  @GET("chats/invite")
  suspend fun previewByInviteQuery(
    @Query("code") code: String,
    @Query("around_id") aroundId: Long? = null,
  ): Response<ApiEnvelope<PublicChatPreviewResponseDto>>

  @POST("chats/invite/{code}")
  suspend fun joinByInvite(
    @Path("code") code: String,
    @Body body: Map<String, String> = mapOf("code" to code),
  ): Response<ApiEnvelope<ChatWrapperDto>>

  @GET("chats/{id}/bans")
  suspend fun getChatBans(@Path("id") id: Long): Response<ApiEnvelope<ChatBansWrapperDto>>

  @POST("chats/{id}/bans")
  suspend fun banMember(
    @Path("id") id: Long,
    @Body body: BanMemberRequest,
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @DELETE("chats/{id}/bans/{uid}")
  suspend fun unbanMember(
    @Path("id") id: Long,
    @Path("uid") uid: Long,
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("chats/{id}/read")
  suspend fun markRead(
    @Path("id") id: Long,
    @Body body: MarkReadRequest,
  ): Response<ApiEnvelope<ReadResponseDto>>

  @POST("chats/{id}/mentions/read")
  suspend fun markMentionRead(
    @Path("id") id: Long,
    @Body body: MarkMentionReadRequest,
  ): Response<ApiEnvelope<MarkMentionReadResponseDto>>

  @POST("chats/{id}/reactions/read")
  suspend fun markReactionsRead(
    @Path("id") id: Long,
    @Body body: MarkReactionReadRequest,
  ): Response<ApiEnvelope<MarkReactionReadResponseDto>>

  @POST("chats/{id}/typing")
  suspend fun sendTyping(
    @Path("id") id: Long,
    @Body body: TypingRequest = TypingRequest(true),
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("chats/{id}/mute")
  suspend fun toggleMute(
    @Path("id") id: Long,
    @Body body: MuteRequest = MuteRequest(),
  ): Response<ApiEnvelope<MuteResponseDto>>

  @POST("chats/{id}/pin-chat")
  suspend fun togglePinChat(
    @Path("id") id: Long,
    @Body body: PinChatRequest = PinChatRequest(),
  ): Response<ApiEnvelope<PinChatResponseDto>>

  @POST("chats/{id}/archive")
  suspend fun archiveChat(
    @Path("id") id: Long,
    @Body body: ArchiveChatRequest,
  ): Response<ApiEnvelope<ArchiveChatResponseDto>>

  @POST("chats/{id}/mark-unread")
  suspend fun markChatUnread(
    @Path("id") id: Long,
    @Body body: MarkUnreadRequest,
  ): Response<ApiEnvelope<MarkUnreadResponseDto>>

  @PUT("chats/{id}/auto-delete")
  suspend fun setChatAutoDelete(
    @Path("id") id: Long,
    @Body body: AutoDeleteRequest,
  ): Response<ApiEnvelope<AutoDeleteResponseDto>>

  @PUT("chats/{id}/theme")
  suspend fun setChatTheme(
    @Path("id") id: Long,
    @Body body: ChatThemeRequest,
  ): Response<ApiEnvelope<ChatThemeResponseDto>>

  @POST("chats/{id}/pin")
  suspend fun pinMessage(
    @Path("id") id: Long,
    @Body body: PinMessageRequest,
  ): Response<ApiEnvelope<PinnedWrapperDto>>

  @HTTP(method = "DELETE", path = "chats/{id}/pin", hasBody = true)
  suspend fun unpinMessage(
    @Path("id") id: Long,
    @Body body: UnpinMessageRequest = UnpinMessageRequest(),
  ): Response<ApiEnvelope<PinnedWrapperDto>>

  @GET("chats/{id}/media")
  suspend fun getChatMedia(
    @Path("id") id: Long,
    @Query("type") type: String = "all",
    @Query("limit") limit: Int = 20,
    @Query("before_id") beforeId: Long? = null,
  ): Response<ApiEnvelope<MediaGalleryWrapperDto>>

  @POST("chats/{id}/clear-history")
  suspend fun clearHistory(
    @Path("id") id: Long,
    @Body body: ClearHistoryRequest,
  ): Response<ApiEnvelope<ClearHistoryResponseDto>>

  // 5.5 Scheduled Messages (v3.4.1)
  @GET("chats/{id}/scheduled")
  suspend fun getScheduledMessages(
    @Path("id") id: Long
  ): Response<ApiEnvelope<ScheduledWrapperDto>>

  @POST("scheduled/{id}/send-now")
  suspend fun sendScheduledNow(
    @Path("id") id: Long
  ): Response<ApiEnvelope<MessageWrapperDto>>

  @DELETE("scheduled/{id}")
  suspend fun deleteScheduledMessage(
    @Path("id") id: Long
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  // 5.6 Custom Chat Folders (v3.4.1)
  @GET("folders")
  suspend fun getFolders(): Response<ApiEnvelope<FoldersWrapperDto>>

  @POST("folders")
  suspend fun saveFolder(
    @Body body: SaveFolderRequest
  ): Response<ApiEnvelope<FolderWrapperDto>>

  @DELETE("folders/{id}")
  suspend fun deleteFolder(
    @Path("id") id: Long
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  // 5.7 Messages, Search, Forward, Starred, Readers, Reactions, Polls
  @GET("chats/{id}/messages")
  suspend fun getMessages(
    @Path("id") id: Long,
    @Query("limit") limit: Int = 40,
    @Query("before_id") beforeId: Long? = null,
    @Query("after_id") afterId: Long? = null,
    @Query("around_id") aroundId: Long? = null,
    @Query("since_edited_at") sinceEditedAt: String? = null,
    @Query("peek") peek: Int? = null,
  ): Response<ApiEnvelope<MessagesResponseDto>>

  @POST("chats/{id}/messages")
  suspend fun sendMessage(
    @Path("id") id: Long,
    @Body body: SendMessageRequest,
  ): Response<ApiEnvelope<MessageWrapperDto>>

  @GET("chats/{id}/messages/search")
  suspend fun searchChatMessages(
    @Path("id") id: Long,
    @Query("q") query: String,
    @Query("limit") limit: Int = 30,
  ): Response<ApiEnvelope<SearchMessagesWrapperDto>>

  @POST("chats/{id}/messages/forward")
  suspend fun forwardMessage(
    @Path("id") id: Long,
    @Body body: ForwardMessageRequest,
  ): Response<ApiEnvelope<MessageWrapperDto>>

  @GET("messages/starred")
  suspend fun getStarredMessages(): Response<ApiEnvelope<StarredMessagesWrapperDto>>

  @POST("messages/{id}/star")
  suspend fun toggleStarMessage(
    @Path("id") id: Long,
    @Body body: StarMessageRequest,
  ): Response<ApiEnvelope<StarMessageResponseDto>>

  @GET("messages/{id}/readers")
  suspend fun getMessageReaders(
    @Path("id") id: Long
  ): Response<ApiEnvelope<ReadersWrapperDto>>

  @POST("messages/{id}/reactions")
  suspend fun toggleReaction(
    @Path("id") id: Long,
    @Body body: ReactionToggleRequest,
  ): Response<ApiEnvelope<ReactionToggleResponseDto>>

  @POST("chats/{id}/polls")
  suspend fun createPoll(
    @Path("id") id: Long,
    @Body body: CreatePollRequest,
  ): Response<ApiEnvelope<MessageWrapperDto>>

  @POST("messages/{id}/poll-vote")
  suspend fun votePoll(
    @Path("id") id: Long,
    @Body body: PollVoteRequest,
  ): Response<ApiEnvelope<PollWrapperDto>>

  @GET("messages/{id}/poll-voters")
  suspend fun getPollVoters(
    @Path("id") id: Long
  ): Response<ApiEnvelope<PollVotersWrapperDto>>

  @POST("messages/{id}/poll-close")
  suspend fun closePoll(
    @Path("id") id: Long
  ): Response<ApiEnvelope<PollWrapperDto>>

  @PUT("messages/{id}")
  suspend fun editMessage(
    @Path("id") id: Long,
    @Body body: EditMessageRequest,
  ): Response<ApiEnvelope<MessageWrapperDto>>

  @DELETE("messages/{id}")
  suspend fun deleteMessage(@Path("id") id: Long): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("chats/{id}/messages/bulk-delete")
  suspend fun bulkDeleteMessages(
    @Path("id") id: Long,
    @Body body: BulkDeleteMessagesRequest,
  ): Response<ApiEnvelope<BulkDeleteResponseDto>>

  // 5.8 Delta Sync
  @GET("sync")
  suspend fun sync(
    @Query("since_message_id") sinceMessageId: Long,
    @Query("active_chat_id") activeChatId: Long? = null,
    @Query("since_edited_at") sinceEditedAt: String? = null,
  ): Response<ApiEnvelope<SyncResponseDto>>

  // 5.9 Reports
  @POST("reports")
  suspend fun submitReport(@Body body: ReportRequest): Response<ApiEnvelope<ReportResponseDto>>

  // 5.10 Ads
  @GET("ads/active") suspend fun getActiveAds(): Response<ApiEnvelope<AdsWrapperDto>>

  @POST("ads/{id}/view")
  suspend fun trackAdView(@Path("id") id: Long): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("ads/{id}/click")
  suspend fun trackAdClick(@Path("id") id: Long): Response<ApiEnvelope<GenericActionResponseDto>>

  // [78] Global Resolve (query + path compatibility)
  @GET("resolve")
  suspend fun resolveUsernameQuery(
    @Query("username") username: String
  ): Response<ApiEnvelope<ResolveResponseDto>>

  @GET("resolve/{username}")
  suspend fun resolveUsername(
    @Path("username") username: String
  ): Response<ApiEnvelope<ResolveResponseDto>>

  // Saved GIFs Sync (Zero-Reupload)
  @GET("gifs")
  suspend fun listSavedGifs(): Response<ApiEnvelope<SavedGifsResponse>>

  @POST("gifs")
  suspend fun saveGif(
    @Body body: SaveGifRequest
  ): Response<ApiEnvelope<SaveGifResponse>>

  @POST("gifs/delete")
  suspend fun deleteSavedGif(
    @Body body: DeleteGifRequest
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  // Pure P2P WebRTC Calls (Signaling Only)
  @POST("chats/{id}/calls")
  suspend fun startCall(
    @Path("id") chatId: Long,
    @Body body: StartCallRequest,
  ): Response<ApiEnvelope<CallActionResponseDto>>

  @GET("calls/active")
  suspend fun getActiveCalls(): Response<ApiEnvelope<ActiveCallsResponseDto>>

  @GET("chats/{id}/calls/active")
  suspend fun getChatActiveCall(
    @Path("id") chatId: Long
  ): Response<ApiEnvelope<ActiveCallsResponseDto>>

  @POST("calls/{id}/join")
  suspend fun joinCall(
    @Path("id") callId: Long,
    @Body body: JoinCallRequest = JoinCallRequest(),
  ): Response<ApiEnvelope<CallActionResponseDto>>

  @POST("calls/{id}/decline")
  suspend fun declineCall(
    @Path("id") callId: Long
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("calls/{id}/leave")
  suspend fun leaveCall(
    @Path("id") callId: Long,
    @Body body: LeaveCallRequest = LeaveCallRequest(),
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @POST("calls/{id}/signal")
  suspend fun sendCallSignal(
    @Path("id") callId: Long,
    @Body body: SendCallSignalRequest,
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  @GET("calls/{id}/poll")
  suspend fun pollCall(
    @Path("id") callId: Long,
    @Query("since_signal_id") sinceSignalId: Long = 0L,
  ): Response<ApiEnvelope<CallPollResponseDto>>

  @POST("calls/{id}/state")
  suspend fun updateCallState(
    @Path("id") callId: Long,
    @Body body: UpdateCallStateRequest,
  ): Response<ApiEnvelope<CallActionResponseDto>>

  @POST("calls/{id}/kick")
  suspend fun kickCallParticipant(
    @Path("id") callId: Long,
    @Body body: KickCallParticipantRequest,
  ): Response<ApiEnvelope<CallActionResponseDto>>

  // 5.10 «خانه» Anime Hub (Server v3.11.0 — Lightweight Config & Bookmarks Only; 0% Server Scraping)
  @GET("anime/access")
  suspend fun getAnimeAccess(): Response<ApiEnvelope<AnimeAccessDto>>

  @GET("anime/sites")
  suspend fun getAnimeSites(): Response<ApiEnvelope<AnimeSitesResponseDto>>

  @GET("anime/bookmarks")
  suspend fun getAnimeBookmarks(): Response<ApiEnvelope<AnimeBookmarksResponseDto>>

  @POST("anime/bookmarks")
  suspend fun toggleAnimeBookmark(
    @Body body: AnimeBookmarkToggleRequest,
  ): Response<ApiEnvelope<AnimeBookmarkToggleResponseDto>>

  @DELETE("anime/bookmarks/{id}")
  suspend fun deleteAnimeBookmark(
    @Path("id") bookmarkId: Long,
  ): Response<ApiEnvelope<GenericActionResponseDto>>

  // 5.11 Lightweight ~500-byte micro-thumbnail endpoint (Server v3.23.0 / v3.24.0)
  @GET("media/thumb")
  suspend fun getMediaThumb(
    @Query("msg_id") msgId: Long,
    @Query("format") format: String = "json",
  ): Response<ApiEnvelope<MediaThumbResponseDto>>

  @POST("media/thumb")
  suspend fun saveMediaThumb(
    @Body body: SaveMediaThumbRequest,
  ): Response<ApiEnvelope<MediaThumbResponseDto>>
}

