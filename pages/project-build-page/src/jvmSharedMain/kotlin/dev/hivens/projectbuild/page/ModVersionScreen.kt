package dev.hivens.projectbuild.page

import dev.hivens.ui.nx.StandInWords
import dev.hivens.ui.nx.NxStandIn
import dev.hivens.ui.nx.GhostShape
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.pages.api.PagesKeys
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.ui.nx.NxDivider
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import dev.hivens.i18n.api.strings
import dev.hivens.ui.press.clickable
import dev.hivens.ui.nx.Picture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.catalogue.api.BuildPageView
import dev.hivens.catalogue.api.BuildVisit
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.DependencyKind
import dev.hivens.catalogue.api.InstallOffer
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectInstall
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.api.VersionDependency
import dev.hivens.catalogue.api.gameVersionChips
import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.content.kit.LoaderGlyph
import dev.hivens.ui.nx.ReleaseNotes
import dev.hivens.pack.ui.kit.formatBuildTimestamp
import dev.hivens.content.kit.hasLoaderGlyph
import dev.hivens.content.kit.relativeAge
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxMetaChip
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxTooltip
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.pack.ui.kit.humanSize
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status
import dev.hivens.catalogue.kit.loaderDot
import dev.hivens.catalogue.kit.compactCount
import dev.hivens.catalogue.kit.gameVersionLabel
import dev.hivens.catalogue.kit.kitWords
import dev.hivens.catalogue.kit.ProjectTag
import dev.hivens.catalogue.kit.tagSearch
import dev.hivens.catalogue.kit.InstallNotes
import dev.hivens.catalogue.kit.rememberProjectVisit
import dev.hivens.catalogue.kit.rememberProjectPage

/**
 * One build of a project, on its own page.
 *
 * The versions table answers which builds exist and stops there, because the
 * rest of what a person wants to know about a build -- what it refuses to run
 * beside, what the author wrote about it, which of its three jars the installer
 * takes -- is a paragraph each and cannot be a column.
 *
 * The rail keeps showing the PROJECT while this is open, since this config holds
 * the project's blocks in it as the project's config does, which is why the page
 * shows the project page of its own level beside the build: a build belongs to a
 * project, and a reader who followed a row here has not left it.
 */
@Composable
fun ModVersionScreen(
    target: ProjectTarget,
    versionId: String,
    modifier: Modifier = Modifier,
) {
    val showBuild = rememberScopedCommand(CatalogueKeys.ShowBuild)
    val reload = rememberScopedAction(CatalogueKeys.ReloadProject)

    // The project, for the rail and for where an install would go, and the build.
    val visit = rememberProjectVisit(target)
    val project = rememberProjectPage(target, visit)
    LaunchedEffect(visit, versionId, showBuild != null) { showBuild?.invoke(BuildVisit(versionId, visit)) }
    val build = rememberScopedSource(CatalogueKeys.BuildPage).valueOrNull()?.takeIf { it.visit == visit && it.versionId == versionId }

    ModVersionBody(
        project = project,
        build = build,
        onRetry = { reload?.invoke() },
        modifier = modifier.fillMaxSize().padding(14.dp),
    )
}

/**
 * The page without its wiring, so a render sheet can stand one up from fixtures.
 *
 * The screen above shows the page to the catalogue module and then draws exactly
 * this. Splitting them is what lets the layout be looked at without a catalogue
 * behind it, which is the only way a layout defect gets found before a person
 * finds it.
 */
@Composable
fun ModVersionBody(
    project: ProjectPageView,
    build: BuildPageView?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = strings(ProjectBuildPageModule.ID)
    NxSurface(SurfaceKind.Panel, modifier = modifier) {
        when (buildPageView(project, build)) {
            BuildPageState.Failed -> NxStandIn(
                GhostShape.Text,
                Modifier.fillMaxSize(),
                StandInWords(NxIcon.Warning, s.text("modVersionFailed"), s.text("modPageVersionsFailedBody"), s.text("contentTabRetry"), onRetry),
            )
            BuildPageState.NoEntry -> NxStandIn(GhostShape.Text, Modifier.fillMaxSize(), StandInWords(NxIcon.History, s.text("modPageVersionsNoEntry")))
            BuildPageState.Loading -> NxStandIn(GhostShape.Text, Modifier.fillMaxSize())
            BuildPageState.Ready -> build?.build?.let { v ->
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = FloatingRoom),
                    verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
                ) {
                    BuildHeader(v, project)
                    NxDivider(color = NxColor.wash(NxInk.line, 0.25f))
                    Compatibility(v, project)
                    Dependencies(build.dependencies, project.packId)
                    Changes(v)
                    Files(v)
                }
            }
        }
    }
}

