package dev.hivens.browse.page

import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import dev.hivens.catalogue.api.CatalogueCard
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.InstallRefusal
import dev.hivens.catalogue.api.InstallSubject
import dev.hivens.catalogue.api.ProjectHit
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.api.ResultsScroll
import dev.hivens.catalogue.api.ScrollMark
import dev.hivens.catalogue.api.SearchResults
import dev.hivens.catalogue.api.SearchStatus
import dev.hivens.catalogue.api.SkipReason
import dev.hivens.i18n.api.Strings
import dev.hivens.content.kit.LoaderGlyph
import dev.hivens.content.kit.hasLoaderGlyph
import dev.hivens.content.kit.relativeAge
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.NxMetaChip
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxTooltip
import dev.hivens.ui.nx.RetryStateBlock
import dev.hivens.ui.nx.Picture
import dev.hivens.content.kit.warm
import dev.hivens.ui.press.clickable
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Status
import dev.hivens.pack.ui.kit.decorativeColor
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.catalogue.kit.compactCount
import dev.hivens.catalogue.kit.InstallDialog
import dev.hivens.catalogue.kit.CardPhase
import dev.hivens.catalogue.kit.CardInstall
import dev.hivens.catalogue.kit.label
import dev.hivens.catalogue.kit.categoryLabel
import dev.hivens.catalogue.kit.kitWords

/**
 * The catalogue's results for one project type, as the window's search found them.
 *
 * A card opens the project's page, or a modpack's. When the search installs into a
 * pack every card carries an install straight into it. Without one a card carries the
 * install that asks where, see [InstallDialog]. A modpack is not installed into a
 * pack, so its card is only a way to its page.
 */
