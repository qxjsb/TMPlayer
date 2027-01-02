package com.tmplayer.ui.browse

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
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
import com.tmplayer.ui.components.TmFilterChip
import com.tmplayer.ui.components.SkeletonBox
import com.tmplayer.ui.components.rememberShimmer
import com.tmplayer.ui.i18n.LocalStrings
import kotlinx.coroutines.CancellationException

@Composable
internal fun DiscoveryEntry(
    modifier: Modifier,
    play: (MediaItem, String) -> Unit,
    details: (MediaItem, String) -> Unit,
) {
    val s = LocalStrings.current
    val owner = Accounts.stamp
    var open by remember(owner) { mutableStateOf(false) }
    com.tmplayer.ui.components.PressTonalButton(onClick = { open = true }, modifier = modifier.fillMaxWidth()) {
        Text(s.settingsLibrary + "  ·  #", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (!open) return
    val gate by ChatGate.browsing.collectAsState()
    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            key(owner, gate) {
                DiscoveryPage(owner, { open = false }, play, details)
            }
        }
    }
}

@Composable
private fun DiscoveryPage(
    owner: AccountStamp,
    close: () -> Unit,
    play: (MediaItem, String) -> Unit,
    details: (MediaItem, String) -> Unit,
) {
    val s = LocalStrings.current
    var selected by remember { mutableStateOf<Long?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var chats by remember { mutableStateOf(emptyList<ChatSummary>()) }
    var feed by remember(selected, retry) { mutableStateOf<DiscoveryFeed?>(null) }
    var failed by remember(selected, retry) { mutableStateOf(false) }
    var ranked by remember { mutableStateOf(true) }
    var sections by remember(selected) { mutableStateOf(false) }
    var links by remember(selected) { mutableStateOf(false) }
    var tag by remember(selected) { mutableStateOf<String?>(null) }
    var pending by remember(selected) { mutableStateOf<LinkedPhoto?>(null) }
    fun allowed(id: Long) = owner == Accounts.stamp && ChatGate.readNow() && AddedChats.readNow() &&
        KidsLock.allows(ChatGate.browsingNow(), id)

    LaunchedEffect(selected, retry) {
        try {
            val result = kotlinx.coroutines.withTimeoutOrNull(20_000L) { DiscoveryFeed.read(owner, selected, chats) }
            if (result == null) failed = true
            else if (owner == Accounts.stamp) {
                chats = result.chats
                feed = result
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        }
    }
    val titles = remember(chats) { chats.associate { it.id to it.title } }
    val tags = remember(feed) {
        DiscoveryRules.sections(feed?.videos.orEmpty().asSequence().map { it.caption } +
            feed?.photos.orEmpty().asSequence().map { it.caption })
    }
    val videos = remember(feed, tag, ranked, links) {
        if (links) return@remember emptyList<MediaItem>()
        val subset = feed?.videos.orEmpty().filter { v -> tag?.let { DiscoveryRules.matches(v.caption, it) } ?: true }
        if (!ranked) subset.sortedByDescending { it.date }
        else subset.sortedWith(compareByDescending<MediaItem> { v ->
            v.audience?.score(feed?.members?.get(v.chatId)) ?: 0.0
        }.thenByDescending { it.date })
    }
    val photos = remember(feed, tag) {
        feed?.photos.orEmpty().filter { p -> tag?.let { DiscoveryRules.matches(p.caption, it) } ?: true }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(titles[selected] ?: s.settingsLibrary, Modifier.weight(1f), maxLines = 1,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = close) { Text(s.commonClose) }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { TmFilterChip(!sections && !links && ranked, {
                sections = false
                links = false
                ranked = true
                tag = null
            }, { Text(s.setupRecommended) }) }
            if (tags.isNotEmpty()) {
                item { TmFilterChip(sections, { sections = !sections }, { Text("# · " + tags.size) }) }
            }
            item { TmFilterChip(!sections && !links && !ranked, {
                sections = false
                links = false
                ranked = false
                tag = null
            }, { Text(s.browseSortRecent) }) }
            if (!feed?.photos.isNullOrEmpty()) {
                item { TmFilterChip(!sections && links, { sections = false; links = !links; tag = null }, { Text("↗ " + s.downloadsSaveToGalleryPhotos) }) }
            }
            items(tags, key = { it.first }) { (name, count) ->
                TmFilterChip(!sections && tag == name, { sections = false; links = false; tag = if (tag == name) null else name }, { Text("$name · $count") })
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(Modifier.width(88.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    ChannelButton(s.browseFilterAll, selected == null) { selected = null }
                }
                items(chats, key = { it.id }) { chat ->
                    ChannelButton(chat.title, chat.id == selected) { selected = chat.id }
                }
            }
            Spacer(Modifier.width(8.dp))
            when {
                failed -> TextButton(onClick = { links = false; retry++ }) { Text(s.commonTryAgain) }
                feed == null -> SkeletonBox(rememberShimmer(), Modifier.weight(1f).height(40.dp))
                sections && tags.isNotEmpty() -> LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalItemSpacing = 8.dp,
                ) {
                    items(tags, key = { it.first }) { (name, count) ->
                        Card(onClick = {
                            tag = name
                            links = false
                            sections = false
                        }) {
                            val example = feed?.videos?.firstOrNull { DiscoveryRules.matches(it.caption, name) }
                            if (example != null) VideoThumbArt(example, modifier = Modifier.fillMaxWidth().aspectRatio(1.4f))
                            Text("$name · $count", Modifier.padding(12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                videos.isEmpty() && photos.isEmpty() -> Text(s.searchTopicNoVideos)
                else -> key(selected, tag, ranked, links) {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(2),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalItemSpacing = 12.dp,
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(videos, key = { "v${it.id}" }) { video ->
                            val title = titles[video.chatId].orEmpty()
                            Card(onClick = {
                                if (allowed(video.chatId)) {
                                    close()
                                    play(video, title)
                                }
                            }) {
                                val ratio = if (video.width > 0 && video.height > 0)
                                    (video.width.toFloat() / video.height).coerceIn(0.72f, 1.78f) else 1.5f
                                VideoThumbArt(video, modifier = Modifier.fillMaxWidth().aspectRatio(ratio))
                                Text(video.title.ifBlank { video.fileName }, Modifier.padding(8.dp),
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                                TextButton(onClick = {
                                    if (allowed(video.chatId)) {
                                        close()
                                        details(video, title)
                                    }
                                }) {
                                    Text(title.ifBlank { s.commonMore }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        items(photos, key = { "p${it.id}" }) { photo ->
                            Card(onClick = { pending = photo }) {
                                MediaArt(photo.mini, photo.thumbnail, Modifier.fillMaxWidth().aspectRatio(1.3f))
                                Text("↗ " + DiscoveryRules.domain(photo.url), Modifier.padding(8.dp),
                                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                Text(photo.caption, Modifier.padding(8.dp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
    pending?.let { photo ->
        val uri = LocalUriHandler.current
        var error by remember(photo) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(DiscoveryRules.domain(photo.url)) },
            text = { Text(if (error) s.commonTryAgain else photo.url, maxLines = 8, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                TextButton(onClick = {
                    if (selected?.let(::allowed) == true) {
                        try {
                            uri.openUri(photo.url)
                            pending = null
                        } catch (_: RuntimeException) {
                            error = true
                        }
                    }
                }) { Text(s.commonOpen) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(s.commonCancel) } },
        )
    }
}

@Composable
private fun ChannelButton(title: String, selected: Boolean, choose: () -> Unit) {
    Surface(
        onClick = choose, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Text(title, Modifier.padding(12.dp), maxLines = 3, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge)
    }
}