/** What a build's page shows: a retry, that there is nothing to ask about, the wait, or the build. */
internal enum class BuildPageState { Failed, NoEntry, Loading, Ready }

/**
 * Which of the four the page is in. A page whose project has loaded with no
 * catalogue entry has no build to ask for: the file it was opened on has gone since,
 * or the catalogue never knew it. Before this was its own state, the page waited
 * on a spinner for a build nobody would ever ask for.
 */
internal fun buildPageView(project: ProjectPageView, build: BuildPageView?): BuildPageState = when {
    project.failed || build?.failed == true -> BuildPageState.Failed
    !project.loading && project.project == null -> BuildPageState.NoEntry
    project.loading || build == null || build.loading || build.build == null -> BuildPageState.Loading
    else -> BuildPageState.Ready
}

/**
 * The build's name, its channel, and the two numbers that place it in time.
 *
 * The install sits on the right, where the project page keeps it, because a
 * reader who came down to a specific build came to take THAT one.
 */
@Composable
private fun BuildHeader(v: ProjectBuild, project: ProjectPageView) {
    val s = strings(ProjectBuildPageModule.ID)
    val install = rememberScopedCommand(CatalogueKeys.InstallProject)
    val channel = remember(v) { VersionChannel.of(v.versionType, v.versionNumber) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NxText(
                    v.versionNumber.ifBlank { v.name },
                    style = NxType.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = TITLE_SIZE,
                    color = NxInk.main,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(Modifier.size(9.dp).clip(CircleShape).background(channelColor(channel)))
            }
            // The name, the date and the count on one line, separated by dots the
            // way the reference sets them. Three short facts stacked into three
            // lines reads as three sections.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (v.name.isNotBlank() && v.name != v.versionNumber) {
                    Subtle(v.name)
                    Dot()
                }
                // Not every source dates its builds or counts them.
                if (v.datePublished.isNotBlank()) {
                    NxTooltip(text = formatBuildTimestamp(v.datePublished).orEmpty()) {
                        Subtle(relativeAge(v.datePublished))
                    }
                }
                v.downloads?.let { downloads ->
                    if (v.datePublished.isNotBlank()) Dot()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Symbol(NxIcon.Download, contentDescription = null, tint = NxInk.quiet, size = 14.dp)
                        NxTooltip(text = downloads.toString()) { Subtle(compactCount(downloads, s)) }
                    }
                }
            }
        }
        // Names the PACK, not the build. The build is the headline two lines up,
        // and a button repeating it read as "Установить 1.8.14-beta.1+1.21.1-neoforge"
        // beside a title saying exactly that -- while the one thing the button
        // decides, which pack the file lands in, went unsaid.
        //
        // Marked the way the versions table marks the same build: one that does not
        // run on the pack is still offered, since the reader came to take this one,
        // and the line under it says which way they are stepping. What the install
        // came to is said there too, as on the project page.
        val fits = remember(v, project.packMcVersion, project.packLoaders) {
            v.runsOn(project.packMcVersion, project.packLoaders)
        }
        when (val action = project.install) {
            is InstallOffer.Install -> Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NxButton(
                    label = when {
                        project.installing -> s.text("modPageInstalling")
                        project.installFailed -> s.text("modPageInstallRetry")
                        else -> s.text("modPageInstallInto", action.packName)
                    },
                    onClick = { install?.invoke(ProjectInstall(v.id)) },
                    icon = if (project.installFailed) NxIcon.Refresh else NxIcon.Download,
                    enabled = !project.installing,
                )
                if (!fits) {
                    NxText(s.text("versionsIncompatibleHint"), style = NxType.labelSmall, color = NxColor.status(Status.Warning))
                }
                InstallNotes(project)
            }
            is InstallOffer.Present -> Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NxButton(
                    label = s.text("modPageInstalledIn", action.packName),
                    onClick = {},
                    icon = NxIcon.Check,
                    enabled = false,
                    style = NxButtonStyle.Secondary,
                )
                InstallNotes(project)
            }
            else -> Unit
        }
    }
}

