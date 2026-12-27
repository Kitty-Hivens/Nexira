package dev.hivens.worlds.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.hivens.ui.nx.StandInWords
import dev.hivens.ui.nx.NxCover
import dev.hivens.ui.nx.NxGhost
import dev.hivens.ui.nx.GhostShape
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.scope.rememberCommand
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.rememberSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxPlayMark
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.worlds.api.GameMode
import dev.hivens.worlds.api.PackWorlds
import dev.hivens.worlds.api.PackWorldsProps
import dev.hivens.worlds.api.Server
import dev.hivens.worlds.api.ServerStatus
import dev.hivens.worlds.api.Shelf
import dev.hivens.worlds.api.World
import dev.hivens.worlds.api.WorldsKeys
import java.io.File
import java.io.Serializable
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Base64
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The worlds and the servers of one pack. It reads them again each time it is opened, and asks the servers whose tiles
 * are in view who plays on them, while the person is in the window. One joined by its address and never added to the list
 * is not asked, as the game does not ask it. A press on a tile starts the pack right there.
 */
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
    val held = packs[pack] ?: PackWorlds()
    val statuses = rememberScopedSource(WorldsKeys.Statuses).valueOrNull().orEmpty()
    val ask = rememberScopedCommand(WorldsKeys.Ask)
    val servers by rememberUpdatedState((held.servers as? Shelf.Read)?.items.orEmpty())
    val grid = rememberLazyGridState()
    if (LocalWindowInfo.current.isWindowFocused && ask != null) LaunchedEffect(ask, grid) {
        try {
            snapshotFlow { grid.layoutInfo.visibleItemsInfo.mapNotNull { (it.key as? ServerKey)?.at }.mapNotNull(servers::getOrNull).filterNot { it.direct }.map { it.address } }
                .distinctUntilChanged().collectLatest { inView ->
                    while (inView.isNotEmpty()) {
                        ask(inView)
                        delay(ASKED_EVERY)
                    }
                }
        } finally {
            ask(emptyList())
        }
    }
    PackWorldsView(held, statuses, grid, rememberPackPlay(pack), onRetry = { read(pack) })
}

