package dev.hivens.news.feed

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.NxDivider
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.hivens.i18n.api.strings
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.NxBasicTextField
import dev.hivens.ui.nx.NxChoiceItem
import dev.hivens.ui.nx.NxChoiceMenu
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsOrder
import dev.hivens.news.api.NewsRequest
import dev.hivens.news.api.NewsState
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxVerticalScrollbar
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.press.TextButton
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.system.api.SystemKeys
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.scope.rememberScopedCommand
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.milliseconds
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor

/**
 * [channel] as rows for a rail, under its name, where another of [channels] is picked. [ask] loads it as it is shown and
 * as the reader goes on, and [channel] is null where no module brings one.
 */
@Composable
fun CompactNewsFeed(
    channel: NewsChannel?,
    ask: (NewsRequest) -> Unit,
    modifier: Modifier = Modifier,
    channels: List<NewsChannel> = listOfNotNull(channel),
    onPick: (NewsChannel) -> Unit = {},
    maxItems: Int = 0,
    showTitle: Boolean = true,
    imageSource: NewsImageSource = NewsImageSource.Thumbnail,
) {
    Column(modifier = modifier) {
        // Optional: a tight rail may prefer to drop it.
        if (showTitle && channel != null) {
            ChannelTitle(channel, channels, onPick)
            NxDivider(color = NxInk.line)
        }
        if (channel == null) {
            Notice(strings(NewsFeedModule.ID).text("newsEmpty"))
        } else {
            // The filter and the scroll belong to the channel they were made on.
            key(channel.id) { Entries(channel, ask, maxItems, imageSource) }
        }
    }
}

/** The channel's name, and a list of the others where there are any. */
@Composable
private fun ChannelTitle(channel: NewsChannel, channels: List<NewsChannel>, onPick: (NewsChannel) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val several = channels.size > 1
    val turn by animateFloatAsState(if (open) 180f else 0f, animationSpec = Motion.tap.of(), label = "channelChevron")
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (several) Modifier.layerTrigger().clickable { open = true } else Modifier)
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NxText(
                text       = channel.name(),
                style      = NxType.bodySmall,
                fontWeight = FontWeight.Bold,
                color      = NxInk.quiet,
                maxLines   = 1,
                overflow   = TextOverflow.Ellipsis,
                modifier   = Modifier.weight(1f),
            )
            if (several) {
                Symbol(
                    NxIcon.ExpandMore,
                    contentDescription = strings(NewsFeedModule.ID).text("newsPickChannel"),
                    tint               = NxInk.quiet,
                    size               = 18.dp,
                    modifier           = Modifier.rotate(turn),
                )
            }
        }
        NxChoiceMenu(expanded = open, onDismissRequest = { open = false }) {
            channels.forEach { each ->
                NxChoiceItem(label = each.name(), selected = each.id == channel.id) {
                    onPick(each)
                    open = false
                }
            }
        }
    }
}

@Composable
private fun NewsChannel.name(): String = strings(module).text(label)

