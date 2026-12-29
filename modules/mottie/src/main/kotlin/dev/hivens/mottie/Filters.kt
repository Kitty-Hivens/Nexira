@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.catalogue.api.BrowseView
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.CatalogueTags
import dev.hivens.catalogue.api.FilterClear
import dev.hivens.catalogue.api.FilterField
import dev.hivens.catalogue.api.FilterPick
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.SearchFilter
import dev.hivens.catalogue.api.SourceIcon
import dev.hivens.catalogue.api.SourceOption
import dev.hivens.scope.rememberScopedCommand

/** Everything a search can be narrowed by, one group under another, each a grid whose edges meet those of the next. */
@Composable
internal fun FiltersOf(view: BrowseView, tags: CatalogueTags?) {
    val type = view.type
    val chosen = type?.let(view::chosenFor).orEmpty()
    val toggle = rememberScopedCommand(CatalogueKeys.ToggleFilter)
    val clear = rememberScopedCommand(CatalogueKeys.ClearFilters)
    val setOrigin = rememberScopedCommand(CatalogueKeys.SetOrigin)
    val toggleOption = rememberScopedCommand(CatalogueKeys.ToggleSourceOption)

    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(Words["filters"], Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        AnimatedVisibility(chosen.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
            TextButton(onClick = { type?.let { clear?.invoke(FilterClear(it)) } }, shapes = ButtonDefaults.shapes()) { Text(Words["filters.reset"]) }
        }
    }
    // Packs come from one source at a time. Mods, resource packs and shaders are Modrinth's alone.
    if (view.kind == null && view.sources.size > 1) Group("filter.source") {
        Tiles(view.sources.map { Tile(nameOf(it.id), it.id == view.origin, it.icon.sign()) { setOrigin?.invoke(it.id) } })
    }
    if (view.kind == null) view.source?.filters?.forEach { filter ->
        Group("filter.${filter.id}") {
            Tiles(filter.options.map { option ->
                val asked = SourceOption(view.origin, filter.id, option.id)
                Tile(Words["filter.${filter.id}.${option.id}"], view.lists(asked), option.icon.sign()) { toggleOption?.invoke(asked) }
            })
        }
    }
    if (type == null || tags == null) return
    fun has(field: FilterField, value: String) = chosen.any { it.field == field && it.value == value }
    fun tile(field: FilterField, value: String, name: String, icon: String) =
        Tile(name, has(field, value), Sign.Drawn(icon).takeIf { icon.isNotBlank() }) { toggle?.invoke(FilterPick(type, SearchFilter(field, value))) }

    // What a server runs its plugins on and what a data pack is filed under stand among the loaders of mods, and no game
    // starts with either.
    val loaders = if (view.kind == ProjectKind.ResourcePack) emptyList() else tags.loaders.filter { loader ->
        type in loader.supportedProjectTypes && (view.kind != ProjectKind.Mod || NO_LOADERS.none { it in loader.supportedProjectTypes })
    }
    if (loaders.isNotEmpty()) Group("filter.loader") {
        // The ones a pack can be made with first, in the order they are offered there.
        val brought = broughtLoaders()
        val order = brought.keys.toList()
        val sorted = loaders.sortedBy { loader -> order.indexOf(loader.name).let { if (it < 0) order.size else it } }
        Few(sorted.map { tile(FilterField.Loader, it.name, loaderName(it.name, brought), it.icon) }, LOADERS_AT_FIRST)
    }
    val versions = remember(tags) { linesOf(tags.gameVersions.filter { it.versionType == GameVersionTag.RELEASE }.map { it.version }) }
    Versions(versions, { has(FilterField.GameVersion, it) }) { toggle?.invoke(FilterPick(type, SearchFilter(FilterField.GameVersion, it))) }
    THEMES.forEach { (header, word) ->
        val field = if (header == "resolutions") FilterField.Resolution else FilterField.Category
        val themes = tags.categories.filter { it.projectType == type && it.header == header }
        if (themes.isEmpty()) return@forEach
        val tiles = themes.map { tile(field, it.name, themeName(it.name), it.icon) }
        Group(word) {
            // By name, as they are looked for. Sizes go from the smallest, which is not how they are spelled.
            if (header == "resolutions") Tiles(themes.zip(tiles).sortedBy { (tag, _) -> tag.name.takeWhile(Char::isDigit).toInt() }.map { it.second }, columns = 4)
            else Tiles(tiles.sortedBy { it.text })
        }
    }
}

private val NO_LOADERS = setOf("plugin", "datapack")
private const val LOADERS_AT_FIRST = 4
private const val LINES_AT_FIRST = 11

/** The headers the catalogue files its categories under, and what each is called here. */
private val THEMES = listOf("categories" to "filter.theme", "features" to "filter.feature", "resolutions" to "filter.resolution", "performance impact" to "filter.weight")

/** A category in the reader's words, or the catalogue's own where it is a new one. */
internal fun themeName(name: String): String = Words["theme.$name"].takeIf { it != "theme.$name" } ?: readable(name)

