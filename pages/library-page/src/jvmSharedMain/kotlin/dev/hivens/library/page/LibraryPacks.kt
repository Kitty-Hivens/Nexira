package dev.hivens.library.page

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.i18n.api.strings
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.pack.ui.kit.noLoaderLabel
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.pack.ui.kit.sourceName
import dev.hivens.pack.ui.kit.stageEdge
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackView
import dev.hivens.pages.api.PagesKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.DestructiveConfirmDialog
import dev.hivens.ui.nx.GhostShape
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxSelect
import dev.hivens.ui.nx.NxStandIn
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.StandInWords
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

/**
 * Every pack there is, as covers in as many columns as fit, with a search, the sources, the loaders and an order over
 * them. The first tile adds one: from the catalogue, from nothing, or from a file.
 *
 * It stands on the home under what is recent, last, since it is as long as the library is. The page that holds it
 * scrolls, so it is not a lazy list, and past [FIRST] packs the rest are asked for. Its ceiling is as good as none: left
 * unsaid a page that scrolls holds a widget to one window, which cut the list after its second row.
 */
@Widget(
    id = "library.packs",
    enter = "rise",
    displayName = "widget.library.packs",
    minWidth = 320, minHeight = 240,
    maxHeight = 40_000,
    needs = ["nav.show", "packs.library", "pack.delete"],
)
@Composable
fun LibraryPacks(instance: WidgetInstance) {
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    val all = rememberScopedSource(PackKeys.Library).valueOrNull() ?: return
    // Runs on the app's level, not this composition: leaving the page mid-delete
    // cancelled it halfway through the tree.
    val deletePack = rememberScopedCommand(PackKeys.DeletePack) ?: return
    val openFolder = rememberScopedCommand(PackKeys.OpenFolder)
    val session = rememberScopedSource(AccountKeys.Session).valueOrNull()
    val s = strings(LibraryPageModule.ID)

    var query by rememberSaveable { mutableStateOf("") }
    var origin by rememberSaveable { mutableStateOf<String?>(null) }
    var loader by rememberSaveable { mutableStateOf<String?>(null) }
    var order by rememberSaveable { mutableStateOf(PackOrder.Played) }
    var limit by rememberSaveable { mutableIntStateOf(FIRST) }
    var deleting by remember { mutableStateOf<PackView?>(null) }

    val origins = remember(all) { all.map { it.source.origin }.distinct().sorted() }
    val loaders = remember(all) { all.map { it.loaderId }.distinct().sorted() }
    // One pack is found without looking for it.
    val searched = all.size > 1
    // A source or a loader whose last pack is gone has no chip to be let go with, and nothing narrows without the bar.
    val listing = if (searched) PackListing(query, origin?.takeIf { it in origins }, loader?.takeIf { it in loaders }, order) else PackListing(order = order)
    val packs = remember(all, listing) { all.listed(listing) }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val edge = stageEdge(maxWidth)
        Column(Modifier.fillMaxWidth().padding(start = edge, end = edge, top = 28.dp, bottom = FloatingRoom), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NxText(s.text("libraryAllTitle"), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = NxInk.main)
                NxText(all.size.toString(), fontSize = 18.sp, color = NxInk.quiet)
            }
            if (searched) {
                ListingBar(
                    listing = listing,
                    origins = origins,
                    loaders = loaders,
                    onQuery = { query = it },
                    onOrigin = { origin = it },
                    onLoader = { loader = it },
                    onOrder = { order = it },
                )
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = ((maxWidth + GAP) / (TILE_MIN + GAP)).toInt().coerceAtLeast(1)
                val width = (maxWidth - GAP * (columns - 1)) / columns
                val height = tileHeight(width)
                Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
                    // Null is the tile that adds a pack.
                    (listOf<PackView?>(null) + packs.take(limit)).chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                            row.forEach { pack ->
                                // By the pack: another in its place is another tile, and not this one with its state.
                                key(pack?.id) {
                                    if (pack == null) {
                                        AddPackTile(width, if (columns == 1) ADD_ALONE else height)
                                    } else {
                                        PackTile(
                                            pack = pack,
                                            control = rememberLaunchControl(pack, session),
                                            width = width,
                                            height = height,
                                            onOpen = { show(PackPage.show(pack.id)) },
                                            onOpenFolder = openFolder?.let { open -> { open(pack.id) } },
                                            onDelete = { deleting = pack },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (packs.isEmpty() && all.isNotEmpty()) {
                        NxStandIn(GhostShape.Tile, Modifier.fillMaxWidth().height(180.dp), StandInWords(NxIcon.Search, s.text("libraryNothingFound")))
                    }
                    if (packs.size > limit) {
                        NxButton(s.text("libraryShowRest", packs.size - limit), onClick = { limit = Int.MAX_VALUE }, style = NxButtonStyle.Secondary)
                    }
                }
            }
        }
    }

    deleting?.let { target ->
        DestructiveConfirmDialog(
            title = s.text("packCardDeleteTitle", target.name),
            body = s.text("packCardDeleteBody"),
            confirmLabel = s.text("editorDelete"),
            dismissLabel = s.text("editorCancel"),
            onConfirm = { deletePack(target.id) },
            onDismiss = { deleting = null },
        )
    }
}

/** What narrows the packs and what orders them, in one line where it fits. */
@Composable
private fun ListingBar(
    listing: PackListing,
    origins: List<String>,
    loaders: List<String>,
    onQuery: (String) -> Unit,
    onOrigin: (String?) -> Unit,
    onLoader: (String?) -> Unit,
    onOrder: (PackOrder) -> Unit,
) {
    val s = strings(LibraryPageModule.ID)
    val names = loaders.associateWith { if (it == VANILLA) noLoaderLabel() else loaderLabel(it) }
    val search: @Composable (Modifier) -> Unit = { NxField(listing.query, onQuery, s.text("librarySearch"), it, textStyle = NxType.bodyLarge.copy(color = NxInk.main)) }
    val choices: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (origins.size > 1) {
                val from = origins.associateWith { sourceName(PackOrigin(it)) }
                NxSelect(anyOr(origins), Choice(listing.origin), { onOrigin(it.id) }, label = { it.id?.let(from::get) ?: s.text("libraryAnySource") }, modifier = Modifier.width(SELECT))
            }
            if (loaders.size > 1) {
                NxSelect(anyOr(loaders), Choice(listing.loader), { onLoader(it.id) }, label = { it.id?.let(names::get) ?: s.text("libraryAnyLoader") }, modifier = Modifier.width(SELECT))
            }
            NxSelect(PackOrder.entries, listing.order, onOrder, label = { s.text(it.label) }, modifier = Modifier.width(SELECT))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= ONE_LINE) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f)) { search(Modifier.widthIn(max = 520.dp).fillMaxWidth()) }
                choices()
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                search(Modifier.fillMaxWidth())
                Box(Modifier.horizontalScroll(rememberScrollState())) { choices() }
            }
        }
    }
}

/** One of the values to narrow by, or any of them where [id] is null, which a select would read as nothing chosen. */
private data class Choice(val id: String?)

private fun anyOr(ids: List<String>): List<Choice> = listOf(Choice(null)) + ids.map(::Choice)

/** How many packs are drawn before the rest are asked for. */
private const val FIRST = 48

private val GAP = 16.dp
private val TILE_MIN = 280.dp
private val SELECT = 190.dp

/** How tall the tile that adds is where it has no neighbour to be as tall as. */
private val ADD_ALONE = 192.dp
private val ONE_LINE = 1100.dp