@Composable
private fun ColumnScope.Entries(channel: NewsChannel, ask: (NewsRequest) -> Unit, maxItems: Int, imageSource: NewsImageSource) {
    val s       = strings(NewsFeedModule.ID)
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val show    = rememberScopedCommand(PagesKeys.Show)
    val news    = channel.items

    var query   by remember { mutableStateOf("") }
    // The query the list is actually filtered by, settled after the typing
    // stops. Filtering hundreds of loaded rows on every keystroke is work the
    // reader pays for mid-word (the mod browser's search settles the same way).
    var settled by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        delay(FILTER_DEBOUNCE_MS.milliseconds)
        settled = query
    }

    // Once as the channel comes on show, and again when it starts over under a new address or a module loaded again.
    var opened by remember { mutableStateOf(false) }
    val unread = channel.state == NewsState.Unread
    LaunchedEffect(unread, channel.address) {
        if (opened && !unread) return@LaunchedEffect
        opened = true
        ask(NewsRequest.Open(channel.id))
    }

    // A widget that was told to show twenty fills up to twenty without being
    // scrolled: the count is what it promises, not what it stops at.
    val ready = channel.state == NewsState.Ready && channel.hasMore
    LaunchedEffect(ready, news.size, maxItems) {
        if (ready && maxItems > news.size) ask(NewsRequest.More(channel.id))
    }

    // An uncapped rail pages as it is read instead. The tail row is excluded
    // from the index it watches -- it appears and disappears with the load it
    // reports, and counting it would make the load its own trigger. A first
    // emission arrives before the list has ever been measured, which is why an
    // unlaid-out list (-1) is not a reader at the end of one. Paging follows the
    // loaded feed, so it pauses while a filter is narrowing it: the reader reaches
    // the end of four matches in a second, and chasing that would walk the whole
    // archive to satisfy a search of what is already here.
    val listState = rememberLazyListState()
    val pages by rememberUpdatedState(ready && maxItems == 0 && settled.isBlank())
    val loaded by rememberUpdatedState(news.size)
    LaunchedEffect(listState) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull { it.key != FEED_TAIL_KEY }?.index ?: -1
            pages && last >= 0 && last >= loaded - PREFETCH_ROWS
        }.collect { atEnd -> if (atEnd) ask(NewsRequest.More(channel.id)) }
    }

    // What the rail shows out of what is loaded. A feed-ordered channel takes the
    // head of the list, which is the newest; a sampled one draws its handful at
    // random out of everything, so an unchanging set does not park the same few
    // lines at the top of the rail for weeks. The draw is inside remember, so it
    // holds still while the rail is open and is re-made when it is reopened or
    // when another page arrives.
    val shown = remember(news, settled, maxItems, channel.order) {
        val matching = news.filter { settled.isBlank() || it.title.contains(settled, ignoreCase = true) }
        when {
            maxItems <= 0 -> matching
            channel.order == NewsOrder.Sample -> matching.shuffled().take(maxItems)
            else -> matching.take(maxItems)
        }
    }

    // One formatter for the whole list: built per row it was a pattern parse per
    // row, and the pattern is the same for every one of them.
    val dateFormat = remember(s.locale) {
        DateTimeFormatter.ofPattern("d MMM yyyy", s.locale).withZone(ZoneId.systemDefault())
    }

    // Filter field -- only once a loaded, non-empty feed gives something to
    // filter; the search narrows by title.
    if (news.isNotEmpty()) {
        NewsFilterField(query = query, onQueryChange = { query = it })
        NxDivider(color = NxInk.line)
    }

    // Weighted so the list owns the remaining height and scrolls within it,
    // instead of overflowing the rail and fighting its neighbours.
    Box(Modifier.weight(1f).fillMaxWidth()) {
        when {
            // Nothing to retry: the channel waits for an address, which the settings take.
            !channel.configured -> Notice(s.text("newsAltNoAddress"))

            news.isEmpty() && (unread || channel.state == NewsState.Loading) -> NewsSkeleton()

            news.isEmpty() -> Notice(s.text(if (channel.state == NewsState.Failed) "newsFailed" else "newsEmpty")) {
                ask(NewsRequest.Reload(channel.id))
            }

            shown.isEmpty() -> Notice(s.text("newsNoMatch"))

            else -> {
                val hover = remember { MutableInteractionSource() }
                val hovered by hover.collectIsHoveredAsState()
                Box(Modifier.fillMaxSize().hoverable(hover)) {
                    LazyColumn(
                        state          = listState,
                        modifier       = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        // Under a prefix, so no entry's id can be the tail's key.
                        items(shown, key = { "entry/${it.id}" }, contentType = { "news" }) { item ->
                            CompactNewsItem(item = item, imageSource = imageSource, dateFormat = dateFormat, open = item.opener(openUrl, show))
                            NxDivider(
                                color    = NxInk.line,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        // Always emitted, so what it says changes without the
                        // list gaining and losing a row.
                        item(key = FEED_TAIL_KEY, contentType = "tail") {
                            when {
                                channel.state == NewsState.Loading && (maxItems == 0 || shown.size < maxItems) -> FeedTail()
                                // The next page did not come, so it is the one asked for again.
                                channel.state == NewsState.Failed && channel.hasMore -> FeedRetry { ask(NewsRequest.More(channel.id)) }
                                // The archive was out of reach and these few came from
                                // elsewhere. Say so where the feed ends, which is where
                                // the reader finds out it was shorter than expected.
                                channel.state == NewsState.Failed || channel.fallback -> FeedRetry { ask(NewsRequest.Reload(channel.id)) }
                                else -> Unit
                            }
                        }
                    }
                    NxVerticalScrollbar(
                        state    = listState,
                        revealed = hovered || listState.isScrollInProgress,
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

/** [text] in the middle of the rail, over a retry where there is something to try again. */
@Composable
private fun Notice(text: String, onRetry: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NxText(text = text, style = NxType.bodySmall, color = NxInk.quiet, textAlign = TextAlign.Center)
            if (onRetry != null) {
                TextButton(onClick = onRetry) { NxText(strings(NewsFeedModule.ID).text("updateRetry"), style = NxType.bodySmall) }
            }
        }
    }
}

/** How close to the end of the loaded rows the next page is asked for. */
private const val PREFETCH_ROWS = 3

/** How long the filter waits for the typing to stop before it narrows the list. */
private const val FILTER_DEBOUNCE_MS = 350L

/** Stable key for the tail row, so it never collides with a news id. */
private const val FEED_TAIL_KEY = "feed-tail"

/** The "there is more coming" row under the last loaded entry. */
@Composable
private fun FeedTail() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        NxSpinner(
            color       = NxColor.wash(NxColor.lead(), 0.6f),
            strokeWidth = 2.dp,
            modifier    = Modifier.size(16.dp),
        )
    }
}

/** The way on when the last page asked for did not come, or a fallback answered. */
@Composable
private fun FeedRetry(onRetry: () -> Unit) {
    val s = strings(NewsFeedModule.ID)
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        TextButton(onClick = onRetry) {
            NxText(s.text("updateRetry"), style = NxType.bodySmall)
        }
    }
}

// Compact search field. Narrows the feed by title so a long news list
// stays scannable in the rail.
@Composable
private fun NewsFilterField(query: String, onQueryChange: (String) -> Unit) {
    val s = strings(NewsFeedModule.ID)
    NxSurface(
        kind     = SurfaceKind.Field,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Symbol(icon = NxIcon.Search,
                contentDescription = null,
                tint               = NxColor.wash(NxInk.quiet, 0.7f),
                modifier           = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) {
                NxBasicTextField(
                    value         = query,
                    onValueChange = onQueryChange,
                    singleLine    = true,
                    textStyle     = NxType.bodySmall.copy(color = NxInk.main),
                    cursorBrush   = SolidColor(NxColor.lead()),
                    modifier      = Modifier.fillMaxWidth(),
                )
                if (query.isEmpty()) {
                    NxText(
                        text  = s.text("newsFilterPlaceholder"),
                        style = NxType.bodySmall,
                        color = NxInk.quiet,
                    )
                }
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(20.dp)) {
                    Symbol(icon = NxIcon.Close,
                        contentDescription = s.text("newsFilterClear"),
                        tint               = NxInk.quiet,
                        modifier           = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

// ─── Skeleton loader ──────────────────────────────────────────────────────────

@Composable
private fun NewsSkeleton() {
    // Two opaque washes of different strength rather than one colour at two
    // alphas: the helper that resolved a tint returned the same opaque colour for
    // every alpha on a light palette, so all three stops were identical and the
    // skeleton did not shimmer at all.
    val rest = NxColor.wash(NxInk.quiet, 0.08f)
    val crest = NxColor.wash(NxInk.quiet, 0.16f)
    val shimmerColors = listOf(rest, crest, rest)

    // A still style parks the sweep off-frame rather than restarting it every
    // frame, which is what a collapsed duration would do to an endless loop.
    val sweep = Motion.sweep
    val translateAnim by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue  = 0f,
        targetValue   = 1000f,
        animationSpec = infiniteRepeatable(sweep.of(), RepeatMode.Restart),
        label = "shimmer"
    )

    val brush = Brush.linearGradient(
        colors = shimmerColors,
        start  = Offset(translateAnim - 300f, 0f),
        end    = Offset(translateAnim, 0f)
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        repeat(4) {
            SkeletonNewsItem(brush)
            NxDivider(
                color    = NxInk.line,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun SkeletonNewsItem(brush: Brush) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Thumbnail placeholder
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(brush)
        )

        Column(
            modifier            = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Title line
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush)
            )
            // Second title line (shorter)
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush)
            )
            // Date line
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.35f)
                    .height(9.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush)
            )
        }
    }
}

