package dev.hivens.browse.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.hivens.catalogue.api.BROWSE_KINDS
import dev.hivens.catalogue.api.BrowseSort
import dev.hivens.catalogue.api.CatalogueCard
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.FilterClear
import dev.hivens.catalogue.api.FilterField
import dev.hivens.catalogue.api.FilterPick
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.api.SearchResults
import dev.hivens.catalogue.api.SearchStatus
import dev.hivens.catalogue.api.SourceIcon
import dev.hivens.catalogue.api.SourceView
import dev.hivens.catalogue.api.catalogueTypeOf
import dev.hivens.catalogue.pack.page.api.CataloguePackPage
import dev.hivens.history.api.History
import dev.hivens.history.api.HistoryKeys
import dev.hivens.i18n.api.Strings
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.ui.kit.loaderNames
import dev.hivens.pages.api.HistoryEntry
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.content.kit.LoaderGlyph
import dev.hivens.content.kit.hasLoaderGlyph
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.NxChoiceItem
import dev.hivens.ui.nx.NxChoiceMenu
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxMenuAlign
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.NxTooltip
import dev.hivens.ui.nx.RailBlock
import dev.hivens.ui.nx.RailGroup
import dev.hivens.ui.nx.RailLabel
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.catalogue.kit.PackMark
import dev.hivens.catalogue.kit.kitWords

/**
 * Browse's widgets: the pack being installed into, the search box, the chosen
 * filters and the results in the centre, and what is searched in the right rail.
 * The filter blocks of the rail are in BrowseFilterWidgets.kt.
 *
 * None of them talks to another. Each reads the window's [CatalogueKeys.Browse] and
 * changes it through the browse commands, which is why the rail can steer a list it
 * has never seen and why any of them can be moved or taken out in the editor without
 * the others noticing. Where no catalogue module is brought in they draw nothing.
 */

@Widget(id = "browse.search", displayName = "widget.browse.search")
@Composable
fun BrowseSearchWidget(instance: WidgetInstance) {
    val browse = rememberScopedSource(CatalogueKeys.Browse).valueOrNull() ?: return
    val setQuery = rememberScopedCommand(CatalogueKeys.SetQuery) ?: return
    val s = strings(BrowsePageModule.ID)
    val (text, type) = rememberEchoedText(browse.query, setQuery)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // On a narrow column the words of the pill took the field's whole width
        val narrow = maxWidth < NARROW_SEARCH
        SearchField(
            value         = text,
            onValueChange = type,
            placeholder   = searchPlaceholder(browse.kind, s),
            modifier      = Modifier.padding(bottom = 10.dp),
            // A project search is sorted. A source that lists its packs itself lists them
            // in its own order.
            trailing      = if (browse.type != null) {
                { SortPicker(browse.sort, wordless = narrow) }
            } else {
                null
            },
        )
    }
}

private val NARROW_SEARCH = 560.dp

private fun searchPlaceholder(kind: ProjectKind?, s: Strings): String = when (kind) {
    null -> s.text("browseSearchPlaceholder")
    ProjectKind.Mod -> s.text("browseSearchMods")
    ProjectKind.ResourcePack -> s.text("browseSearchResourcePacks")
    ProjectKind.ShaderPack -> s.text("browseSearchShaders")
}

