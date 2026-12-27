package dev.hivens.catalogue.pack.page

import dev.hivens.catalogue.kit.tagLabel
import dev.hivens.ui.nx.StandInWords
import dev.hivens.ui.nx.NxStandIn
import dev.hivens.ui.nx.GhostShape
import dev.hivens.system.api.SystemKeys
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.ListedAs
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackPageStatus
import dev.hivens.catalogue.api.PackVisit
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.i18n.api.Strings
import dev.hivens.packs.api.InstallRequest
import dev.hivens.packs.api.InstallStatus
import dev.hivens.packs.api.PackKeys
import dev.hivens.content.kit.ImageGallery
import dev.hivens.content.kit.galleryMedia
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isPlayableVideoUrl
import dev.hivens.pack.ui.kit.installFailureText
import dev.hivens.pack.ui.kit.rememberLinkFollower
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxKebabButton
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.nx.NxMetaChip
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxTabRow
import dev.hivens.markup.compose.MarkdownPage
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status
import dev.hivens.scope.ProvideScoped
import dev.hivens.catalogue.api.packTargetKey
import dev.hivens.pages.api.PageKeys
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.scope.SourceKey
import dev.hivens.catalogue.kit.ProjectHeader
import dev.hivens.catalogue.kit.HeaderStat
import dev.hivens.catalogue.kit.compactCount
import dev.hivens.catalogue.kit.ChangelogList
import dev.hivens.catalogue.kit.BuildsTable
import dev.hivens.catalogue.kit.ProjectTag
import dev.hivens.catalogue.kit.tagSearch
import dev.hivens.catalogue.kit.rememberPageVisit

/**
 * A pack's page in the catalogue, whichever source lists it.
 *
 * Built from the project page's own parts, because a reader moving between a mod
 * and the pack it sits in should not meet two pages: the same header, the same
 * tabs, the same table of builds and the same changelog, and the facts in the
 * right rail's project view, which reads what the catalogue module publishes for
 * the page. A source fills what it has. The catalogue counts downloads and credits a
 * team. The mirror names the runtime, the sign-in and the mods a build holds. What
 * neither says is left out rather than shown empty.
 *
 * The page is the catalogue module's, read through [CatalogueKeys.PackPage]. The
 * install is the packs module's command, and its progress is read back from the
 * packs module's installs, so leaving this screen does not cancel the download and
 * coming back finds it again.
 *
 * A video the page opens plays over the window, where a media module plays one.
 */