// ─── News item ────────────────────────────────────────────────────────────────

/** What a press on the entry does: the page of the pack it is about, or its address, or null where it opens nowhere here. */
internal fun NewsItem.opener(openUrl: ((String) -> Unit)?, show: ((Show) -> Unit)?): (() -> Unit)? {
    val pack = packId
    val address = url
    return when {
        pack != null && show != null -> { { show(PackPage.show(pack)) } }
        address != null && openUrl != null -> { { openUrl(address) } }
        else -> null
    }
}

@Composable
private fun CompactNewsItem(
    item: NewsItem,
    imageSource: NewsImageSource,
    dateFormat: DateTimeFormatter,
    open: (() -> Unit)?,
) {
    val date = remember(item.dateEpochSeconds, dateFormat) {
        if (item.dateEpochSeconds <= 0L) null
        else runCatching { dateFormat.format(Instant.ofEpochSecond(item.dateEpochSeconds)) }.getOrNull()
    }
    // What this row asks for, and what it falls back to if that is missing
    // upstream: the two sizes are published side by side and either can be the
    // one that is not there.
    val wanted = when (imageSource) {
        NewsImageSource.Thumbnail -> item.thumbnailUrl ?: item.imageUrl
        NewsImageSource.Full      -> item.imageUrl ?: item.thumbnailUrl
    }
    val alternate = when (imageSource) {
        NewsImageSource.Thumbnail -> item.imageUrl
        NewsImageSource.Full      -> item.thumbnailUrl
    }?.takeIf { it != wanted }

    Row(
        // Not clickable where the entry opens nowhere: the row is text then, and the arrow below is withheld with it
        // rather than pointing at something that does nothing.
        modifier = Modifier
            .fillMaxWidth()
            .then(if (open != null) Modifier.clickable(onClick = open) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // The thumbnail, and only when there is one to draw. It used to be an
        // unconditional 38dp plate, which kept a mixed feed's rows aligned at the
        // cost of a column of empty squares down a feed that carries no images at
        // all -- and a channel of plain text is one of those by design.
        if (wanted != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(NxColor.wash(NxInk.quiet, 0.10f))
            ) {
                // The fallback rides on the failure rather than on a subcomposition
                // per row: a row is cheap and there are hundreds of them. Keyed on the
                // url so a recycled row starts over rather than inheriting a miss.
                var missing by remember(wanted) { mutableStateOf(false) }
                val model = if (missing) alternate else wanted
                if (model != null) {
                    AsyncImage(
                        model              = model,
                        contentDescription = null,
                        contentScale       = ContentScale.Crop,
                        modifier           = Modifier.fillMaxSize(),
                        onError            = { if (!missing && alternate != null) missing = true },
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            // Two lines for a headline, more for a row that is only text. An entry
            // with no date under it and no picture beside it is not a headline
            // standing in for an article: it IS the whole entry, and cutting it at
            // two lines cuts the end off the sentence. Still capped, so one absurdly
            // long line cannot take the whole rail.
            val plainText = date == null && wanted == null
            NxText(
                text       = item.title,
                style      = NxType.bodySmall,
                fontWeight = FontWeight.Medium,
                color      = NxInk.main,
                maxLines   = if (plainText) 4 else 2,
                overflow   = TextOverflow.Ellipsis
            )
            if (date != null) {
                Spacer(Modifier.height(2.dp))
                NxText(
                    text  = date,
                    style = NxType.labelSmall,
                    color = NxColor.lead()
                )
            }
        }

        // Subtle arrow hint that item is clickable
        if (open != null) {
            NxText(
                text  = "›",
                style = NxType.bodyMedium,
                color = NxColor.wash(NxInk.quiet, 0.4f)
            )
        }
    }
}
