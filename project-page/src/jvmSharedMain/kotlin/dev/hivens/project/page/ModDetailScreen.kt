package dev.hivens.project.page

import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isPlayableVideoUrl
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.pack.ui.kit.rememberLinkFollower
import dev.hivens.widget.api.SystemKeys
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.InstallOffer
import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.InstallSubject
import dev.hivens.catalogue.api.ProjectInstall
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectSource
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.api.ProjectVisit
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxKebabButton
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.nx.NxMetaChip
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxTabRow
import dev.hivens.ui.nx.RetryStateBlock
import dev.hivens.content.kit.ImageGallery
import dev.hivens.content.kit.galleryMedia
import dev.hivens.markup.compose.MarkdownPage
import dev.hivens.pack.ui.kit.rememberBrowserOpener
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.scope.ProvideScoped
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status
import dev.hivens.catalogue.kit.ProjectHeader
import dev.hivens.catalogue.kit.HeaderStat
import dev.hivens.catalogue.kit.compactCount
import dev.hivens.catalogue.kit.ChangelogPane
import dev.hivens.catalogue.kit.VersionsPane
import dev.hivens.catalogue.kit.ProjectTag
import dev.hivens.catalogue.kit.tagSearch
import dev.hivens.catalogue.kit.InstallChooser
import dev.hivens.catalogue.kit.InstallNotes
import dev.hivens.catalogue.kit.rememberProjectVisit
import dev.hivens.catalogue.kit.rememberProjectPage
import dev.hivens.catalogue.kit.categoryLabel
import dev.hivens.catalogue.kit.kitWords

/**
 * The project page: a header, the tabs, and the body.
 *
 * No way back of its own. The shell already carries one, twice: the top bar's
 * arrow and the breadcrumb that ends on this page. A third, wedged between the
 * window edge and the project's own mark, was one more thing to read before the
 * page starts and pushed the mark off the margin every other page keeps.
 *
 * Nothing else, on purpose. The compatibility, links and details blocks live in
 * the right rail, one record beside every page whose widgets each show on the
 * screens their [WidgetInstance.shownOn] and [WidgetInstance.hiddenOn] name. A page
 * carrying its own right-hand column would stand a third column next to it. The
 * page publishes what it knows and the rail's blocks read it, so neither reaches
 * into the other.
 */