@Composable
private fun Compatibility(v: ProjectBuild, project: ProjectPageView) {
    val s = strings(ProjectBuildPageModule.ID)
    val type = project.project?.projectType
    Section(s.text("modRailCompatibility")) {
        Group(s.text("modRailGame")) {
            // Folded against the catalogue's release order, the same as the rail's
            // own block: a build listing eleven minors says `1.21.x` there and must
            // not spell all eleven out here.
            val groups = remember(v, project.gameVersionTags) {
                gameVersionChips(v.gameVersions, project.gameVersionTags)
            }
            Chips {
                groups.forEach {
                    NxMetaChip(kitWords().gameVersionLabel(it), tone = NxMetaChipTone.Surface, onClick = tagSearch(type, project.packId, ProjectTag.GameVersions(it.versions)))
                }
            }
        }
        Group(s.text("modRailPlatforms")) {
            Chips {
                v.loaders.forEach { loader ->
                    NxMetaChip(
                        loaderLabel(loader),
                        tone = NxMetaChipTone.Surface,
                        dot = loaderDot(loader).takeUnless { hasLoaderGlyph(loader) },
                        leading = if (hasLoaderGlyph(loader)) {
                            { LoaderGlyph(loader, tint = NxInk.quiet, size = 12.dp) }
                        } else {
                            null
                        },
                        onClick = tagSearch(type, project.packId, ProjectTag.Loader(loader)),
                    )
                }
            }
        }
    }
}

/**
 * What the author said about other projects, one heading per statement.
 *
 * Embedded entries are left out: the jar already contains them, so there is
 * nothing for a reader to do about one and listing it invites them to go and
 * install what they already have.
 */
