package com.tmplayer.data

import dev.g000sha256.tdl.dto.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class BotHit(
    val key: String,
    val source: String,
    val text: String,
    val link: String? = null,
    val thumb: Int = 0,
    val video: MediaItem? = null,
)

data class BotPage(val rows: List<BotHit>, val next: String = "")
data class BotReceipt(val chat: Long, val bot: Long, val after: Long, val name: String)

/** Never send from an effect, a page read, or a retry. A normal bot receives an actual message. */
class BotGateway(private val owner: AccountStamp) {
    private fun checkOwner() {
        check(Accounts.stamp == owner && ChatGate.readNow() && ChatGate.allowed.value == null && AddedChats.readNow())
    }

    private suspend fun session(): TdSession {
        checkOwner()
        return checkNotNull(Td.sessionFor(owner)).also { checkOwner() }
    }

    private suspend fun resolve(s: TdSession, name: String, query: String, inline: Boolean): Pair<Long, Long> {
        require(BotRules.username(name) == name && BotRules.searchable(query))
        val chat = s.client.searchPublicChat(name).value()
        val user = s.client.getUser((chat.type as ChatTypePrivate).userId).value()
        val type = user.type as UserTypeBot
        check(!inline || type.isInline)
        check(user.usernames?.activeUsernames?.any { it.equals(name, true) } == true)
        checkOwner()
        check(s.isCurrent())
        return chat.id to user.id
    }

    suspend fun send(name: String, query: String): BotReceipt = withContext(Dispatchers.IO) {
        val s = session()
        val (chat, bot) = resolve(s, name, query, false)
        val after = s.client.getChatHistory(chat, 0L, 0, 1, false).value().messages.filterNotNull().maxOfOrNull { it.id } ?: 0L
        val input = InputMessageText(FormattedText(query, emptyArray()), LinkPreviewOptions(true, "", false, false, false), false)
        checkOwner()
        check(s.isCurrent())
        val sent = s.client.sendMessage(chat, null, null, null, null, input).value()
        check(sent.sendingState !is MessageSendingStateFailed)
        BotReceipt(chat, bot, after, name)
    }

    suspend fun replies(receipt: BotReceipt): BotPage = withContext(Dispatchers.IO) {
        val s = session()
        val chat = s.client.getChat(receipt.chat).value()
        check((chat.type as? ChatTypePrivate)?.userId == receipt.bot && !chat.hasProtectedContent)
        val messages = s.client.getChatHistory(receipt.chat, 0L, 0, 30, false).value().messages.filterNotNull()
        val rows = messages.filter {
            BotRules.accepts(it.id, receipt.after, it.isOutgoing, (it.senderId as? MessageSenderUser)?.userId, receipt.bot) &&
                !MediaMapper.selfDestructs(it) && it.restrictionInfo?.hasSensitiveContent != true &&
                it.restrictionInfo?.restrictionReason.isNullOrEmpty()
        }.flatMap { m ->
            val body = when (val c = m.content) {
                is MessageText -> c.text
                is MessagePhoto -> c.caption
                is MessageVideo -> c.caption
                is MessageDocument -> c.caption
                else -> return@flatMap emptyList()
            }
            val buttons = (m.replyMarkup as? ReplyMarkupInlineKeyboard)?.rows.orEmpty().flatMap { row ->
                row.mapNotNull { (it.type as? InlineKeyboardButtonTypeUrl)?.url }
            }
            val extra = body.entities.mapNotNull { (it.type as? TextEntityTypeTextUrl)?.url } + buttons
            val video = MediaMapper.fromMessage(m, false, false)
            val photo = (m.content as? MessagePhoto)?.photo
            val thumb = photo?.let { MediaMapper.coverSize(it)?.photo?.id } ?: 0
            hits(receipt.name, m.id.toString(), body.text, extra, thumb, video)
        }
        finish(s, rows, "")
    }

    suspend fun inlinePage(name: String, query: String, offset: String = ""): BotPage = withContext(Dispatchers.IO) {
        val s = session()
        val (chat, bot) = resolve(s, name, query, true)
        val answer = s.client.getInlineQueryResults(bot, chat, null, query, offset).value()
        val rows = answer.results.flatMap { hit ->
            when (hit) {
                is InlineQueryResultArticle -> hits(name, hit.id, hit.title + "\n" + hit.description, listOf(hit.url), hit.thumbnail?.file?.id ?: 0)
                is InlineQueryResultPhoto -> hits(name, hit.id, hit.title + "\n" + hit.description, emptyList(), MediaMapper.coverSize(hit.photo)?.photo?.id ?: 0)
                is InlineQueryResultVideo -> hits(name, hit.id, hit.title + "\n" + hit.description, emptyList(), hit.video.thumbnail?.file?.id ?: 0)
                is InlineQueryResultDocument -> hits(name, hit.id, hit.title + "\n" + hit.description, emptyList(), hit.document.thumbnail?.file?.id ?: 0)
                else -> emptyList()
            }
        }
        finish(s, rows, answer.nextOffset.takeUnless { it == offset }.orEmpty())
    }

    private fun hits(name: String, id: String, text: String, extra: List<String>, thumb: Int, video: MediaItem? = null): List<BotHit> {
        val links = BotRules.links(text, extra)
        val fallback = BotHit("bot:$name:$id", name, text.trim(), thumb = thumb, video = video)
        if (links.isEmpty()) return listOf(fallback)
        return links.map { fallback.copy(key = it, link = it) }
    }

    private suspend fun finish(s: TdSession, rows: List<BotHit>, next: String): BotPage {
        checkOwner()
        check(s.isCurrent())
        val distinct = rows.distinctBy { it.key }.take(100)
        var budget = 5
        val enriched = distinct.map { row ->
            val url = row.link
            if (url == null || !BotRules.isPost(url) || budget <= 0 || row.video != null) return@map row
            budget--
            withTimeoutOrNull(1500L) {
                val info = s.client.getMessageLinkInfo(url).valueOrNull ?: return@withTimeoutOrNull null
                val msg = info.message ?: return@withTimeoutOrNull null
                if (!KidsLock.allows(ChatGate.browsingNow(), info.chatId)) return@withTimeoutOrNull null
                val chat = s.client.getChat(info.chatId).valueOrNull ?: return@withTimeoutOrNull null
                if (chat.hasProtectedContent || ChatSensitivity.of(s.client, info.chatId)) return@withTimeoutOrNull null
                val media = MediaMapper.fromMessage(msg, false, false) ?: return@withTimeoutOrNull null
                if (media.sensitive || !media.canBeSaved) return@withTimeoutOrNull null
                row.copy(video = media)
            } ?: row
        }
        checkOwner()
        check(s.isCurrent())
        return BotPage(enriched, next)
    }
}
