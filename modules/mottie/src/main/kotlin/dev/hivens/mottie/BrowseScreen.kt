@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.catalogue.api.BrowseSort
import dev.hivens.catalogue.api.BrowseView
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.CatalogueTags
import dev.hivens.catalogue.api.FilterClear
import dev.hivens.catalogue.api.FilterField
import dev.hivens.catalogue.api.FilterPick
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ResultsScroll
import dev.hivens.catalogue.api.ScrollMark
import dev.hivens.catalogue.api.SearchFilter
import dev.hivens.catalogue.api.SearchResults
import dev.hivens.catalogue.api.SearchStatus
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The catalogue over its two sources, the Hivens mirror and Modrinth. Where the wardrobe has its stage this has the
 * filters, in the same place and the same plane: a page is one large thing on the left and what it works on beside it.
 * What is chosen also stands over the results, where it is taken off again, so the panel may be put away. On a window
 * with no room for it, it is.
 *
 * What is looked for lives with the window and not with this page, so leaving it and coming back finds it as it was.
 */
@Composable
fun BrowseScreen(modifier: Modifier) {
    val view = rememberScopedSource(CatalogueKeys.Browse).valueOrNull() ?: return
    val tags = rememberScopedSource(CatalogueKeys.Tags).valueOrNull()
    val load = rememberScopedCommand(CatalogueKeys.LoadTags)
    val show = rememberScopedCommand(CatalogueKeys.ShowResults)
    val hide = rememberScopedCommand(CatalogueKeys.HideResults)
    DisposableEffect(show, hide) {
        load?.invoke(Unit)
        show?.invoke(VIEWER)
        onDispose { hide?.invoke(VIEWER) }
    }
    BoxWithConstraints(modifier) {
        val roomy = maxWidth >= PANEL_FROM
        var open by remember(roomy) { mutableStateOf(roomy) }
        Row(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                open,
                enter = expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                exit = shrinkHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(),
            ) { Filters(view, tags, Modifier.padding(end = 32.dp).width(360.dp).fillMaxHeight()) }
            Results(view, open, onFilters = { open = !open }, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

private val PANEL_FROM = 1040.dp
private const val VIEWER = "mottie.browse"

private val KINDS = listOf(null to "packs", ProjectKind.Mod to "mods", ProjectKind.ResourcePack to "resources", ProjectKind.ShaderPack to "shaders")
private val SHAPES = listOf(MaterialShapes.Cookie6Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Gem, MaterialShapes.Cookie9Sided, MaterialShapes.Puffy)

/** A word of the catalogue's own, which has no translation: `game-mechanics` is Game mechanics. */
internal fun readable(word: String): String = word.replace('-', ' ').replace('_', ' ').replaceFirstChar(Char::uppercase)

/** The mod loaders brought in, by the names they write themselves, in the order they are offered. */
@Composable
internal fun broughtLoaders(): Map<String, String> =
    rememberScopedSource(LaunchKeys.Loaders).valueOrNull().orEmpty().associate { it.loader to it.label }

/** What the catalogue lists as a loader: one [brought] in by its own name, any other in the catalogue's words. */
internal fun loaderName(loader: String, brought: Map<String, String>): String = brought[loader] ?: when (loader) {
    "optifine" -> "OptiFine"
    "bta-babric" -> "BTA (Babric)"
    else -> readable(loader)
}

/** A chosen filter as the panel names it. */
@Composable
private fun nameOf(filter: SearchFilter): String = when (filter.field) {
    FilterField.Loader -> loaderName(filter.value, broughtLoaders())
    FilterField.GameVersion -> filter.value
    else -> themeName(filter.value)
}

/** What a source is called. A name of its own, the same in every language. */
internal fun nameOf(source: String): String = Words["source.$source"].takeIf { it != "source.$source" } ?: source

/** How many times, short: 950, 12,3K, 4,1M. */
internal fun short(count: Long): String {
    fun tenths(unit: Long, sign: String) = "${count / unit},${count % unit * 10 / unit}$sign"
    return if (count >= 1_000_000) tenths(1_000_000, "M") else if (count >= 1_000) tenths(1_000, "K") else "$count"
}

@Composable
private fun Filters(view: BrowseView, tags: CatalogueTags?, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    Box(modifier.clip(MaterialTheme.shapes.extraLarge).background(scheme.surfaceContainerLow)) {
        Bar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).padding(vertical = 28.dp, horizontal = 6.dp))
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(24.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) { FiltersOf(view, tags) }
    }
}

/** A scroll bar that is hardly there until it is wanted. */
@Composable
internal fun Bar(adapter: ScrollbarAdapter, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    VerticalScrollbar(adapter, modifier.fillMaxHeight(), style = ScrollbarStyle(48.dp, 6.dp, CircleShape, 200, ink.copy(alpha = 0.25f), ink.copy(alpha = 0.7f)))
}

/** One thing found, whichever of the two lists it came in. */
private class Found(val key: String, val title: String, val line: String, val icon: String?, val about: List<String>, val loads: Long?)

// Packs come as either: a source with a project search of its own finds its packs through it, see [SearchResults].
private fun found(view: BrowseView, results: SearchResults): List<Found> =
    if (view.type == null) results.packs.filter(view::shows).map { pack ->
        Found(pack.key, pack.title, pack.tagline, pack.iconUrl ?: pack.bannerUrl, listOfNotNull(pack.author, pack.mcVersion) + pack.tags.take(2).map(::themeName), null)
    } else results.projects.map { hit ->
        Found(hit.projectId, hit.title, hit.description, hit.iconUrl, listOf(hit.author) + hit.displayCategories.take(2).map(::themeName), hit.downloads)
    }

@Composable
private fun Results(view: BrowseView, panelOpen: Boolean, onFilters: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val results = rememberScopedSource(CatalogueKeys.Results).valueOrNull() ?: SearchResults()
    val setQuery = rememberScopedCommand(CatalogueKeys.SetQuery)
    val setKind = rememberScopedCommand(CatalogueKeys.SetKind)
    val remove = rememberScopedCommand(CatalogueKeys.RemoveFilter)
    val type = view.type
    val chosen = type?.let(view::chosenFor).orEmpty()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(Words["browse.title"])
        // Typed here first: what was asked for comes back a moment later, and a letter typed meanwhile would be lost.
        var text by remember { mutableStateOf(view.query) }
        // Made anew with the scheme, since the field moves its own ground to a new one and would be the last to get there.
        key(scheme) {
            TextField(
                value = text, onValueChange = { text = it; setQuery?.invoke(it) }, singleLine = true, modifier = Modifier.fillMaxWidth().height(64.dp).typedIn(),
                placeholder = { Text(Words["browse.search"], style = MaterialTheme.typography.titleMedium) }, textStyle = MaterialTheme.typography.titleMedium,
                leadingIcon = { Box(Modifier.padding(start = 8.dp)) { Icon("search") } }, shape = CircleShape,
                trailingIcon = { if (text.isNotEmpty()) IconButton(onClick = { text = ""; setQuery?.invoke("") }, shapes = IconButtonDefaults.shapes()) { Icon("close") } },
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = scheme.surfaceContainerHighest, unfocusedContainerColor = scheme.surfaceContainerHigh,
                ),
            )
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            ToggleButton(checked = panelOpen, onCheckedChange = { onFilters() }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon("tune", 20.dp)
                Text(if (chosen.isEmpty()) Words["filters"] else "${Words["filters"]} ${chosen.size}", Modifier.padding(start = 8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                KINDS.forEachIndexed { i, (kind, word) ->
                    ToggleButton(
                        checked = view.kind == kind, onCheckedChange = { setKind?.invoke(kind) }, modifier = Modifier.heightIn(min = 48.dp),
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            KINDS.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                    ) { Text(Words["kind.$word"], maxLines = 1) }
                }
            }
            Spacer(Modifier.weight(1f))
            // A source that lists its packs itself has them in an order of its own.
            if (type != null) Sorting(view.sort)
        }
        if (chosen.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chosen.forEach { filter ->
                InputChip(
                    selected = true, onClick = { type?.let { remove?.invoke(FilterPick(it, filter)) } },
                    label = { Text(nameOf(filter)) }, trailingIcon = { Icon("close", 18.dp) },
                )
            }
        }
        // What was found stays in its place until the next search has answered. Taken away at once, every letter typed
        // emptied the page, put a spinner on it and brought the cards in again.
        var shown by remember { mutableStateOf<Shown?>(null) }
        val now = remember(view, results) { Shown(found(view, results), results).takeIf { it.all.isNotEmpty() } }
        val asking = now == null && results.status == SearchStatus.Loading
        if (now != null) shown = now else if (!asking) shown = null
        Box(Modifier.fillMaxWidth().weight(1f)) {
            // Only a search that is really slow says so. Dimmed for every letter the page would blink under the typing.
            val dim by animateFloatAsState(if (asking) 0.45f else 1f, tween(if (asking) 300 else 80, delayMillis = if (asking) 900 else 0))
            val status = results.status
            val here = now ?: shown
            when {
                here != null -> Listed(here, Modifier.fillMaxSize().graphicsLayer { alpha = dim })
                asking -> LoadingIndicator(Modifier.align(Alignment.Center).size(64.dp))
                status is SearchStatus.Failed -> Failed(status.message, Modifier.fillMaxSize())
                else -> Nothing(Modifier.fillMaxSize(), type) { text = ""; setQuery?.invoke("") }
            }
        }
    }
}

/** One answer as it is drawn: what was found, and the answer it was found in. */
private class Shown(val all: List<Found>, val results: SearchResults)

@Composable
private fun Listed(shown: Shown, modifier: Modifier) {
    val more = rememberScopedCommand(CatalogueKeys.MoreResults)
    val leave = rememberScopedCommand(CatalogueKeys.ScrollResults)
    val question = shown.results.question
    // Every question has a place of its own in its list, kept by the catalogue, so a search or a page come back to is where it was left.
    val grid = remember(question) { LazyGridState(shown.results.scroll.index, shown.results.scroll.offset) }
    DisposableEffect(question) {
        onDispose { if (question != null) leave?.invoke(ResultsScroll(question, ScrollMark(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset))) }
    }
    val count by rememberUpdatedState(shown.all.size)
    val top = remember { intArrayOf(shown.results.toTop) }
    LaunchedEffect(shown.results.toTop) {
        if (shown.results.toTop != top[0]) grid.scrollToItem(0)
        top[0] = shown.results.toTop
    }
    // The next page is asked for a screen before the end comes into sight.
    LaunchedEffect(grid, more) {
        snapshotFlow { Pair((grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= count - AHEAD, count) }.distinctUntilChanged()
            .collect { (near, _) -> if (near) more?.invoke(Unit) }
    }
    Box(modifier) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 340.dp), state = grid, modifier = Modifier.fillMaxSize().padding(end = 16.dp).clip(MaterialTheme.shapes.extraLarge),
            contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { items(shown.all, key = { it.key }) { FoundCard(it, Modifier) } }
        Bar(rememberScrollbarAdapter(grid), Modifier.align(Alignment.CenterEnd))
    }
}