@Composable
fun ModDetailScreen(
    instance: WidgetInstance,
    target: ProjectTarget,
    /**
     * Opens one build's own page. Carries the build's number as well as its id,
     * because the breadcrumb needs a name on the first frame and the row that was
     * clicked already has one.
     */
    onOpenVersion: (versionId: String, versionNumber: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visit = rememberProjectVisit(target)
    val view = rememberProjectPage(target, visit)

    // Saveable, not remembered. The only way to a build's page is the Versions
    // tab, and the shell keeps a screen's saveable state across a visit, so
    // without this, Back from a build always landed on Description, which is not
    // the tab anybody left from.
    val tabState = rememberSaveable(
        visit,
        stateSaver = Saver(save = { it.name }, restore = { ModPageTab.valueOf(it) }),
    ) { mutableStateOf(ModPageTab.Description) }
    var tab by tabState
    val gallery = remember(view.project) { galleryMedia(view.project?.gallery.orEmpty(), videos = false) }
    // A tab with nothing behind it is not drawn, which is what the reference does:
    // a project with no shots has no gallery to open, and a tab that leads to an
    // empty pane is a click that tells the reader nothing they could not have been
    // told by its absence. Asked once the page has loaded: before that every page
    // has no shots, and a Gallery tab restored on the way back was reset to
    // Description on the first frame.
    LaunchedEffect(gallery, tab, view.loading) {
        tab = tabOnceLoaded(tab, view.loading, noGallery = gallery.isEmpty())
    }

    val page = ProjectPagePart(
        view = view,
        tab = tabState,
        gallery = gallery,
        onOpenVersion = { b -> onOpenVersion(b.id, b.versionNumber.ifBlank { b.name }) },
    )

    // A container: the header and the tabs in `header`, the tab's pane in
    // `body`, each slot on the panel it always sat on. The widgets read the page
    // over this page's level, where nothing outside the page can reach it.
    ProvideScoped(ProjectPageSource, page) {
        Column(modifier.fillMaxSize()) {
            // The header and the tabs sit on a panel of their own, like the body under
            // them. On the bare page they lay over whatever the wallpaper had there, and
            // no ink the theme can pick reads on a picture it has never seen.
            NxSurface(
                kind = SurfaceKind.Panel,
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp),
            ) {
                SlotRenderer(
                    instance,
                    SlotId("header"),
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
                )
            }
            NxSurface(
                kind = SurfaceKind.Panel,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
            ) {
                SlotRenderer(instance, SlotId("body"), Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * The pane the page's tab shows. Only the description scrolls as a page: the
 * versions pane is a list beside its notes and does its own scrolling in two
 * places, so wrapping it in a third would move the whole thing to reach the bottom
 * of either.
 */
@Composable
internal fun ProjectPageBody(page: ProjectPagePart, modifier: Modifier = Modifier) {
    val view = page.view
    val reload = rememberScopedAction(CatalogueKeys.ReloadProject)
    val onReload = { reload?.invoke(); Unit }
    // Leaving a tab disposes its pane, so everything the pane remembered went with
    // it and coming back landed at the top of a list the reader had scrolled down.
    // Every scroll position in here is already saveable, `rememberLazyListState` and
    // `rememberScrollState` both being `rememberSaveable` underneath; what was
    // missing is somewhere for a disposed pane's saved values to wait. The holder
    // keeps one bundle per pane for as long as the page is open.
    //
    // Keyed by the visit as well as the tab, so the bundles of the project read
    // before this one cannot restore into it: the page outlives a visit, and a
    // scroll position restored across two different projects is worse than losing
    // it. Each bundle is a couple of integers, so holding the ones a reader walked
    // past costs nothing worth reclaiming.
    val panes = rememberSaveableStateHolder()
    Box(modifier) {
        panes.SaveableStateProvider("${view.visit}/${page.tab.name}") {
            when (page.tab) {
                // Sixteen all round, the same as the rail's blocks. The body and the
                // sidebar are the same kind of card in the reference and giving one of
                // them a different inset is what makes a page look assembled from parts.
                //
                // The description scrolls itself, so this pane does not: a page's cost is
                // then the screenful in front of the reader and not the length of the
                // description. Everything else the body can be is one block, which
                // scrolls with nothing to scroll.
                ModPageTab.Description -> Body(
                    state = view,
                    onRetry = onReload,
                    padding = 16.dp,
                    modifier = Modifier.fillMaxSize(),
                )
                ModPageTab.Versions -> VersionsPane(
                    view = view,
                    onOpenVersion = page.onOpenVersion,
                    onReload = onReload,
                    modifier = Modifier.fillMaxSize(),
                )
                ModPageTab.Changelog -> ChangelogPane(view, onReload = onReload, modifier = Modifier.fillMaxSize())
                ModPageTab.Gallery -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                ) {
                    // The pack gallery's own component. One strip, one lightbox, one
                    // answer to a shot with no caption. A project's shots are stills, so it is handed no player.
                    ImageGallery(page.gallery, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** Which pane the page is showing. */
internal enum class ModPageTab { Description, Versions, Changelog, Gallery }

/**
 * The tab to show once the page knows what it has: a Gallery tab on a project with
 * no shots goes back to Description. Asked only after loading, because until then
 * every project has no shots and a Gallery tab restored on the way back was lost.
 */
internal fun tabOnceLoaded(tab: ModPageTab, loading: Boolean, noGallery: Boolean): ModPageTab =
    if (!loading && noGallery && tab == ModPageTab.Gallery) ModPageTab.Description else tab

/**
 * The description, or what stands in for it while there is none.
 *
 * [padding] is the inset of the pane: the description takes it as the list's own, so the
 * blocks it is not showing cost nothing, and everything else here takes it as padding.
 */
@Composable
internal fun Body(
    state: ProjectPageView,
    onRetry: () -> Unit,
    padding: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val s = strings(ProjectPageModule.ID)
    val follow = rememberLinkFollower(state.packId)
    val showOverWindow = rememberScopedCommand(MediaKeys.ShowVideo)
    // What is not a description is one block, so it is laid out rather than listed.
    val plain: @Composable (@Composable () -> Unit) -> Unit = { content ->
        Column(modifier.padding(padding)) { content() }
    }
    when {
        state.loading -> plain {
            Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                NxSpinner(
                    color = NxColor.wash(NxColor.lead(), 0.6f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        // The lookup did not run. Distinct from a project that has no body, and
        // the only one of the three that is worth offering to try again.
        state.failed -> plain {
            RetryStateBlock(
                title = s.text("contentTabFetchErrorTitle"),
                message = s.text("contentTabFetchErrorGeneric"),
                retryLabel = s.text("contentTabRetry"),
                onRetry = onRetry,
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                titleStyle = NxType.titleMedium,
            )
        }
        state.body != null -> MarkdownPage(
            markdown = state.body.orEmpty(),
            modifier = modifier.fillMaxWidth(),
            contentPadding = PaddingValues(padding),
            // A video plays in the window, the way the pack's own page plays one, and
            // everything else is a link: one to another mod opens that mod HERE. Where
            // nothing answers the video command, which is a build with no media module,
            // a video is a link like any other and goes out to a browser.
            onLink = { url -> if (showOverWindow != null && isPlayableVideoUrl(url)) showOverWindow(VideoShow(url)) else follow(url) },
        )
        // Two different silences. The catalogue has an entry and the author left
        // it blank, or there is no entry at all and the description lives
        // somewhere this file is not linked to.
        state.source == ProjectSource.Catalogue -> plain { Unknown(s.text("modPageBodyEmpty")) }
        else -> plain { Unknown(s.text("modPageBodyUnknown")) }
    }
}

/** A fact the page has no answer for, said plainly instead of left blank. */
@Composable
private fun Unknown(text: String) = NxText(
    text,
    style = NxType.bodySmall,
    color = NxInk.quiet,
)

@Composable
internal fun Header(state: ProjectPageView) {
    val scope = rememberCoroutineScope()
    val s = strings(ProjectPageModule.ID)
    val browse = rememberBrowserOpener()
    val copyText = rememberScopedCommand(SystemKeys.CopyText)
    val project = state.project
    val installed = state.file

    ProjectHeader(
        title = state.title,
        description = state.description,
        iconUrl = project?.iconUrl ?: state.mirror?.iconUrl,
        facts = {
            if (project != null) {
                // Metrics are separate facts and want air between them; the
                // chips are one list and want to read as one.
                HeaderStat(NxIcon.Download, compactCount(project.downloads, s), s.text("modPageStatDownloads"))
                HeaderStat(NxIcon.Favorite, compactCount(project.followers, s), s.text("modPageStatFollowers"))
                // All of them, not the first three. The reference shows the whole
                // set here AND again as a block in the rail; taking three was my
                // own edit, and it silently said a project has three tags.
                if (project.categories.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        project.categories.forEach { name ->
                            NxMetaChip(
                                kitWords().categoryLabel(name),
                                tone = NxMetaChipTone.Surface,
                                onClick = tagSearch(project.projectType, state.packId, ProjectTag.Category(name)),
                            )
                        }
                    }
                }
            } else {
                // Counts belong to a catalogue. A file found on disk has none,
                // and inventing a zero would read as an answer. One the mirror
                // knows says who publishes it instead, or that the mirror does.
                val mirror = state.mirror
                NxMetaChip(
                    if (mirror != null) mirror.publishedOn ?: MIRROR_NAME else s.text("modPageLocalFile"),
                    tone = NxMetaChipTone.Surface,
                )
                installed?.version?.let { NxMetaChip(it, tone = NxMetaChipTone.Surface) }
            }
        },
        actions = {
            // No "open page" button. The reference has none, and for a good
            // reason: on a project page that action is the page you are already
            // standing on. Ours is worth having because the catalogue's copy is
            // somewhere else, but it is not what a reader came here to do, so it
            // goes in the overflow the way every other secondary route does.
            //
            // Whether an install is possible at all is known from the route.
            // WHAT goes in the slot needs the pack read off disk, and until it
            // lands [InstallOffer.None] draws nothing, so this reserves the
            // fact rather than the width: the button still appears a moment in.
            // Reserving the width would mean knowing the label, and the label
            // names the pack.
            if (state.installPossible) {
                Box(contentAlignment = Alignment.Center) { InstallButton(state) }
            }
            val pageUrl = project?.let { "https://modrinth.com/${it.projectType}/${it.slug}" }
            val homepage = installed?.homepageUrl?.takeIf { it.isNotBlank() }
            if (pageUrl != null || homepage != null) {
                NxKebabButton(contentDescription = s.text("contentActionDetails")) { dismiss ->
                    if (pageUrl != null) {
                        browse?.let { open ->
                            NxMenuItem(label = s.text("modPageOpenInCatalogue"), icon = NxIcon.OpenInNew) {
                                open(pageUrl)
                                dismiss()
                            }
                        }
                        copyText?.let { copy ->
                            NxMenuItem(label = s.text("modPageCopyLink"), icon = NxIcon.ContentCopy) {
                                copy(pageUrl)
                                dismiss()
                            }
                        }
                    }
                    // The address comes from the mod's own file, so it goes through the same gate as any third party's link.
                    if (homepage != null && browse != null) {
                        NxMenuItem(label = s.text("modPageHomepage"), icon = NxIcon.Language) {
                            browse(homepage)
                            dismiss()
                        }
                    }
                }
            }
        },
        notes = {
            installed?.version?.let {
                NxText(
                    s.text("modPageInstalledVersion", it),
                    style = NxType.labelSmall,
                    color = NxInk.quiet,
                )
            }
            InstallNotes(state)
        },
    )
}

/** The mirror by its own name, which is a brand and the same in every language. */
private const val MIRROR_NAME = "Hivens"

/**
 * The page's primary action, and nothing where there is none.
 *
 * A page reached without a pack behind it has nowhere to put the mod, so it shows
 * no button at all rather than a disabled one: a greyed-out Install invites a
 * click and then explains, where an absent one says the same thing by saying
 * nothing.
 */
@Composable
private fun InstallButton(state: ProjectPageView) {
    val s = strings(ProjectPageModule.ID)
    val install = rememberScopedCommand(CatalogueKeys.InstallProject)
    val retry = rememberScopedAction(CatalogueKeys.RetryInstall)
    when (val action = state.install) {
        InstallOffer.None -> Unit
        InstallOffer.Choose -> state.project?.let { InstallChooser(InstallSubject(it.id, it.title, it.iconUrl)) }
        is InstallOffer.Present -> NxButton(
            label = s.text("modPageInstalledIn", action.packName),
            onClick = {},
            icon = NxIcon.Check,
            enabled = false,
            style = NxButtonStyle.Secondary,
        )
        is InstallOffer.Install -> NxButton(
            // A failed install says so on the button that failed and offers the
            // same action again, rather than reverting to its first wording as if
            // nothing had happened.
            label = when {
                state.installing -> s.text("modPageInstalling")
                state.installFailed -> s.text("modPageInstallRetry")
                else -> s.text("modPageInstallInto", action.packName)
            },
            // A retry repeats what failed: a row's build when a row asked for one.
            onClick = { if (state.installFailed) retry?.invoke() else install?.invoke(ProjectInstall()) },
            icon = if (state.installFailed) NxIcon.Refresh else NxIcon.Download,
            enabled = !state.installing,
        )
    }
}

/**
 * The page's tabs.
 *
 * Description, versions and the changelog are always there, because every project
 * has all three even when one of them is empty. The gallery is the exception and
 * appears only where there are shots.
 */
@Composable
internal fun Tabs(
    active: ModPageTab,
    onSelect: (ModPageTab) -> Unit,
    modifier: Modifier = Modifier,
    hasGallery: Boolean = false,
) {
    val s = strings(ProjectPageModule.ID)
    // The gallery appears only where there are shots, the way the reference does
    // it. A tab that opens an empty pane is a click that tells a reader nothing
    // its absence would not have told them.
    val tabs = buildList {
        add(ModPageTab.Description to s.text("modPageTabDescription"))
        add(ModPageTab.Versions to s.text("modPageTabVersions"))
        add(ModPageTab.Changelog to s.text("modPageTabChangelog"))
        if (hasGallery) add(ModPageTab.Gallery to s.text("modPageTabGallery"))
    }

    // The row and its travelling mark are the library's now: the pack settings
    // sheet wanted the same tabs, and two copies of one control drift apart.
    NxTabRow(
        tabs = tabs.map { it.second },
        selected = tabs.indexOfFirst { it.first == active }.coerceAtLeast(0),
        onSelect = { onSelect(tabs[it].first) },
        modifier = modifier,
    )
}
