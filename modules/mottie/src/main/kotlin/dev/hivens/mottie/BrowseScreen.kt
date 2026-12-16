@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.ToggleButtonDefaults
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
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.SearchFilter
import dev.hivens.catalogue.api.SearchResults
import dev.hivens.catalogue.api.SearchStatus
import dev.hivens.catalogue.api.SourceOption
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
private const val VERSIONS_AT_FIRST = 6
private const val THEMES_AT_FIRST = 12

private val KINDS = listOf(null to "packs", ProjectKind.Mod to "mods", ProjectKind.ResourcePack to "resources", ProjectKind.ShaderPack to "shaders")
private val SHAPES = listOf(MaterialShapes.Cookie6Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Gem, MaterialShapes.Cookie9Sided, MaterialShapes.Puffy)

/** A word of the catalogue's own, which has no translation: `game-mechanics` is Game mechanics. */
internal fun readable(word: String): String = word.replace('-', ' ').replace('_', ' ').replaceFirstChar(Char::uppercase)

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
    val type = view.type
    val chosen = type?.let(view::chosenFor).orEmpty()
    val toggle = rememberScopedCommand(CatalogueKeys.ToggleFilter)
    val clear = rememberScopedCommand(CatalogueKeys.ClearFilters)
    val setOrigin = rememberScopedCommand(CatalogueKeys.SetOrigin)
    val toggleOption = rememberScopedCommand(CatalogueKeys.ToggleSourceOption)
    Column(
        modifier.clip(MaterialTheme.shapes.extraLarge).background(scheme.surfaceContainerLow).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Words["filters"], Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            AnimatedVisibility(chosen.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                TextButton(onClick = { type?.let { clear?.invoke(FilterClear(it)) } }, shapes = ButtonDefaults.shapes()) { Text(Words["filters.reset"]) }
            }
        }
        // Packs come from one source at a time. Mods, resource packs and shaders are Modrinth's alone.
        if (view.kind == null && view.sources.size > 1) Group("filter.source") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                view.sources.forEach { source ->
                    Choice(nameOf(source.id), source.id == view.origin, Modifier.weight(1f)) { setOrigin?.invoke(source.id) }
                }
            }
        }
        if (view.kind == null) view.source?.filters?.forEach { filter ->
            Group("filter.${filter.id}") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    filter.options.forEach { option ->
                        val asked = SourceOption(view.origin, filter.id, option.id)
                        Choice(Words["filter.${filter.id}.${option.id}"], view.lists(asked), Modifier.weight(1f)) { toggleOption?.invoke(asked) }
                    }
                }
            }
        }
        if (type == null || tags == null) return@Column
        fun pick(field: FilterField, value: String) = toggle?.invoke(FilterPick(type, SearchFilter(field, value)))
        fun has(field: FilterField, value: String) = chosen.any { it.field == field && it.value == value }
        // Data packs are filed among the loaders and load nothing, so only what a game starts with is offered.
        val loaders = if (view.kind == ProjectKind.ResourcePack) emptyList() else tags.loaders.filter { type in it.supportedProjectTypes }.map { it.name }
        if (loaders.isNotEmpty()) Several("filter.loader", loaders.sortedByDescending { it in COMMON_LOADERS }, COMMON_LOADERS.size, ::readable, { has(FilterField.Loader, it) }) { pick(FilterField.Loader, it) }
        val versions = tags.gameVersions.filter { it.versionType == GameVersionTag.RELEASE }.map { it.version }
        Several("filter.version", versions, VERSIONS_AT_FIRST, { it }, { has(FilterField.GameVersion, it) }) { pick(FilterField.GameVersion, it) }
        val themes = tags.categories.filter { it.projectType == type && it.header == "categories" }.map { it.name }
        if (themes.isNotEmpty()) Several("filter.theme", themes, THEMES_AT_FIRST, ::readable, { has(FilterField.Category, it) }) { pick(FilterField.Category, it) }
    }
}

private val COMMON_LOADERS = setOf("fabric", "forge", "neoforge", "quilt")