private const val AHEAD = 12

@Composable
private fun Sorting(sort: BrowseSort) {
    val set = rememberScopedCommand(CatalogueKeys.SetSort)
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 48.dp)) {
            Icon("swap_vert", 20.dp)
            Text(Words["sort.${sort.index}"], Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
        }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = RoundedCornerShape(20.dp)) {
            BrowseSort.entries.forEach { by ->
                DropdownMenuItem(
                    text = { Text(Words["sort.${by.index}"]) }, onClick = { set?.invoke(by); open = false },
                    trailingIcon = { if (by == sort) Icon("check", 20.dp) },
                )
            }
        }
    }
}

@Composable
private fun FoundCard(found: Found, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainer, modifier = modifier) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                // Its own shape for each, kept by what it is and not by where it stands.
                Surface(shape = SHAPES[found.key.hashCode().mod(SHAPES.size)].toShape(), color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer, modifier = Modifier.size(80.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        // Many a picture is clear in places, so the sign goes once there is one.
                        var pictured by remember(found.icon) { mutableStateOf(false) }
                        if (!pictured) Icon("deployed_code", 34.dp)
                        if (found.icon != null) AsyncImage(found.icon, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onSuccess = { pictured = true })
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(found.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(found.line, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(found.about.filter { it.isNotBlank() }.joinToString(" · "), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (found.loads != null) {
                    Icon("download", 16.dp, tint = scheme.onSurfaceVariant)
                    Text(short(found.loads), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Nothing(modifier: Modifier, type: String?, onForget: () -> Unit) {
    val clear = rememberScopedCommand(CatalogueKeys.ClearFilters)
    Sign("search_off", Words["nothing"], Words["nothing.line"], modifier) {
        FilledTonalButton(onClick = { onForget(); if (type != null) clear?.invoke(FilterClear(type)) }, shapes = ButtonDefaults.shapes()) { Text(Words["filters.reset"]) }
    }
}

@Composable
private fun Failed(message: String?, modifier: Modifier) {
    val retry = rememberScopedCommand(CatalogueKeys.RetryResults)
    Sign("cloud_off", Words["browse.failed"], message ?: Words["browse.failed.line"], modifier) {
        FilledTonalButton(onClick = { retry?.invoke(Unit) }, shapes = ButtonDefaults.shapes()) { Text(Words["again"]) }
    }
}

/** A whole page with nothing on it but why. */
@Composable
internal fun Sign(icon: String, title: String, line: String, modifier: Modifier, button: @Composable () -> Unit) = Box(modifier, contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = MaterialShapes.Ghostish.toShape(), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(140.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, 60.dp) }
        }
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(line, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        button()
    }
}