@Composable
fun CataloguePackDetailScreen(
    instance: WidgetInstance,
    origin: String,
    packId: String,
    onBack: () -> Unit,
    onInstalled: (instanceId: String) -> Unit,
) {
    val show = rememberScopedCommand(CatalogueKeys.ShowPack)
    val hide = rememberScopedCommand(CatalogueKeys.HidePack)
    val retry = rememberScopedAction(CatalogueKeys.RetryPack)
    val installPack = rememberScopedCommand(PackKeys.InstallPack)
    val dismissInstall = rememberScopedCommand(PackKeys.DismissInstall)
    val loadTags = rememberScopedAction(CatalogueKeys.LoadTags)

    // Back is the top-bar breadcrumb's job, but automation still needs a handle on it.

    // This visit of the page. The catalogue module opens it on the page as it was last
    // read rather than on a spinner.
    val visit = rememberPageVisit(
        key = origin to packId,
        show = show?.let { cmd -> { v: String -> cmd(PackVisit(origin, packId, v)) } },
        hide = hide,
    )
    val page = rememberScopedSource(CatalogueKeys.PackPage).valueOrNull()?.takeIf { it.visit == visit }
    val status = page?.status ?: PackPageStatus.Loading
    val loaded = (status as? PackPageStatus.Loaded)?.details

    // The install is the packs module's and runs on past this screen. Matched on the
    // pack, so a return here finds an install started before the reader left, and by the id the
    // source answers with, since a link opens the page under the pack's short name.
    val installs = rememberScopedSource(PackKeys.Installs).valueOrNull().orEmpty()
    val active = installs.values.firstOrNull { it.origin == origin && it.packId == (loaded?.id ?: packId) }
    val installingVersion = (active?.status as? InstallStatus.Running)?.let { active.versionId }
    val installError = (active?.status as? InstallStatus.Failed)?.let { installFailureText(it.refusedLoader) }

    // Success goes to the installed pack, then forgets the finished install so a later
    // reinstall starts clean.
    LaunchedEffect(active?.key, active?.status) {
        val done = active?.status as? InstallStatus.Succeeded ?: return@LaunchedEffect
        dismissInstall?.invoke(active.key)
        onInstalled(done.packId)
    }

    val install: (PackDetails, ProjectBuild) -> Unit = { details, build ->
        installPack?.invoke(InstallRequest(details.origin, details.id, build.id))
    }

    LaunchedEffect(loadTags != null) { loadTags?.invoke() }
    val tags = rememberScopedSource(CatalogueKeys.Tags).valueOrNull()

    val tabState = rememberSaveable(origin, packId, stateSaver = Saver(save = { it.name }, restore = { PackTab.valueOf(it) })) {
        mutableStateOf(PackTab.Description)
    }
    var tab by tabState
    // Until the page is read, what it was called on a visit before, and the id where there was none.
    val names = rememberScopedSource(CatalogueKeys.Names).valueOrNull().orEmpty()
    val setName = rememberScopedCommand(PageKeys.SetName)
    val name = loaded?.title ?: page?.listed?.title ?: names[packTargetKey(origin, packId)] ?: packId
    LaunchedEffect(setName, name) { setName?.invoke(name) }
    val tabs = remember(loaded) { loaded?.let(::tabsOf) ?: listOf(PackTab.Description) }
    // Until the page is read there is one tab, and the one come back to is kept for when there are more.
    LaunchedEffect(tabs) { if (loaded != null && tab !in tabs) tab = PackTab.Description }
    val pagePart = CataloguePackPage(
        packId = packId,
        listed = page?.listed,
        detail = status,
        tab = tabState,
        tabs = tabs,
        gameVersionTags = tags?.gameVersions.orEmpty(),
        installingVersion = installingVersion,
        installError = installError,
        onInstall = install,
        onRetry = { retry?.invoke() },
    )

    // A container, the way the project page is: the header and the tabs in
    // `header`, the tab's pane in `body`, each slot on the panel it always sat on.
    // The widgets read the page over this page's level, where nothing outside the
    // page can reach it.
    ProvideScoped(CataloguePackPageSource, pagePart) {
        Column(Modifier.fillMaxSize()) {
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
 * What the catalogue pack page's widgets share: the page as read, the tab it
 * shows and the install it offers. Per visit, for the reason the project page's is.
 */
internal class CataloguePackPage(
    val packId: String,
    /** What a search listed the pack as, which the header shows until the page is read. */
    val listed: ListedAs?,
    val detail: PackPageStatus,
    tab: MutableState<PackTab>,
    /** The tabs the pack has something behind. */
    val tabs: List<PackTab>,
    val gameVersionTags: List<GameVersionTag>,
    /** The build being installed, or null. */
    val installingVersion: String?,
    val installError: String?,
    val onInstall: (PackDetails, ProjectBuild) -> Unit,
    /** Reads the pack again after a read that failed. */
    val onRetry: () -> Unit,
) {
    var tab: PackTab by tab

    val details: PackDetails? get() = (detail as? PackPageStatus.Loaded)?.details
}

/**
 * The catalogue pack page the widgets are drawn for, put over the page's own level
 * by the screen. Each of the two pages on screen during a fade carries its own down
 * its own subtree. Anywhere else the key is missing.
 */
internal val CataloguePackPageSource: SourceKey<CataloguePackPage> = SourceKey("catalogue.pack.page", ScopeLevel.Page)

/**
 * A pack page to show the page's widgets on where there is no pack: the palette, and
 * the editor drawing one of them off its page. Display data only, and its install
 * and retry do nothing.
 */
internal fun sampleCataloguePackPage(): CataloguePackPage {
    val build = ProjectBuild(id = "1.0.0", name = "1.0.0", versionNumber = "1.0.0", versionType = "release", gameVersions = emptyList(), loaders = emptyList(), datePublished = "")
    val details = PackDetails(
        origin = "sample",
        id = "sample",
        title = "Sample Pack",
        tagline = "A pack as this page shows one.",
        versions = listOf(build),
        latestVersionId = build.id,
        gameVersions = listOf("1.21.1"),
        loaders = listOf("neoforge"),
        bodyMarkdown = "What a pack says about itself appears here.",
    )
    return CataloguePackPage(
        packId = details.id,
        listed = null,
        detail = PackPageStatus.Loaded(details),
        tab = mutableStateOf(PackTab.Description),
        tabs = listOf(PackTab.Description, PackTab.Versions),
        gameVersionTags = emptyList(),
        installingVersion = null,
        installError = null,
        onInstall = { _, _ -> },
        onRetry = {},
    )
}

/** The page's header: the pack's mark, name, line, counts and tags, and its install. */
@Composable
internal fun CataloguePackPageHeader(page: CataloguePackPage) {
    PackHeader(
        packId = page.packId,
        listed = page.listed,
        details = page.details,
        installingVersion = page.installingVersion,
        installError = page.installError,
        onInstall = page.onInstall,
    )
}

@Composable
internal fun CataloguePackPageTabs(page: CataloguePackPage) {
    val s = strings(CataloguePackPageModule.ID)
    NxTabRow(
        tabs = page.tabs.map { it.label(s) },
        selected = page.tabs.indexOf(page.tab).coerceAtLeast(0),
        onSelect = { page.tab = page.tabs[it] },
        modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
    )
}

/** The tab's pane, or the page's loading and failure where the pack is not read yet. */
@Composable
internal fun CataloguePackPageBody(page: CataloguePackPage, modifier: Modifier = Modifier) {
    val s = strings(CataloguePackPageModule.ID)
    // A tab that is left is disposed of, so what its pane saves waits here: how far it was scrolled, and which video it plays.
    val panes = rememberSaveableStateHolder()
    Box(modifier) {
        when (val st = page.detail) {
            PackPageStatus.Loading -> NxStandIn(GhostShape.Text, Modifier.fillMaxSize())
            is PackPageStatus.Failed -> NxStandIn(
                GhostShape.Text,
                Modifier.fillMaxSize(),
                // The page's own words and never the exception's: what one says is the machine's
                // English with an address in it, and the cause is in the log.
                StandInWords(NxIcon.Warning, s.text("browseDetailErrorTitle"), s.text("browseDetailErrorMessage"), s.text("browseRetry"), page.onRetry),
            )
            is PackPageStatus.Loaded -> panes.SaveableStateProvider("${st.details.origin}/${st.details.id}/${page.tab.name}") {
                PackBody(
                    details = st.details,
                    tab = page.tab,
                    gameVersionTags = page.gameVersionTags,
                    installingVersion = page.installingVersion,
                    onInstall = { v -> page.onInstall(st.details, v) },
                )
            }
        }
    }
}

/** The pack's tabs, and only those it has something behind. */
internal enum class PackTab { Description, Versions, Changelog, Gallery }

private fun PackTab.label(s: Strings): String = when (this) {
    PackTab.Description -> s.text("modPageTabDescription")
    PackTab.Versions -> s.text("modPageTabVersions")
    PackTab.Changelog -> s.text("modPageTabChangelog")
    PackTab.Gallery -> s.text("modPageTabGallery")
}

private fun tabsOf(d: PackDetails): List<PackTab> = buildList {
    add(PackTab.Description)
    if (d.versions.isNotEmpty()) add(PackTab.Versions)
    if (d.versions.any { !it.changelog.isNullOrBlank() }) add(PackTab.Changelog)
    if (d.gallery.isNotEmpty()) add(PackTab.Gallery)
}

@Composable
private fun PackHeader(
    packId: String,
    listed: ListedAs?,
    details: PackDetails?,
    installingVersion: String?,
    installError: String?,
    onInstall: (PackDetails, ProjectBuild) -> Unit,
) {
    val s = strings(CataloguePackPageModule.ID)
    val scope = rememberCoroutineScope()
    val browse = rememberScopedCommand(SystemKeys.OpenUrl)
    val copyText = rememberScopedCommand(SystemKeys.CopyText)
    ProjectHeader(
        title = details?.title ?: listed?.title ?: packId,
        // Mirror summaries sometimes ship a tagline that is the name again.
        description = (details?.tagline ?: listed?.tagline)?.takeIf { it.isNotBlank() && !it.equals(details?.title ?: listed?.title, ignoreCase = true) },
        iconUrl = if (details != null) details.iconUrl else listed?.iconUrl,
        facts = {
            if (details != null) {
                details.downloads?.let { HeaderStat(NxIcon.Download, compactCount(it, s), s.text("modPageStatDownloads")) }
                details.followers?.let { HeaderStat(NxIcon.Favorite, compactCount(it, s), s.text("modPageStatFollowers")) }
                if (details.tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        details.tags.forEach { tag ->
                            NxMetaChip(
                                tagLabel(tag),
                                tone = NxMetaChipTone.Surface,
                                onClick = tagSearch(details.projectType, null, ProjectTag.Category(tag)),
                            )
                        }
                    }
                }
            }
        },
        actions = {
            if (details != null) {
                val latest = details.latest
                // Labelled, as the project page's own button is. A bare glyph in a
                // corner of a picture was the one action on the page and the one a
                // reader had to guess at.
                NxButton(
                    label = if (installingVersion != null) s.text("modPageInstalling") else s.text("browseDetailInstallButton"),
                    onClick = { latest?.let { onInstall(details, it) } },
                    icon = NxIcon.Download,
                    enabled = installingVersion == null && latest != null,
                    turnsInto = listOf(s.text("browseDetailInstallButton"), s.text("modPageInstalling")),
                )
                details.pageUrl?.let { url ->
                    NxKebabButton(contentDescription = s.text("contentActionDetails")) { dismiss ->
                        browse?.let { open ->
                            NxMenuItem(label = s.text("modPageOpenInCatalogue"), icon = NxIcon.OpenInNew) {
                                open(url)
                                dismiss()
                            }
                        }
                        copyText?.let { copy ->
                            NxMenuItem(label = s.text("modPageCopyLink"), icon = NxIcon.ContentCopy) {
                                copy(url)
                                dismiss()
                            }
                        }
                    }
                }
            }
        },
        notes = {
            installError?.let {
                NxText(
                    it,
                    style = NxType.labelSmall,
                    color = NxColor.status(Status.Error),
                    maxLines = 3,
                    modifier = Modifier.widthIn(max = ERROR_MEASURE),
                )
            }
        },
    )
}

private val ERROR_MEASURE = 320.dp

@Composable
private fun PackBody(
    details: PackDetails,
    tab: PackTab,
    gameVersionTags: List<GameVersionTag>,
    installingVersion: String?,
    onInstall: (ProjectBuild) -> Unit,
) {
    val s = strings(CataloguePackPageModule.ID)
    // A body link to a video (direct file or a service page) opens over the window
    // where a media module plays one; a link to a project opens its page here, and
    // the rest go where links go.
    val follow = rememberLinkFollower()
    val showOverWindow = rememberScopedCommand(MediaKeys.ShowVideo)
    when (tab) {
        PackTab.Description -> {
            val body = details.bodyMarkdown
            if (!body.isNullOrBlank()) {
                // The description scrolls itself and composes the blocks on screen, so
                // opening this tab costs a screenful rather than the whole description.
                MarkdownPage(
                    markdown = body,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = FloatingRoom),
                    onLink   = { url -> if (showOverWindow != null && isPlayableVideoUrl(url)) showOverWindow(VideoShow(url)) else follow(url) },
                )
            } else {
                // A source that says nothing about its pack is not a page that
                // failed to load, and must not read like one.
                NxStandIn(GhostShape.Text, Modifier.fillMaxSize(), StandInWords(NxIcon.Description, s.text("browseDetailNoDescription")))
            }
        }
        PackTab.Versions -> BuildsTable(
            builds = details.versions,
            gameVersionTags = gameVersionTags,
            onOpenBuild = null,
            // Any build, not only the newest: a pack is installed whole, so the row
            // is where a reader picks an older one on purpose.
            rowAction = { b ->
                NxIconButton(
                    icon = NxIcon.Download,
                    contentDescription = s.text("modPageInstallShort"),
                    onClick = { onInstall(b) },
                    enabled = installingVersion == null,
                    tint = NxColor.lead(),
                )
            },
            modifier = Modifier.fillMaxSize(),
        )
        PackTab.Changelog -> ChangelogList(details.versions, Modifier.fillMaxSize())
        PackTab.Gallery -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = FloatingRoom)) {
            ImageGallery(
                media = remember(details) { galleryMedia(details.gallery) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