/** The order of a catalogue search, as a pill at the end of the field. */
@Composable
private fun SortPicker(current: BrowseSort, wordless: Boolean) {
    val s = strings(BrowsePageModule.ID)
    val setSort = rememberScopedCommand(CatalogueKeys.SetSort)
    var open by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, animationSpec = Motion.tap, label = "sortChevron")
    val fade = Motion.fade
    val tap = Motion.tap
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(
        NxColor.wash(NxInk.quiet, if (hovered || open || shown) 0.16f else 0.10f),
        animationSpec = Motion.tap.of(),
        label = "sortFill",
    )
    Box {
        Row(
            modifier = Modifier
                .clip(NxShapes.card)
                .background(fill)
                .hoverable(interaction)
                .layerTrigger()
                .clickable(interactionSource = interaction, indication = null) { open = true }
                .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (wordless) {
                Symbol(NxIcon.Tune, contentDescription = s.text("browseSortLabel"), tint = NxInk.main, size = 18.dp)
            } else {
                NxText(s.text("browseSortLabel"), style = NxType.labelLarge, color = NxInk.quiet, maxLines = 1)
                AnimatedContent(
                    targetState    = current,
                    transitionSpec = { fade.enter togetherWith fade.exit using SizeTransform(clip = false) { _, _ -> tap.of() } },
                    label          = "sortValue",
                ) { sort ->
                    NxText(sort.label(s), style = NxType.labelLarge, color = NxInk.main, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            Symbol(NxIcon.ExpandMore, contentDescription = null, tint = NxInk.quiet, size = 18.dp, modifier = Modifier.rotate(turn))
        }
        NxChoiceMenu(expanded = open, onDismissRequest = { open = false }, align = NxMenuAlign.End, onShownChange = { shown = it }) {
            BrowseSort.entries.forEach { sort ->
                NxChoiceItem(label = sort.label(s), selected = sort == current) {
                    setSort?.invoke(sort)
                    open = false
                }
            }
        }
    }
}

// The ceiling is load-bearing: this lists lazily, and a lazy list cannot be
// measured against an unbounded axis.
@Widget(
    id = "browse.results",
    displayName = "widget.browse.results",
    minWidth = 320, minHeight = 200,
    maxWidth = 2400, maxHeight = 1600,
    needs = ["nav.show", CatalogueKeys.RESULTS_ID],
)
@Composable
fun BrowseResultsWidget(instance: WidgetInstance) {
    val browse = rememberScopedSource(CatalogueKeys.Browse).valueOrNull() ?: return
    val results = rememberScopedSource(CatalogueKeys.Results).valueOrNull() ?: return
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    // A result leaves Browse for its page: a catalogue pack's, or a project's, which
    // carries the target pack so the page can install into it.
    val openPack: (CatalogueCard) -> Unit = remember(show) {
        { pack -> show(CataloguePackPage.show(pack.origin, pack.id)) }
    }
    val openProject: (ProjectTarget) -> Unit = remember(show) { { show(ProjectPage.show(it)) } }
    val fade = Motion.fade
    // Each kind is its own list, so a change of kind crossfades one list into the
    // next instead of swapping the cards under the reader's eye. The list fading out
    // keeps drawing the answer it had, since the window's search has moved on.
    AnimatedContent(
        targetState    = browse.kind to browse.origin,
        transitionSpec = { fade.enter togetherWith fade.exit },
        modifier       = Modifier.fillMaxSize(),
        label          = "browseKind",
    ) { (kind, from) ->
        // An answer replaces the one on screen when it is ready, not when it is asked for.
        // A list swept away by a spinner on every keystroke took what the reader was
        // reading with it, so what is kept here is the last answer that arrived, and the
        // list says a search is running instead of leaving.
        val last = remember { arrayOf<SearchResults?>(null) }
        val mine = results.question?.let { it.kind == kind && it.origin == from } == true
        if (mine && results.status == SearchStatus.Loaded) last[0] = results
        val kept = last[0]
        val coming = mine && results.status == SearchStatus.Loading && kept != null
        val shown = when {
            !mine -> kept ?: SearchResults()
            coming -> checkNotNull(kept)
            else -> results
        }
        if (catalogueTypeOf(kind, browse.sources.firstOrNull { it.id == from }?.packType) == null) {
            val source = browse.sources.firstOrNull { it.id == from }
            PackBrowse(shown, openPack, shown = browse::shows, sourceName = source?.let { sourcePlace(it) } ?: from, coming = coming)
        } else {
            ProjectResults(results = shown, kind = kind, onOpenProject = openProject, onOpenPack = openPack, coming = coming)
        }
    }
}

/**
 * The pack the catalogue installs into, as a header over the search, the way the
 * catalogue's own app names the instance it is adding to: its mark, its name, what
 * it runs, a way back to it and a way to stop installing into it.
 *
 * Draws nothing without a pack, which is the ordinary case: an install from the
 * catalogue then asks where.
 */
@Widget(id = "browse.installing", displayName = "widget.browse.installing")
@Composable
fun BrowseInstallingWidget(instance: WidgetInstance) {
    val browse = rememberScopedSource(CatalogueKeys.Browse).valueOrNull() ?: return
    val setTarget = rememberScopedCommand(CatalogueKeys.SetTarget)
    val show = rememberScopedCommand(PagesKeys.Show)
    val history = rememberScopedSource(HistoryKeys.History).valueOrNull()
    val backTo = rememberScopedCommand(HistoryKeys.BackTo)
    val s = strings(BrowsePageModule.ID)
    val target = browse.target
    AnimatedVisibility(visible = target != null, enter = Motion.reveal.enter, exit = Motion.reveal.exit) {
        val t = target ?: return@AnimatedVisibility
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            NxSurface(SurfaceKind.Panel, shape = NxShapes.sheet, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NxTooltip(text = s.text("browseBackToPack")) {
                        NxIconButton(icon = NxIcon.ArrowBack, contentDescription = s.text("browseBackToPack"), onClick = {
                            val page = PackPage.show(t.packId)
                            val behind = history?.behind(page)
                            if (behind != null && backTo != null) backTo(behind) else show?.invoke(page)
                        })
                    }
                    PackMark(t.packId, t.name, 48.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        NxText(s.text("browseInstallingInto"), style = NxType.labelMedium, color = NxInk.quiet)
                        NxText(
                            t.name,
                            style = NxType.titleLarge,
                            color = NxInk.main,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (t.mcVersion.isNotBlank()) Fact(NxIcon.Inventory2, "Minecraft ${t.mcVersion}")
                            if (t.loader.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (hasLoaderGlyph(t.loader)) LoaderGlyph(t.loader, tint = NxInk.quiet, size = 16.dp)
                                    NxText(loaderLabel(t.loader), style = NxType.bodySmall, color = NxInk.quiet)
                                }
                            }
                        }
                    }
                    NxTooltip(text = s.text("browseLeaveTarget")) {
                        NxIconButton(icon = NxIcon.Close, contentDescription = s.text("browseLeaveTarget"), onClick = { setTarget?.invoke(null) })
                    }
                }
            }
            // A kind the pack does not take is still worth browsing, and only the
            // install is not on offer. Said here, where the pack is named.
            AnimatedVisibility(visible = browse.kind != null && !t.takes(browse.kind), enter = Motion.reveal.enter, exit = Motion.reveal.exit) {
                Row(Modifier.padding(start = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Symbol(NxIcon.Info, contentDescription = null, tint = NxColor.status(Status.Warning), size = 16.dp)
                    NxText(s.text("installTargetNotTaken"), style = NxType.bodySmall, color = NxColor.status(Status.Warning))
                }
            }
        }
    }
}

