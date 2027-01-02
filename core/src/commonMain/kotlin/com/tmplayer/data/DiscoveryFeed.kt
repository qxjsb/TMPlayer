package com.tmplayer.data

import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.SearchMessagesFilterPhoto
import dev.g000sha256.tdl.dto.SearchMessagesFilterVideo
import dev.g000sha256.tdl.dto.TextEntityTypeTextUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LinkedPhoto(val id: Long, val caption: String, val url: String, val thumbnail: Int, val mini: ByteArray?)

data class DiscoveryFeed(
    val chats: List<ChatSummary>,
    val videos: List<MediaItem>,
    val photos: List<LinkedPhoto>,
    val members: Map<Long, Int>,
) {
    companion object {
        /** One bounded window per selection. No request to an external site. */
        suspend fun read(owner: AccountStamp, selected: Long?, known: List<ChatSummary>): DiscoveryFeed = withContext(Dispatchers.IO) {
            val gate = ChatGate.browsingWhenRead()
            val session = checkNotNull(Td.sessionFor(owner))
            val td = session.client
            val repo = ChatRepository(td)
            val chats = repo.cachedChats(known = known, only = gate).chats.filter {
                (it.kind == ChatKind.Group || it.kind == ChatKind.Channel) &&
                    it.sensitiveKnown && !it.isSensitive && KidsLock.allows(gate, it.id)
            }.distinctBy { it.id }
            val ids = chats.mapTo(hashSetOf()) { it.id }
            val photos = mutableListOf<LinkedPhoto>()
            check(session.isCurrent() && gate == ChatGate.browsingWhenRead())
            val videos = if (selected == null) {
                repo.recentMedia(60).filter { it.chatId in ids }
            } else {
                check(selected in ids)
                val chat = td.getChat(selected).value()
                check(!ChatSensitivity.of(td, selected))
                suspend fun page(filter: dev.g000sha256.tdl.dto.SearchMessagesFilter) =
                    td.searchChatMessages(
                        chatId = selected, topicId = null, query = "", senderId = null, fromMessageId = 0L,
                        offset = 0, limit = 60, filter = filter,
                    )
                val messages = page(SearchMessagesFilterVideo()).value().messages.toList()
                if (!chat.hasProtectedContent && session.isCurrent() && KidsLock.allows(ChatGate.browsingNow(), selected)) {
                    for (m in page(SearchMessagesFilterPhoto()).valueOrNull?.messages.orEmpty()) {
                        val photo = m.content as? MessagePhoto ?: continue
                        if (!m.canBeSaved || MediaMapper.selfDestructs(m) || m.sendingState != null ||
                            m.schedulingState != null || m.restrictionInfo?.hasSensitiveContent == true ||
                            !m.restrictionInfo?.restrictionReason.isNullOrEmpty()
                        ) continue
                        val caption = photo.caption
                        val hidden = caption.entities.mapNotNull { (it.type as? TextEntityTypeTextUrl)?.url }
                        val link = DiscoveryRules.external(caption.text, hidden) ?: continue
                        photos.add(LinkedPhoto(m.id, caption.text, link,
                            MediaMapper.coverSize(photo.photo)?.photo?.id ?: 0, photo.photo.minithumbnail?.data))
                    }
                }
                MediaMapper.screen(messages, chat.hasProtectedContent, false).items
            }.filter { !it.sensitive && it.fileId > 0 }.distinctBy { it.id }
            val sizes = mutableMapOf<Long, Int>()
            for (id in videos.map { it.chatId }.distinct().take(20)) {
                val size = when (val type = td.getChat(id).valueOrNull?.type) {
                    is ChatTypeSupergroup -> td.getSupergroup(type.supergroupId).valueOrNull?.memberCount
                    is ChatTypeBasicGroup -> td.getBasicGroup(type.basicGroupId).valueOrNull?.memberCount
                    else -> null
                }
                if (size != null && size > 0) sizes[id] = size
            }
            check(session.isCurrent() && gate == ChatGate.browsingWhenRead())
            com.tmplayer.online.KnownMedia.note(videos, owner)
            DiscoveryFeed(chats, videos, photos.distinctBy { it.id }, sizes)
        }
    }
}