/** The versions of the game by the line they belong to, `1.21` with every `1.21.x`, in the order they came. */
internal fun linesOf(versions: List<String>): List<Pair<String, List<String>>> =
    versions.groupBy { it.split('.').take(2).joinToString(".") }.toList()

/** The versions of the game. There are near a hundred of them, so a line is in sight and its versions open under it. */
@Composable
private fun Versions(lines: List<Pair<String, List<String>>>, chosen: (String) -> Boolean, onPick: (String) -> Unit) = Group("filter.version") {
    var all by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val shown = lines.filterIndexed { i, (_, versions) -> all || i < LINES_AT_FIRST || versions.any(chosen) }
        Tiles(shown.map { (line, versions) ->
            val single = versions.singleOrNull()
            Tile(line, versions.any(chosen), open = open == line, after = if (single != null) null else if (open == line) "expand_less" else "expand_more") {
                if (single != null) onPick(single) else open = line.takeIf { open != line }
            }
        } + listOfNotNull(Tile(Words[if (all) "filter.less" else "filter.more"], false) { all = !all }.takeIf { lines.size > LINES_AT_FIRST }), columns = 4)
        lines.firstOrNull { it.first == open }?.let { (line, versions) ->
            Text(Words["filter.version.of"].format(line), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val whole = versions.all(chosen)
            Tiles(listOf(Tile(Words["filter.version.all"], whole) { versions.filter { chosen(it) == whole }.forEach(onPick) }) + versions.map { Tile(it, chosen(it)) { onPick(it) } }, columns = 4)
        }
    }
}

/** The first [atFirst] of [tiles], with the rest one press away. What is chosen is always in sight. */
@Composable
private fun Few(tiles: List<Tile>, atFirst: Int) {
    var all by remember(tiles.size) { mutableStateOf(false) }
    Column(Modifier.animateContentSize()) {
        Tiles(tiles.filterIndexed { i, tile -> all || i < atFirst || tile.chosen })
        if (tiles.size > atFirst) TextButton(onClick = { all = !all }, shapes = ButtonDefaults.shapes()) {
            Icon(if (all) "expand_less" else "expand_more", 20.dp)
            Text(Words[if (all) "filter.less" else "filter.more"], Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun Group(word: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(Words[word], style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** What a tile is known by before its name is read: an icon of the font, or a mark the catalogue brought. */
internal sealed interface Sign {
    data class Named(val icon: String) : Sign
    data class Drawn(val svg: String) : Sign
}

private fun SourceIcon?.sign(): Sign? = when (this) {
    is SourceIcon.Named -> Sign.Named(name)
    is SourceIcon.Svg -> Sign.Drawn(markup)
    null -> null
}

private class Tile(val text: String, val chosen: Boolean, val sign: Sign? = null, val after: String? = null, val open: Boolean = false, val onClick: () -> Unit)

/**
 * [tiles] in [columns] of one width, as one block: the corners on its outside are round and those within are not. What
 * is chosen is round all over, so colour is not all that says so.
 */
@Composable
private fun Tiles(tiles: List<Tile>, columns: Int = 2) {
    val rows = tiles.chunked(columns)
    Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
        rows.forEachIndexed { y, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                row.forEachIndexed { x, tile ->
                    val below = rows.getOrNull(y + 1)
                    fun corner(outside: Boolean): Dp = if (outside) OUTER else INNER
                    val shape = RoundedCornerShape(
                        topStart = corner(y == 0 && x == 0), topEnd = corner(y == 0 && x == row.lastIndex),
                        bottomStart = corner(below == null && x == 0), bottomEnd = corner(x == row.lastIndex && (below == null || below.size <= x && x == columns - 1)),
                    )
                    One(tile, shape, centred = columns > 2, Modifier.weight(1f))
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private val GAP = 4.dp
private val OUTER = 20.dp
private val INNER = 6.dp

@Composable
private fun One(tile: Tile, shape: RoundedCornerShape, centred: Boolean, modifier: Modifier) {
    // The button's own ground is made for the page. On the panel, a plane above it, the two are nearly one colour.
    val scheme = MaterialTheme.colorScheme
    val colors = if (tile.open) ToggleButtonDefaults.colors(containerColor = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer)
    else ToggleButtonDefaults.colors(containerColor = scheme.surfaceContainerHighest)
    ToggleButton(
        checked = tile.chosen, onCheckedChange = { tile.onClick() }, modifier = modifier.height(48.dp), colors = colors,
        shapes = ToggleButtonShapes(shape, RoundedCornerShape(INNER), CircleShape),
        contentPadding = PaddingValues(horizontal = if (centred) 4.dp else 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), if (centred) Arrangement.Center else Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            when (val sign = tile.sign) {
                is Sign.Named -> Icon(sign.icon, 20.dp)
                is Sign.Drawn -> Mark(sign.svg, 20.dp, LocalContentColor.current)
                null -> Unit
            }
            Text(tile.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (tile.after != null) Icon(tile.after, 16.dp)
        }
    }
}