/** The nearest entry behind the one shown whose page [page] opens, or null where the history has none. */
internal fun History.behind(page: Show): HistoryEntry? {
    val wanted = HistoryEntry(page.screen, page.values).page
    return entries.dropLast(1).lastOrNull { it.page == wanted }
}

@Composable
private fun Fact(icon: IconKey, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Symbol(icon, contentDescription = null, tint = NxInk.quiet, size = 16.dp)
        NxText(text, style = NxType.bodySmall, color = NxInk.quiet)
    }
}

/**
 * The filters in force, as chips under the search: each one taken off by its own
 * cross, all of them at once when there are several, and the pack's own as locked
 * chips that say where they came from.
 */
@Widget(id = "browse.chips", displayName = "widget.browse.chips")
@Composable
fun BrowseChipsWidget(instance: WidgetInstance) {
    val browse = rememberScopedSource(CatalogueKeys.Browse).valueOrNull() ?: return
    val remove = rememberScopedCommand(CatalogueKeys.RemoveFilter)
    val clear = rememberScopedCommand(CatalogueKeys.ClearFilters)
    val s = strings(BrowsePageModule.ID)
    val type = browse.type
    val locked = if (type == null) emptyList() else browse.locked
    val lockedFields = locked.mapTo(HashSet()) { it.field }
    val chosen = type?.let { browse.chosenFor(it).filterNot { f -> f.field in lockedFields } }.orEmpty()
    val versions = rememberScopedSource(CatalogueKeys.Tags).valueOrNull()?.gameVersions.orEmpty()
    val loaders = loaderNames()
    val chips = chosenChips(chosen, versions, s, kitWords(), loaders)
    val enter = Motion.fade.enter + expandHorizontally(Motion.fade.of())
    val exit = Motion.fade.exit + shrinkHorizontally(Motion.fade.of())
    AnimatedVisibility(visible = chosen.isNotEmpty() || locked.isNotEmpty(), enter = Motion.reveal.enter, exit = Motion.reveal.exit) {
        val row = remember { ChipRow() }
        FlowRow(
            Modifier.fillMaxWidth().padding(bottom = 12.dp).animateContentSize(Motion.reveal.of()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Counted in chips, the way they read: one folded `1.20.x` is one choice
            // to the reader however many versions it holds.
            AnimatedVisibility(visible = chips.size > 1, enter = enter, exit = exit) {
                FilterChip(s.text("browseFiltersClearAll"), leading = NxIcon.FilterAltOff, emphasis = true) { if (type != null) clear?.invoke(FilterClear(type)) }
            }
            row.showing(chips).forEach { shown ->
                key(shown.id) {
                    AnimatedVisibility(visibleState = shown.seen, enter = enter, exit = exit) {
                        FilterChip(shown.chip.label, leading = NxIcon.Close, excluded = shown.chip.excluded) {
                            if (type != null && shown.seen.targetState) shown.chip.filters.forEach { remove?.invoke(FilterPick(type, it)) }
                        }
                    }
                }
            }
            locked.groupBy { it.field }.forEach { (field, values) ->
                val text = when (field) {
                    FilterField.Loader -> values.joinToString(", ") { loaders[it.value] }
                    else -> values.joinToString(", ") { it.value }
                }
                NxTooltip(text = s.text("browseFilterLockedBy", browse.target?.name.orEmpty())) {
                    FilterChip(text, leading = NxIcon.Lock, onClick = null)
                }
            }
        }
    }
}

@Composable
private fun FilterChip(
    text: String,
    leading: IconKey,
    excluded: Boolean = false,
    emphasis: Boolean = false,
    onClick: (() -> Unit)?,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(
        when {
            hovered && onClick != null -> NxColor.wash(NxInk.quiet, 0.20f)
            emphasis -> NxColor.wash(NxColor.lead(), 0.14f)
            else -> NxColor.wash(NxInk.quiet, 0.12f)
        },
        animationSpec = Motion.tap.of(),
        label = "chipFill",
    )
    val shape = NxShapes.dialog
    Row(
        Modifier.clip(shape).background(fill)
            .then(if (onClick != null) Modifier.hoverable(interaction).clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier)
            .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Symbol(leading, contentDescription = null, tint = NxInk.quiet, size = 14.dp)
        // Ruled out, it says so beside the cross that takes it off.
        if (excluded) Symbol(NxIcon.Block, contentDescription = null, tint = NxColor.status(Status.Error), size = 14.dp)
        NxText(text, style = NxType.labelLarge, color = if (emphasis) NxColor.lead() else NxInk.main, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * What is searched: four tiles for the four kinds, and for packs the source they
 * are listed from.
 *
 * A kind the chosen pack does not take stays on offer, dimmed, with the reason on
 * hover: browsing it is still useful, and only the install is not on offer.
 */
@Widget(
    id = "browse.scope",
    displayName = "widget.browse.scope",
    maxHeight = AS_TALL_AS_IT_IS,
)
@Composable
fun BrowseScopeWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Card, borderWidthDp = 1f) {
    BrowseScopeWidgetBody(instance)
}

@Composable
private fun BrowseScopeWidgetBody(instance: WidgetInstance) {
    val browse = rememberScopedSource(CatalogueKeys.Browse).valueOrNull() ?: return
    val setKind = rememberScopedCommand(CatalogueKeys.SetKind)
    val setOrigin = rememberScopedCommand(CatalogueKeys.SetOrigin)
    val s = strings(BrowsePageModule.ID)
    val sources = browse.sources
    val target = browse.target

    RailBlock(s.text("browseRailFind")) {
        Column(verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
            BROWSE_KINDS.chunked(2).forEach { pair ->
                // As tall as its taller tile, so a name that takes two lines does not
                // leave its neighbour short.
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                    pair.forEach { kind ->
                        val reason = if (target != null && kind != null && !target.takes(kind)) s.text("installTargetNotTaken") else null
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            val tile = @Composable {
                                KindTile(
                                    label    = kindLabel(kind, s),
                                    icon     = kindIcon(kind),
                                    selected = browse.kind == kind,
                                    dimmed   = reason != null,
                                    onClick  = { setKind?.invoke(kind) },
                                )
                            }
                            if (reason != null) NxTooltip(text = reason) { tile() } else tile()
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = browse.kind == null && sources.size > 1,
            enter   = Motion.reveal.enter,
            exit    = Motion.reveal.exit,
        ) {
            RailGroup {
                RailLabel(s.text("browseRailSource"))
                SourceSwitch(sources, browse.origin) { setOrigin?.invoke(it) }
            }
        }
        // A driver clicks a source by its id.
    }
}

internal val TILE_GAP = 6.dp

private fun kindIcon(kind: ProjectKind?): IconKey = when (kind) {
    null -> NxIcon.Inventory2
    ProjectKind.Mod -> NxIcon.Build
    ProjectKind.ResourcePack -> NxIcon.Palette
    ProjectKind.ShaderPack -> NxIcon.LightMode
}

/**
 * One choice as a tile: its mark over its name, filled with the accent while chosen.
 * With [glyphFill] the mark fills in as it is chosen, for a tile that is switched on
 * and off rather than picked from a set. A [sourceIcon] is a source's own mark, drawn
 * in place of [icon].
 */
@Composable
internal fun KindTile(
    label: String,
    icon: IconKey,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    glyphFill: Boolean = false,
    sourceIcon: SourceIcon? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(
        when {
            selected -> NxColor.wash(NxColor.lead(), 0.20f)
            hovered -> NxColor.wash(NxInk.quiet, 0.14f)
            else -> NxColor.wash(NxInk.quiet, 0.07f)
        },
        animationSpec = Motion.colorShift.of(),
        label = "tileFill",
    )
    val edge by animateColorAsState(
        if (selected) NxColor.lead() else Color.Transparent,
        animationSpec = Motion.colorShift.of(),
        label = "tileEdge",
    )
    val ink by animateColorAsState(
        when {
            selected -> NxColor.lead()
            hovered -> NxInk.main
            else -> NxInk.quiet
        },
        animationSpec = Motion.colorShift.of(),
        label = "tileInk",
    )
    // The chosen tile's mark rises a little, which is the one motion that says
    // "this one" without a second colour.
    val lift by animateFloatAsState(if (selected) 1f else 0f, animationSpec = Motion.emphasis, label = "tileLift")
    val solid by animateFloatAsState(if (selected && glyphFill) 1f else 0f, animationSpec = Motion.emphasis, label = "tileGlyphFill")
    val shape = NxShapes.card
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = TILE_HEIGHT)
            .alpha(if (dimmed && !selected) 0.5f else 1f)
            .clip(shape)
            .background(fill)
            .border(1.dp, edge, shape)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        if (sourceIcon != null) {
            SourceMark(sourceIcon, tint = ink, size = 22.dp, fill = solid, modifier = Modifier.offset { IntOffset(0, ((-2).dp * lift).roundToPx()) })
        } else {
            Symbol(icon, contentDescription = null, tint = ink, fill = solid, size = 22.dp, modifier = Modifier.offset { IntOffset(0, ((-2).dp * lift).roundToPx()) })
        }
        NxText(
            label,
            style = NxType.labelLarge,
            color = ink,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

private val TILE_HEIGHT = 64.dp

/**
 * Two or more sources as one switch: a track with a thumb that slides to the chosen
 * one, rather than buttons that light up in turn.
 */
@Composable
private fun SourceSwitch(sources: List<SourceView>, selected: String, onSelect: (String) -> Unit) {
    val shape = NxShapes.card
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(SWITCH_HEIGHT).clip(shape).background(NxColor.wash(NxInk.quiet, 0.08f)).padding(3.dp),
    ) {
        val cell = maxWidth / sources.size
        val index = sources.indexOfFirst { it.id == selected }.coerceAtLeast(0)
        val at by animateDpAsState(cell * index, animationSpec = Motion.track.of(), label = "sourceThumb")
        Box(
            Modifier.offset { IntOffset(at.roundToPx(), 0) }.width(cell).fillMaxSize()
                .clip(NxShapes.control)
                .background(NxColor.wash(NxColor.lead(), 0.22f)),
        )
        Row(Modifier.fillMaxSize()) {
            sources.forEach { source ->
                val chosen = source.id == selected
                val ink by animateColorAsState(
                    if (chosen) NxColor.lead() else NxInk.quiet,
                    animationSpec = Motion.colorShift.of(),
                    label = "sourceInk",
                )
                Row(
                    Modifier.weight(1f).fillMaxSize().clip(NxShapes.control).clickable { onSelect(source.id) },
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SourceMark(source.icon, tint = ink, size = 16.dp)
                    NxText(sourceLabel(source), style = NxType.labelLarge, color = ink, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

private val SWITCH_HEIGHT = 38.dp