@Composable
private fun Dependencies(dependencies: List<VersionDependency>, packId: String?) {
    val s = strings(ProjectBuildPageModule.ID)
    val groups = listOf(
        DependencyKind.Required to s.text("modVersionRequires"),
        DependencyKind.Optional to s.text("modVersionOptional"),
        DependencyKind.Incompatible to s.text("modVersionIncompatible"),
    )
    val show = rememberScopedCommand(PagesKeys.Show)
    groups.forEach { (kind, title) ->
        val rows = dependencies.filter { it.kind == kind }
        if (rows.isEmpty()) return@forEach
        Section(title) {
            Column(verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
                rows.forEach { dep ->
                    // A dependency the source knows is a page of its own, so the
                    // row is the way to it. One that it does not know is a name and
                    // stays a name: a row that looks clickable and is not is worse
                    // than one that never offered.
                    val open = show?.let { go -> dep.project?.let { { go(ProjectPage.show(ProjectTarget.Catalogue(it, packId))) } } }
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .then(
                                if (open == null) Modifier
                                else Modifier.clickable { open() },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DependencyMark(dep, kind)
                        NxText(
                            dep.title.ifBlank { s.text("modRailUnknownValue") },
                            style = NxType.bodyMedium,
                            fontSize = ROW_TEXT,
                            color = NxInk.main,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        dep.versionNumber?.let {
                            NxTooltip(text = s.text("modVersionPinnedBuild")) {
                                NxMetaChip(it, tone = NxMetaChipTone.Surface)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The mod's own art where the catalogue has it, its initials where it does not,
 * and a warning where the author said the two do not go together.
 *
 * The incompatible list is the one place a glyph beats a mark: the row is a
 * warning about a project rather than a way to it, and the project's own logo
 * would read as a recommendation.
 */
@Composable
private fun DependencyMark(dep: VersionDependency, kind: DependencyKind) {
    if (kind == DependencyKind.Incompatible) {
        Symbol(NxIcon.Warning, contentDescription = null, tint = NxColor.status(Status.Error), size = 16.dp)
        return
    }
    // The kit's mark, which knows the difference between a project with no picture and one
    // whose picture did not arrive: the first gets the letters, the second the bare plane.
    Picture(dep.iconUrl, dep.title, Modifier.size(20.dp).clip(NxShapes.mark))
}

@Composable
private fun Changes(v: ProjectBuild) {
    val s = strings(ProjectBuildPageModule.ID)
    Section(s.text("modPageTabChangelog")) {
        val notes = v.changelog?.takeIf { it.isNotBlank() }
        if (notes == null) {
            NxText(
                s.text("versionPickerNoChangelog"),
                style = NxType.bodySmall,
                fontSize = ROW_SUBTLE,
                color = NxInk.quiet,
            )
        } else {
            ReleaseNotes(notes, Modifier.fillMaxWidth())
        }
    }
}

/**
 * Every file the build ships, with the one the installer takes marked.
 *
 * A build with three jars -- the mod, its sources, a deobfuscated copy -- is
 * ordinary, and which of them is the one that gets installed is not derivable
 * from the names.
 */
@Composable
private fun Files(v: ProjectBuild) {
    val s = strings(ProjectBuildPageModule.ID)
    Section(s.text("modVersionFiles")) {
        Column(verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
            v.files.forEach { file ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (file.primary) {
                        NxTooltip(text = s.text("modVersionPrimaryFile")) {
                            Symbol(NxIcon.Star, contentDescription = null, tint = NxColor.status(Status.Warning), size = 16.dp)
                        }
                    } else {
                        Symbol(
                            NxIcon.FilePresent,
                            contentDescription = null,
                            tint = NxInk.quiet,
                            size = 16.dp,
                        )
                    }
                    NxText(
                        file.filename,
                        style = NxType.bodyMedium,
                        fontSize = ROW_TEXT,
                        color = NxInk.main,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Subtle(humanSize(file.size, s))
                }
            }
        }
    }
}

// ── Shared furniture, measured against the rail's blocks so the page reads as one ──

private val TITLE_SIZE = 24.sp
private val BLOCK_TITLE = 18.sp
private val GROUP_LABEL = 16.sp

/**
 * The measure the reference sets its body at, and the one under it.
 *
 * Sixteen, not the app's default fourteen. This page is a column of short facts
 * under an 18 heading, and at fourteen the whole of it read as a footnote to its
 * own title -- the same error the rail made before its labels were measured off
 * the reference rather than taken from the type scale.
 */
private val ROW_TEXT = 16.sp
private val ROW_SUBTLE = 14.sp
private val SECTION_GAP = 16.dp
private val GROUP_GAP = 8.dp

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
        NxText(
            title,
            style = NxType.titleMedium,
            fontSize = BLOCK_TITLE,
            color = NxInk.main,
            fontWeight = FontWeight.SemiBold,
        )
        content()
    }
}

@Composable
private fun Group(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(GROUP_GAP)) {
        NxText(
            label,
            style = NxType.bodyMedium,
            fontSize = GROUP_LABEL,
            color = NxInk.main,
            fontWeight = FontWeight.Normal,
        )
        content()
    }
}

@Composable
private fun Chips(content: @Composable () -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
) { content() }

@Composable
private fun Subtle(text: String) = NxText(
    text,
    style = NxType.bodySmall,
    fontSize = ROW_SUBTLE,
    color = NxInk.quiet,
    maxLines = 1,
)

/** The separator between two short facts on one line, as the reference sets it. */
@Composable
private fun Dot() = Box(
    Modifier.size(4.dp).clip(CircleShape).background(NxInk.line),
)

@Composable
private fun channelColor(channel: VersionChannel) = when (channel) {
    VersionChannel.Release -> NxColor.status(Status.Success)
    VersionChannel.Beta -> NxColor.status(Status.Warning)
    VersionChannel.Alpha -> NxColor.status(Status.Error)
}