@Composable
internal fun PackWorldsView(
    pack: PackWorlds,
    statuses: Map<String, ServerStatus> = emptyMap(),
    grid: LazyGridState = rememberLazyGridState(),
    play: PackPlay? = null,
    onRetry: () -> Unit,
) {
    val s = strings(WorldsNxModule.ID)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = ((maxWidth - EDGE * 2 + GAP) / (TILE_WIDTH + GAP)).toInt().coerceAtLeast(1)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = grid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = EDGE, top = EDGE, end = EDGE, bottom = FloatingRoom),
            horizontalArrangement = Arrangement.spacedBy(GAP),
            verticalArrangement = Arrangement.spacedBy(GAP),
        ) {
            shelf(
                of = pack.worlds,
                columns = columns,
                title = s.text("worldsSection"),
                empty = StandInWords(NxIcon.Public, s.text("worldsEmptyTitle"), s.text("worldsEmpty")),
                unreadable = StandInWords(NxIcon.Warning, s.text("worldsUnreadableTitle"), s.text("worldsUnreadable"), s.text("worldsRetry"), onRetry),
            ) { worlds -> items(worlds, key = { it.folder }) { WorldTile(it, play) } }
            shelf(
                of = pack.servers,
                columns = columns,
                title = s.text("worldsServersSection"),
                empty = StandInWords(NxIcon.Computer, s.text("worldsServersEmptyTitle"), s.text("worldsServersEmpty")),
                unreadable = StandInWords(NxIcon.Warning, s.text("worldsServersUnreadableTitle"), s.text("worldsServersUnreadable"), s.text("worldsRetry"), onRetry),
                // By position: the game lets one address be added twice, so an entry has no identity of its own.
            ) { servers -> itemsIndexed(servers, key = { at, _ -> ServerKey(at) }) { _, it -> ServerTile(it, statuses[it.address], play) } }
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
private fun WorldTile(world: World, play: PackPlay?) {
    val s = strings(WorldsNxModule.ID)
    Tile(
        picture = remember(world.icon) { world.icon?.let(::File) },
        icon = if (world.readable) NxIcon.Public else NxIcon.Warning,
        title = world.name,
        lines = if (world.readable) worldLines(world, s) else listOf(s.text("worldsUnreadableWorld")),
        // A view of the world, so it goes on under the text. A server's is a logo, which only smears.
        spread = true,
        press = play?.press,
        start = play?.into(world),
    )
}

@Composable
private fun ServerTile(server: Server, status: ServerStatus?, play: PackPlay?) {
    val s = strings(WorldsNxModule.ID)
    // The MIME decoder, since old versions of the game broke the picture into lines.
    val picture = remember(server.icon) { server.icon?.let { runCatching { Base64.getMimeDecoder().decode(it) }.getOrNull() } }
    Tile(picture, NxIcon.Computer, server.name, serverLines(server, status, s), press = play?.press, start = play?.into(server)) { tight ->
        status?.let { if (tight) PlayingLine(it) else Playing(it) }
    }
}

/** How many play on the server, as the largest thing on its tile after the name. */
@Composable
private fun Playing(status: ServerStatus) {
    val s = strings(WorldsNxModule.ID)
    when (status) {
        // As tall as the answer, so nothing moves when it comes.
        ServerStatus.Asking -> Column(Modifier.padding(end = 16.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(width = 52.dp, height = 18.dp).clip(NxShapes.tooltip).background(NxColor.wash(NxInk.main, 0.08f)))
            Box(Modifier.size(width = 34.dp, height = 10.dp).clip(NxShapes.tooltip).background(NxColor.wash(NxInk.main, 0.05f)))
        }
        ServerStatus.Silent -> NxText(s.text("worldsServerSilent"), Modifier.padding(end = 16.dp), style = NxType.labelMedium, color = NxInk.quiet, maxLines = 1)
        is ServerStatus.Online -> Column(Modifier.padding(end = 16.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(NxShapes.capsule).background(NxColor.status(Status.Success)))
                NxText(status.players?.let(NumberFormat.getIntegerInstance(s.locale)::format) ?: s.text("worldsServerUp"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = NxInk.main, maxLines = 1)
            }
            if (status.players != null) NxText(s.text(if (status.isFull) "worldsServerFull" else "worldsServerPlaying"), style = NxType.labelMedium, color = NxInk.quiet, maxLines = 1)
        }
    }
}

/** [Playing] as one line under the name, for a tile that has no room beside it. */
@Composable
private fun PlayingLine(status: ServerStatus) {
    val s = strings(WorldsNxModule.ID)
    when (status) {
        ServerStatus.Asking -> Box(Modifier.size(width = 64.dp, height = 12.dp).clip(NxShapes.tooltip).background(NxColor.wash(NxInk.main, 0.08f)))
        ServerStatus.Silent -> NxText(s.text("worldsServerSilent"), style = NxType.labelMedium, color = NxInk.quiet, maxLines = 1)
        is ServerStatus.Online -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(7.dp).clip(NxShapes.capsule).background(NxColor.status(Status.Success)))
            val said = status.players?.let { NumberFormat.getIntegerInstance(s.locale).format(it) + " " + s.text(if (status.isFull) "worldsServerFull" else "worldsServerPlaying") }
            NxText(said ?: s.text("worldsServerUp"), style = NxType.labelMedium, color = NxInk.main, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Some servers say they take none, which says nothing. */
private val ServerStatus.Online.isFull: Boolean get() = players?.let { most in 1..it } == true

/**
 * An entry with its [picture] to the edge, and carried on faintly under the text where [spread]. [aside] stands at the far
 * end, and in a tile too narrow for that, as on a phone held upright, it is told so and is a line under the name. One with
 * a [start] has the sign of it on its picture, and takes a press while [press] is [Press.Starts].
 */
@Composable
private fun Tile(
    picture: Any?,
    icon: IconKey,
    title: String,
    lines: List<String>,
    spread: Boolean = false,
    press: Press? = null,
    start: (() -> Unit)? = null,
    aside: (@Composable (Boolean) -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val starts = press == Press.Starts && start != null
    val lit = starts && hovered
    val pressed = if (start == null || press == null) Modifier else Modifier.hoverable(interaction)
        .clickable(interactionSource = interaction, indication = null, enabled = starts, onClickLabel = wordFor(press), onClick = start)
    BoxWithConstraints(Modifier.fillMaxWidth().height(TILE_HEIGHT).clip(NxShapes.card).background(NxColor.wash(NxInk.main, if (lit) 0.11f else 0.05f)).then(pressed)) {
        if (picture != null && spread) {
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
        val tight = aside != null && maxWidth < TIGHT
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = if (tight) TIGHT_PICTURE else TILE_HEIGHT, height = TILE_HEIGHT).background(NxColor.wash(NxInk.main, 0.08f)), contentAlignment = Alignment.Center) {
                if (picture == null) {
                    Symbol(icon, contentDescription = null, tint = NxInk.quiet, size = 28.dp)
                } else {
                    AsyncImage(model = picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                if (start != null && press != null) NxPlayMark(press.mark, lit, wordFor(press), Modifier.align(Alignment.BottomEnd).padding(4.dp), size = 30.dp)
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
                if (tight) aside(true)
                // As many as fit under the name with the line above.
                lines.take(if (tight) 1 else lines.size).forEach { NxText(it, fontFamily = familyForText(it), style = NxType.labelMedium, color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (!tight) aside?.invoke(false)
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

/** Its address where that is not the name again, then how far it is with who plays where it says, or else that it was joined by address. */
internal fun serverLines(server: Server, status: ServerStatus?, s: Strings): List<String> {
    val online = status as? ServerStatus.Online
    val said = online?.let { listOfNotNull(s.text("worldsServerLatency", it.latencyMillis), playersLine(it, s)).joinToString("  ·  ") }
    return listOfNotNull(server.address.takeIf { it != server.name && it.isNotEmpty() }, said ?: s.text("worldsServerDirect").takeIf { server.direct })
}

/** The first of the players the server names, and how many there are beside them. Null where it names none. */
internal fun playersLine(status: ServerStatus.Online, s: Strings): String? {
    val named = status.named.take(NAMED).takeIf { it.isNotEmpty() } ?: return null
    val more = (status.players ?: 0) - named.size
    val names = named.joinToString(", ")
    return if (more > 0) s.text("worldsServerMore", names, more) else names
}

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

/** Under this width a tile has no room for how many play beside its name. */
private val TIGHT = 340.dp
private val TIGHT_PICTURE = 64.dp

/** A server's place in the list, by which a tile in view is told from a heading or a world. */
private data class ServerKey(val at: Int) : Serializable

/** How many players a tile names. */
private const val NAMED = 2

/** How often the servers on screen are asked again. */
private val ASKED_EVERY = 60.seconds
