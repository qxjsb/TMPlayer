package com.tmplayer.ui.browse

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tmplayer.data.*
import com.tmplayer.ui.components.MediaArt
import com.tmplayer.ui.components.PressButton
import com.tmplayer.ui.components.TmFilterChip
import com.tmplayer.ui.components.SkeletonBox
import com.tmplayer.ui.components.rememberShimmer
import com.tmplayer.ui.i18n.LocalStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun BotSearchButton(
    initial: String,
    groups: List<ResultGroup>,
    play: (MediaItem) -> Unit,
    searchChats: (String) -> Unit,
) {
    val folder by Accounts.activeFolder.collectAsState()
    val owner = Accounts.stamp
    val gate by ChatGate.browsing.collectAsState()
    var expanded by remember(folder, owner, gate) { mutableStateOf(false) }
    TextButton(onClick = { expanded = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
        Text("@Bot  ·  Inline / " + LocalStrings.current.detailRoundChat)
    }
    if (expanded) Dialog(onDismissRequest = { expanded = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            BotPanel(owner, initial, groups, { expanded = false }, play, searchChats)
        }
    }
}

@Composable
private fun BotPanel(
    owner: AccountStamp,
    initial: String,
    groups: List<ResultGroup>,
    close: () -> Unit,
    play: (MediaItem) -> Unit,
    searchChats: (String) -> Unit,
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val api = remember(owner) { BotGateway(owner) }
    var query by remember { mutableStateOf(initial.take(200)) }
    var handle by remember { mutableStateOf("") }
    var inline by remember { mutableStateOf(true) }
    var blocked by remember { mutableStateOf("") }
    var rows by remember(query) { mutableStateOf(emptyList<BotHit>()) }
    var history by remember { mutableStateOf(emptyList<String>()) }
    var sources by remember { mutableStateOf(emptyList<String>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf<String?>(null) }
    var receipt by remember(query, handle, inline) { mutableStateOf<BotReceipt?>(null) }
    var next by remember(query, handle, inline) { mutableStateOf("") }
    val name = BotRules.username(handle)
    val words = query.trim()
    val ready = !busy && name != null && BotRules.searchable(words)
    fun canRead() = Accounts.stamp == owner && ChatGate.readNow() && ChatGate.allowed.value == null
    // Query only the current in-memory library while typing. Network sends require confirmation.
    val knownVersion by com.tmplayer.online.KnownMedia.version.collectAsState()
    var known by remember(words) { mutableStateOf(emptyList<MediaItem>()) }
    LaunchedEffect(words, knownVersion) {
        if (words.isNotEmpty() && BotRules.searchable(words)) {
            delay(250)
            val gate = ChatGate.browsingWhenRead()
            val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                GlobalSearch.localVideos(com.tmplayer.online.KnownMedia.all(), GlobalSearch.parse(words), gate)
                    .filter { it.fileId > 0 && !it.sensitive }.take(40)
            }
            if (canRead() && gate == ChatGate.browsingNow()) known = found
        }
    }
    val local = remember(groups, initial, words, known) {
        val hits = if (words.isNotEmpty() && words == initial.trim()) groups.map { it.lead } else emptyList()
        (hits + known).filter { it.fileId > 0 && !it.sensitive && KidsLock.allows(ChatGate.browsingNow(), it.chatId) }
            .distinctBy { it.id }.take(40).map {
            BotHit("video:" + it.id, "", it.title, video = it)
        }
    }
    fun append(page: BotPage) {
        if (!canRead()) return
        rows = BotRules.merge(rows, page.rows, { it.key }, { if (it.video != null) 2 else if (it.thumb > 0) 1 else 0 })
        next = page.next
    }
    fun request(send: Boolean = false, offset: String = "") {
        val bot = name ?: return
        if (!ready || !canRead()) return
        busy = true
        error = ""
        scope.launch {
            try {
                val done = withTimeoutOrNull(25_000L) {
                    if (inline) {
                        append(api.inlinePage(bot, words, offset))
                    } else {
                        if (send) {
                            receipt = null
                            receipt = api.send(bot, words)
                            delay(1100)
                        }
                        val ref = receipt ?: return@withTimeoutOrNull false
                        append(api.replies(ref))
                    }
                    true
                }
                if (done != true) error = s.commonTryAgain
                else {
                    if (words.length <= 80) history = RecentSearches.add(history, words)
                    sources = (listOf(bot) + sources).distinct().take(8)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                error = (failure as? TdlError)?.code?.let { "TDLib $it" } ?: s.commonTryAgain
            } finally {
                busy = false
            }
        }
    }
    val visible = remember(rows, local, blocked) {
        val linked = rows.mapNotNull { it.video?.id }.toSet()
        BotRules.merge(rows, local.filterNot { it.video?.id?.let(linked::contains) == true }, { it.key }, { if (it.video != null) 2 else 1 })
            .filterNot { BotRules.blocked(it.text + " " + it.link.orEmpty() + " " + it.video?.title.orEmpty(), blocked) }
    }
    LazyColumn(
        Modifier.fillMaxSize().systemBarsPadding().imePadding(),
        contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("@Bot · " + s.commonSearch, style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = close) { Text(s.commonClose) }
            }
        }
        item {
            OutlinedTextField(query, { query = it.take(200) }, Modifier.fillMaxWidth(), enabled = !busy,
                label = { Text(s.commonSearch) }, singleLine = true)
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AssistChip(onClick = { close(); searchChats(words) }, label = { Text(s.browseSearchChats) },
                        enabled = !busy && words.isNotEmpty())
                }
                item { TmFilterChip(inline, { if (!busy) inline = true }, { Text("Inline") }) }
                item { TmFilterChip(!inline, { if (!busy) inline = false }, { Text(s.detailRoundChat) }) }
            }
        }
        item {
            OutlinedTextField(handle, { handle = it.take(33) }, Modifier.fillMaxWidth(), enabled = !busy,
                label = { Text("@Bot · " + s.onlineUsername) }, singleLine = true)
        }
        if (sources.isNotEmpty()) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sources) { bot -> AssistChip({ handle = bot }, { Text("@$bot") }, enabled = !busy) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PressButton(onClick = { confirm = true }, enabled = ready) {
                    Text(if (inline) s.commonSearch else s.feedbackSend)
                }
                if (receipt != null) TextButton(onClick = { request() }, enabled = ready) { Text(s.commonRefresh) }
                if (rows.isNotEmpty()) TextButton(onClick = { rows = emptyList(); next = "" }, enabled = !busy) {
                    Text(s.commonClear)
                }
            }
            if (receipt != null && !busy) Text("@${receipt?.name} · " + s.commonRefresh)
            if (busy) SkeletonBox(rememberShimmer(), Modifier.fillMaxWidth().height(56.dp))
            if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
        }
        item {
            OutlinedTextField(blocked, { blocked = it.take(200) }, Modifier.fillMaxWidth(),
                label = { Text(s.commonHide + " · A, B") }, singleLine = true)
        }
        if (history.isNotEmpty()) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { TextButton(onClick = { history = emptyList(); sources = emptyList() }) { Text(s.searchClearRecent) } }
                items(history) { word -> AssistChip({ query = word }, { Text(word) }, enabled = !busy) }
            }
        }
        item { Text("· " + visible.size, style = MaterialTheme.typography.labelLarge) }
        items(visible, key = { it.key }) { hit ->
            Card(Modifier.fillMaxWidth()) {
                val video = hit.video
                if (video != null) VideoThumbArt(video, modifier = Modifier.fillMaxWidth().aspectRatio(1.9f))
                else if (hit.thumb > 0) MediaArt(null, hit.thumb, Modifier.fillMaxWidth().aspectRatio(1.9f))
                Column(Modifier.padding(12.dp)) {
                    Text(if (hit.source.isEmpty()) s.browseSearchChats else "@${hit.source}", color = MaterialTheme.colorScheme.primary)
                    Text(hit.text.ifBlank { video?.title ?: hit.link.orEmpty() }, maxLines = 5, overflow = TextOverflow.Ellipsis)
                    if (video != null) TextButton(onClick = {
                        if (canRead() && KidsLock.allows(ChatGate.browsingNow(), video.chatId)) {
                            close()
                            play(video)
                        }
                    }) { Text("▶ " + s.commonOpen) }
                    hit.link?.let { target ->
                        TextButton(onClick = { url = target }) { Text("↗ " + target, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        if (next.isNotEmpty() && rows.size < 200) item {
            PressButton(onClick = { request(offset = next) }, enabled = ready) { Text(s.commonMore) }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text((if (inline) "Inline" else s.detailRoundChat) + " → @$name") },
        text = { Text(words) },
        confirmButton = { TextButton(onClick = { confirm = false; request(send = !inline) }) { Text(s.feedbackSend) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(s.commonCancel) } },
    )
    url?.let { target ->
        val uri = LocalUriHandler.current
        AlertDialog(
            onDismissRequest = { url = null },
            title = { Text(DiscoveryRules.domain(target)) }, text = { Text(target, maxLines = 8, overflow = TextOverflow.Ellipsis) },
            confirmButton = { TextButton(onClick = {
                url = null
                if (canRead()) try { uri.openUri(target) } catch (_: RuntimeException) { error = s.commonTryAgain }
            }) { Text(s.commonOpen) } },
            dismissButton = { TextButton(onClick = { url = null }) { Text(s.commonCancel) } },
        )
    }
}