/** Values to choose among, the first [atFirst] in sight and the rest one press away. What is chosen is always in sight. */
@Composable
private fun Several(word: String, values: List<String>, atFirst: Int, name: (String) -> String, chosen: (String) -> Boolean, onPick: (String) -> Unit) = Group(word) {
    var all by remember(values) { mutableStateOf(false) }
    FlowRow(Modifier.animateContentSize(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.filterIndexed { i, value -> all || i < atFirst || chosen(value) }.forEach { value -> Choice(name(value), chosen(value)) { onPick(value) } }
        if (!all && values.size > atFirst) TextButton(onClick = { all = true }, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(48.dp)) { Text(Words["filter.more"]) }
    }
}

@Composable
private fun Group(word: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(Words[word], style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** One thing that may be chosen beside others. Round it is not chosen, and squarer it is, so colour is not all that says so. */
@Composable
private fun Choice(text: String, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // The button's own ground is made for the page. On the panel, a plane above it, the two are nearly one colour.
    val colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)
    ToggleButton(checked = chosen, onCheckedChange = { onClick() }, modifier = modifier.heightIn(min = 48.dp), colors = colors) { Text(text, maxLines = 1) }
}

/** One thing found, whichever of the two lists it came in. */
private class Found(val key: String, val title: String, val line: String, val icon: String?, val about: List<String>, val loads: Long?)

// Packs come as either: a source with a project search of its own finds its packs through it, see [SearchResults].
private fun found(view: BrowseView, results: SearchResults): List<Found> =
    if (view.type == null) results.packs.filter(view::shows).map { pack ->
        Found(pack.key, pack.title, pack.tagline, pack.iconUrl ?: pack.bannerUrl, listOfNotNull(pack.author, pack.mcVersion) + pack.tags.take(2).map(::readable), null)
    } else results.projects.map { hit ->
        Found(hit.projectId, hit.title, hit.description, hit.iconUrl, listOf(hit.author) + hit.displayCategories.take(2).map(::readable), hit.downloads)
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
                    label = { Text(readable(filter.value)) }, trailingIcon = { Icon("close", 18.dp) },
                )
            }
        }
        val all = found(view, results)
        val room = Modifier.fillMaxWidth().weight(1f)
        when (val status = results.status) {
            is SearchStatus.Failed -> if (all.isEmpty()) Failed(status.message, room) else Listed(all, results, room)
            SearchStatus.Empty, SearchStatus.NoSource -> Nothing(room, type)
            SearchStatus.Loading -> if (all.isEmpty()) Box(room, contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(64.dp)) } else Listed(all, results, room)
            SearchStatus.Loaded -> if (all.isEmpty()) Nothing(room, type) else Listed(all, results, room)
        }
    }
}

@Composable
private fun Listed(all: List<Found>, results: SearchResults, modifier: Modifier) {
    val more = rememberScopedCommand(CatalogueKeys.MoreResults)
    val grid = rememberLazyGridState()
    val count by rememberUpdatedState(all.size)
    LaunchedEffect(results.toTop) { if (results.toTop > 0) grid.scrollToItem(0) }
    // The next page is asked for a screen before the end comes into sight.
    LaunchedEffect(grid, more) {
        snapshotFlow { Pair((grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= count - AHEAD, count) }.distinctUntilChanged()
            .collect { (near, _) -> if (near) more?.invoke(Unit) }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 340.dp), state = grid, modifier = modifier.clip(MaterialTheme.shapes.extraLarge), contentPadding = PaddingValues(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) { items(all, key = { it.key }) { FoundCard(it, Modifier.animateItem()) } }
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
private fun Nothing(modifier: Modifier, type: String?) {
    val clear = rememberScopedCommand(CatalogueKeys.ClearFilters)
    Sign("search_off", Words["nothing"], Words["nothing.line"], modifier) {
        if (type != null) FilledTonalButton(onClick = { clear?.invoke(FilterClear(type)) }, shapes = ButtonDefaults.shapes()) { Text(Words["filters.reset"]) }
    }
}

@Composable
private fun Failed(message: String?, modifier: Modifier) {
    val retry = rememberScopedCommand(CatalogueKeys.RetryResults)
    Sign("cloud_off", Words["browse.failed"], message ?: Words["browse.failed.line"], modifier) {
        FilledTonalButton(onClick = { retry?.invoke(Unit) }, shapes = ButtonDefaults.shapes()) { Text(Words["again"]) }
    }
}

@Composable
private fun Sign(icon: String, title: String, line: String, modifier: Modifier, button: @Composable () -> Unit) = Box(modifier, contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = MaterialShapes.Ghostish.toShape(), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(140.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, 60.dp) }
        }
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Text(line, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        button()
    }
}
