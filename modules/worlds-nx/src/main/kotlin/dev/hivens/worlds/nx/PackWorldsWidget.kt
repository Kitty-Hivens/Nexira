package dev.hivens.worlds.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.ui.nx.StandInWords
import dev.hivens.ui.nx.NxCover
import dev.hivens.ui.nx.NxGhost
import dev.hivens.ui.nx.GhostShape
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.scope.rememberCommand
import dev.hivens.scope.rememberSource
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.worlds.api.GameMode
import dev.hivens.worlds.api.PackWorlds
import dev.hivens.worlds.api.PackWorldsProps
import dev.hivens.worlds.api.Server
import dev.hivens.worlds.api.Shelf
import dev.hivens.worlds.api.World
import dev.hivens.worlds.api.WorldsKeys
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Base64

/** The worlds and the servers of one pack. It reads them again each time it is opened. */
@Widget(
    id = "worlds.pack",
    displayName = "widget.worlds.pack",
    propsClass = PackWorldsProps::class,
    needs = [WorldsKeys.PACKS_ID, WorldsKeys.READ_ID],
)
@Composable
fun PackWorldsWidget(instance: WidgetInstance) {
    val pack = instance.rememberProps<PackWorldsProps>().packId
    val packs by rememberSource(WorldsKeys.Packs)
    val read = rememberCommand(WorldsKeys.Read)
    LaunchedEffect(pack) { read(pack) }
    PackWorldsView(packs[pack] ?: PackWorlds(), onRetry = { read(pack) })
}

@Composable
internal fun PackWorldsView(pack: PackWorlds, onRetry: () -> Unit) {
    val s = strings(WorldsNxModule.ID)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = ((maxWidth - EDGE * 2 + GAP) / (TILE_WIDTH + GAP)).toInt().coerceAtLeast(1)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(EDGE),
            horizontalArrangement = Arrangement.spacedBy(GAP),
            verticalArrangement = Arrangement.spacedBy(GAP),
        ) {
            shelf(
                of = pack.worlds,
                columns = columns,
                title = s.text("worldsSection"),
                empty = StandInWords(NxIcon.Public, s.text("worldsEmptyTitle"), s.text("worldsEmpty")),
                unreadable = StandInWords(NxIcon.Warning, s.text("worldsUnreadableTitle"), s.text("worldsUnreadable"), s.text("worldsRetry"), onRetry),
            ) { worlds -> items(worlds, key = { it.folder }) { WorldTile(it) } }
            shelf(
                of = pack.servers,
                columns = columns,
                title = s.text("worldsServersSection"),
                empty = StandInWords(NxIcon.Computer, s.text("worldsServersEmptyTitle"), s.text("worldsServersEmpty")),
                unreadable = StandInWords(NxIcon.Warning, s.text("worldsServersUnreadableTitle"), s.text("worldsServersUnreadable"), s.text("worldsRetry"), onRetry),
                // By position: the game lets one address be added twice, so an entry has no identity of its own.
            ) { servers -> items(servers) { ServerTile(it) } }
        }
    }
}

private fun <T> LazyGridScope.shelf(
    of: Shelf<T>,
    columns: Int,
    title: String,
    empty: StandInWords,
    unreadable: StandInWords,
    tiles: LazyGridScope.(List<T>) -> Unit,
) {
    val items = (of as? Shelf.Read)?.items
    item(span = { GridItemSpan(maxLineSpan) }) { Heading(title, items?.size) }
    when {
        of == Shelf.Unread -> items(columns) { NxGhost(GhostShape.Tile, strength = strength(it, columns)) }
        of == Shelf.Unreadable -> covered(columns, unreadable)
        items.isNullOrEmpty() -> covered(columns, empty)
        else -> tiles(items)
    }
}

/** A row of ghosts with [words] written over the first of them. */
private fun LazyGridScope.covered(columns: Int, words: StandInWords) {
    val written = minOf(2, columns)
    item(span = { GridItemSpan(written) }) { NxCover(words, narrow = columns == 1) }
    items(columns - written) { NxGhost(GhostShape.Tile, strength = strength(it + written, columns)) }
}

/** Fainter the further along its row it is. */
private fun strength(at: Int, of: Int): Float = 1f - 0.55f * at / of

@Composable
private fun Heading(title: String, count: Int?) {
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NxText(title, style = NxType.titleSmall, color = NxInk.main, fontWeight = FontWeight.SemiBold, modifier = Modifier.alignByBaseline())
        if (count != null && count > 0) NxText(count.toString(), style = NxType.labelMedium, color = NxInk.quiet, modifier = Modifier.alignByBaseline())
    }
}

@Composable
private fun WorldTile(world: World) {
    val s = strings(WorldsNxModule.ID)
    Tile(
        picture = remember(world.icon) { world.icon?.let(::File) },
        icon = if (world.readable) NxIcon.Public else NxIcon.Warning,
        title = world.name,
        lines = if (world.readable) worldLines(world, s) else listOf(s.text("worldsUnreadableWorld")),
    )
}

@Composable
private fun ServerTile(server: Server) {
    val s = strings(WorldsNxModule.ID)
    // The MIME decoder, since old versions of the game broke the picture into lines.
    val picture = remember(server.icon) { server.icon?.let { runCatching { Base64.getMimeDecoder().decode(it) }.getOrNull() } }
    Tile(picture, NxIcon.Computer, server.name, serverLines(server, s))
}

/** An entry with its [picture] to the edge, and the picture's own colours carried faintly under the text. */
@Composable
private fun Tile(picture: Any?, icon: IconKey, title: String, lines: List<String>) {
    Box(Modifier.fillMaxWidth().height(TILE_HEIGHT).clip(NxShapes.card).background(NxColor.wash(NxInk.main, 0.05f))) {
        if (picture != null) {
            AsyncImage(
                model = picture,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.35f; compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent()
                    drawRect(Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(TILE_HEIGHT).background(NxColor.wash(NxInk.main, 0.08f)), contentAlignment = Alignment.Center) {
                if (picture == null) {
                    Symbol(icon, contentDescription = null, tint = NxInk.quiet, size = 28.dp)
                } else {
                    AsyncImage(model = picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                NxText(
                    title,
                    fontFamily = familyForText(title),
                    style = NxType.bodyLarge,
                    color = NxInk.main,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                lines.forEach { NxText(it, style = NxType.labelMedium, color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** The date it was last played with the folder where it is not the name again, then the mode with the game's version. */
internal fun worldLines(world: World, s: Strings, zone: ZoneId = ZoneId.systemDefault()): List<String> {
    val played = world.lastPlayedEpochMillis?.let { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(s.locale).withZone(zone).format(Instant.ofEpochMilli(it)) }
    return listOf(
        listOfNotNull(played, world.folder.takeIf { it != world.name }),
        listOfNotNull(world.mode?.let { s.text(modeWord(it)) }, world.gameVersion),
    ).map { it.joinToString("  ·  ") }.filter { it.isNotEmpty() }
}

internal fun serverLines(server: Server, s: Strings): List<String> =
    listOfNotNull(server.address.takeIf { it != server.name && it.isNotEmpty() }, s.text("worldsServerDirect").takeIf { server.direct })

private fun modeWord(mode: GameMode): String = when (mode) {
    GameMode.Survival -> "worldsModeSurvival"
    GameMode.Creative -> "worldsModeCreative"
    GameMode.Adventure -> "worldsModeAdventure"
    GameMode.Spectator -> "worldsModeSpectator"
}

private val EDGE = 16.dp
private val GAP = 12.dp
private val TILE_WIDTH = 350.dp
private val TILE_HEIGHT = 96.dp