@Composable
internal fun ProjectResults(
    results: SearchResults,
    kind: ProjectKind?,
    onOpenProject: (ProjectTarget) -> Unit,
    onOpenPack: (CatalogueCard) -> Unit,
    modifier: Modifier = Modifier,
    /** Whether a newer answer to this question is on its way behind the list that is up. */
    coming: Boolean = false,
) {
    val s = strings(BrowsePageModule.ID)
    val retry = rememberScopedAction(CatalogueKeys.RetryResults)
    val more = rememberScopedAction(CatalogueKeys.MoreResults)
    val scroll = rememberScopedCommand(CatalogueKeys.ScrollResults)
    val installResult = rememberScopedCommand(CatalogueKeys.InstallResult)
    var choosing by remember { mutableStateOf<InstallSubject?>(null) }
    // The pack installs go into, where the search has one that takes the kind.
    val packId = results.question?.packId?.takeIf { kind != null }

    PuppetClick("browse.retry") { retry?.invoke() }

    choosing?.let { subject -> InstallDialog(subject) { choosing = null } }

    // Every icon of a page as the page lands, rather than as its card scrolls into view.
    val imageContext = LocalPlatformContext.current
    val iconEdge = with(LocalDensity.current) { ICON_WIDE.roundToPx() }
    val warmed = remember(results.question) { HashSet<String>() }
    LaunchedEffect(results.question, results.projects, iconEdge) {
        val loader = SingletonImageLoader.get(imageContext)
        results.projects.mapNotNull { it.iconUrl }.filter { warmed.add(it) }.forEach { loader.warm(imageContext, it, iconEdge, iconEdge) }
    }

    when (results.status) {
        SearchStatus.Loading -> BrowseLoading()
        is SearchStatus.Failed -> RetryStateBlock(
            title      = s.text("modBrowserErrorTitle"),
            message    = s.text("modBrowserErrorMessage"),
            retryLabel = s.text("browseRetry"),
            onRetry    = { retry?.invoke() },
            modifier   = modifier.fillMaxSize(),
        )
        SearchStatus.Empty -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            NxText(s.text("contentEmpty"), style = NxType.bodyMedium, color = NxInk.quiet)
        }
        SearchStatus.NoSource -> BrowseEmpty(notice = checkNotNull(browseNotice(SearchStatus.NoSource, "", s)), onRetry = null)
        SearchStatus.Loaded -> BoxWithConstraints(modifier.fillMaxSize()) {
            // The catalogue's own break: a narrow column takes the small icon so the
            // title keeps its width.
            val icon = if (maxWidth >= WIDE_CARD) ICON_WIDE else ICON_NARROW
            val stacked = maxWidth < STACKED_CARD
            // One list per question: it starts where the reader left that question's
            // answer, and says where they leave it under that question's name. Shared
            // across questions, a kept answer shown in place of another kept the other's
            // position, and a position was recorded under the question asked next.
            key(results.question) {
                val question = results.question
                val listState = rememberLazyListState(results.scroll.index, results.scroll.offset)
                DisposableEffect(listState) {
                    onDispose {
                        question?.let { scroll?.invoke(ResultsScroll(it, ScrollMark(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset))) }
                    }
                }
                LaunchedEffect(listState, results.projects.size) {
                    val total = results.projects.size
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                        .collect { last -> if (last >= total - 3) more?.invoke() }
                }
                ResultsArea(listState, coming) {
                    LazyColumn(
                        state               = listState,
                        modifier            = Modifier.fillMaxSize(),
                        contentPadding      = PaddingValues(end = RESULTS_BAR_LANE, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(CARD_GAP),
                    ) {
                        items(items = results.projects, key = { it.projectId }) { hit ->
                            val id = hit.projectId
                            val open = if (kind == null) {
                                { onOpenPack(modpackOf(hit, question?.origin.orEmpty())) }
                            } else {
                                { onOpenProject(ProjectTarget.Catalogue(id, packId)) }
                            }
                            val subject = InstallSubject(id, hit.title, hit.iconUrl, hit.author, source = results.projectSource)
                            val install = if (packId != null) {
                                { installResult?.invoke(id); Unit }
                            } else {
                                { choosing = subject }
                            }
                            val problem = results.problems[id]
                            PuppetClick("browse.project.$id") { open() }
                            if (kind != null) PuppetClick("browse.install.$id") { install() }
                            ProjectCard(
                                hit      = hit,
                                iconSize = icon,
                                stacked  = stacked,
                                note     = problem?.label(kitWords()) ?: results.missing[id]?.let { s.text("modPageInstallMissing", it) },
                                onOpen   = open,
                                modifier = Modifier.animateItem(
                                    fadeInSpec    = Motion.fade,
                                    placementSpec = Motion.reveal.of<IntOffset>(),
                                    fadeOutSpec   = Motion.fade,
                                ),
                                action   = if (kind == null) {
                                    null
                                } else {
                                    {
                                        CardInstall(
                                            phase = when {
                                                id in results.present -> CardPhase.Installed
                                                id in results.working -> CardPhase.Working
                                                problem != null -> CardPhase.Failed
                                                else -> CardPhase.Offered
                                            },
                                            onInstall = install,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A modpack the project search found, as the pack page of the source it was listed from opens it. */
private fun modpackOf(hit: ProjectHit, origin: String) = CatalogueCard(
    origin = origin,
    id = hit.projectId,
    title = hit.title,
    tagline = hit.description,
    iconUrl = hit.iconUrl,
    bannerUrl = hit.featuredGallery ?: hit.gallery.firstOrNull(),
    tags = hit.categories,
)

/**
 * One search result, laid out the way the catalogue lays its own: the mark on the
 * left, the name with its author and the summary beside it, the tags along the
 * bottom, and the numbers down the right edge under the action.
 *
 * [note] is said under the summary, for what went wrong with the card's install.
 */
@Composable
fun ProjectCard(
    hit: ProjectHit,
    modifier: Modifier = Modifier,
    iconSize: Dp = ICON_WIDE,
    /** The numbers and the action under the text rather than beside it, for a column too narrow to spare the width. */
    stacked: Boolean = false,
    note: String? = null,
    onOpen: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val s = strings(BrowsePageModule.ID)
    val shape = NxShapes.card
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    // The edge warms toward the accent under the pointer, which is how a card that
    // opens on click says so before it is clicked.
    val edge by animateColorAsState(
        targetValue   = if (hovered && onOpen != null) NxColor.wash(NxColor.lead(), 0.55f) else Color.Transparent,
        animationSpec = Motion.tap.of(),
        label         = "cardEdge",
    )
    NxSurface(
        SurfaceKind.Card,
        shape    = shape,
        modifier = modifier.fillMaxWidth().border(1.dp, edge, shape),
    ) {
        val area = Modifier
            .fillMaxWidth()
            .hoverable(interaction)
            .then(if (onOpen != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onOpen) else Modifier)
            .padding(CARD_PADDING)
        val text = @Composable { width: Modifier ->
            Column(width, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NxText(
                        hit.title,
                        style      = NxType.titleLarge,
                        fontSize   = TITLE,
                        color      = NxInk.main,
                        fontWeight = FontWeight.SemiBold,
                        maxLines   = 1,
                        overflow   = TextOverflow.Ellipsis,
                        modifier   = Modifier.weight(1f, fill = false),
                    )
                    if (hit.author.isNotBlank()) {
                        NxText(
                            s.text("browseByAuthor", hit.author),
                            style    = NxType.bodyMedium,
                            color    = NxInk.quiet,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                }
                if (hit.description.isNotBlank()) {
                    NxText(
                        hit.description,
                        style    = NxType.bodyMedium,
                        color    = NxInk.main,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                note?.let {
                    NxText(it, style = NxType.labelMedium, color = NxColor.status(Status.Error), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                ProjectTags(hit.displayCategories.ifEmpty { hit.categories }, max = if (action != null) TAGS_WITH_ACTION else TAGS)
            }
        }
        val stats = @Composable {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Stat(NxIcon.Download, hit.downloads, s.text("modPageStatDownloads"))
                Stat(NxIcon.Favorite, hit.follows, s.text("modPageStatFollowers"))
            }
        }
        if (stacked) {
            Column(area, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProjectIcon(hit, iconSize)
                    text(Modifier.weight(1f))
                }
                // A row gave the action what the numbers left, and cut its label short
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement   = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    stats()
                    action?.invoke()
                }
            }
        } else {
            Row(area, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProjectIcon(hit, iconSize)
                text(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    action?.invoke()
                    stats()
                    if (hit.dateModified.isNotBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Symbol(NxIcon.History, contentDescription = null, tint = NxInk.quiet, size = 16.dp)
                            NxText(
                                s.text("modUpdatedOn", relativeAge(hit.dateModified)),
                                style    = NxType.labelMedium,
                                color    = NxInk.quiet,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A count with its mark, compact on the card and whole in the tooltip. */
@Composable
private fun Stat(icon: IconKey, n: Long, unit: String) {
    val s = strings(BrowsePageModule.ID)
    NxTooltip(text = "%,d %s".format(n, unit)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Symbol(icon, contentDescription = null, tint = NxInk.quiet, size = STAT_ICON)
            NxText(compactCount(n, s), style = NxType.bodyMedium, color = NxInk.main, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/**
 * The catalogue's tags for a card, loaders with their own mark, then a count of
 * the rest. One line: a chip is placed at its own width or not at all.
 */
@Composable
private fun ProjectTags(tags: List<String>, max: Int) {
    if (tags.isEmpty()) return
    val s = strings(BrowsePageModule.ID)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        maxLines              = 1,
    ) {
        tags.take(max).forEach { tag ->
            val loader = hasLoaderGlyph(tag)
            NxMetaChip(
                if (loader) loaderLabel(tag) else kitWords().categoryLabel(tag),
                tone    = NxMetaChipTone.Surface,
                leading = if (loader) {
                    { LoaderGlyph(tag, tint = NxInk.quiet, size = 12.dp) }
                } else {
                    null
                },
            )
        }
        val hidden = tags.size - max
        if (hidden > 0) NxMetaChip("+$hidden", tone = NxMetaChipTone.Surface)
    }
}

@Composable
private fun ProjectIcon(hit: ProjectHit, size: Dp) {
    val shape = NxShapes.card
    val hue = decorativeColor(hit.title)
    Picture(hit.iconUrl, Modifier.size(size).clip(shape)) {
        // The letter is for a project with no icon. While one is on its way, and where it
        // did not come, the card holds the flat hue: a letter in place of a picture that
        // is still coming reads as a picture the project does not have.
        Box(Modifier.matchParentSize().background(hue), contentAlignment = Alignment.Center) {
            if (hit.iconUrl.isNullOrBlank()) {
                NxText(
                    hit.title.firstOrNull()?.uppercase() ?: "?",
                    style      = if (size >= ICON_WIDE) NxType.headlineMedium else NxType.titleLarge,
                    color      = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * The card's measurements, taken off the catalogue's own list: sixteen inside, a
 * hundred for the mark and sixty-four below the width where the column cannot
 * spare it, twenty for the name.
 */
private val CARD_PADDING = 16.dp
private val CARD_GAP = 10.dp
internal val ICON_WIDE = 100.dp
val ICON_NARROW = 64.dp
private val WIDE_CARD = 850.dp
private val STACKED_CARD = 560.dp
private val TITLE = 20.sp
private val STAT_ICON = 20.dp

/** Tags named before counting: one fewer when the action takes part of the width. */
private const val TAGS = 5
private const val TAGS_WITH_ACTION = 4
