package dev.hivens.catalogue.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.hivens.catalogue.api.CandidateState
import dev.hivens.catalogue.api.CandidateVerdict
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.InstallCandidate
import dev.hivens.catalogue.api.InstallChoiceView
import dev.hivens.catalogue.api.InstallSubject
import dev.hivens.catalogue.api.NewPackRequest
import dev.hivens.catalogue.api.NewPackState
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.i18n.api.Strings
import dev.hivens.pack.page.api.PackPage
import dev.hivens.packs.api.PackKeys
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pack.ui.kit.installFailureText
import dev.hivens.pack.ui.kit.rememberLoadersOf
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxChoiceChip
import dev.hivens.ui.nx.NxChoiceFooterItem
import dev.hivens.ui.nx.NxDialog
import dev.hivens.ui.nx.NxDivider
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxSelect
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import androidx.compose.ui.draw.alpha
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.nx.NxTooltip
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/**
 * Where a catalogue project goes, asked when an install has no pack behind it.
 *
 * A dialog and not a menu, after the catalogue's own app: the choice is between
 * every pack the player has, each with its own answer, and a pack that does not
 * exist yet. A dropdown hung off a card holds neither. The project stays named at
 * the top, so the reader knows what they are placing while they look for where.
 *
 * The choice is the window's install that asks where, see [CatalogueKeys.InstallChoice]:
 * opened when the dialog comes up and closed when it goes. Every install runs on the
 * app's scope, so closing the dialog, or leaving the screen, leaves an install that has
 * started to finish.
 */
@Composable
fun InstallDialog(subject: InstallSubject, onDismiss: () -> Unit) {
    val s = strings(CatalogueKitModule.ID)
    val model = rememberInstallDialogModel(subject)
    var tab by remember { mutableStateOf(InstallTab.Existing) }


    // Read inside the dialog's own slot rather than captured by it, so an answer redraws the
    // layer the slot is composed on. Captured, the answer arrived here and the layer went on
    // drawing the model the dialog opened with, which is a list of packs that reads forever and
    // a reader with no way out of it. The same shape stuck the reattach confirmation once
    // before, where it was worked around the same way and the cause was never found.
    val latest = rememberUpdatedState(model)

    NxDialog(
        onDismissRequest = onDismiss,
        defaultWidth     = false,
        scrim            = NxColor.page.copy(alpha = 0.72f),
        enter            = Motion.emphasis.enter,
        paneTitle        = s.text("installDialogTitle"),
    ) {
        val current = latest.value
        val tabs = if (current.newPackChoices.loaders.isNotEmpty()) InstallTab.entries else listOf(InstallTab.Existing)
        NxSurface(
            kind = SurfaceKind.Dialog,
            shape = NxShapes.sheet,
            modifier = Modifier.widthIn(max = DIALOG_WIDTH).fillMaxWidth(0.92f),
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NxText(
                        s.text("installDialogTitle"),
                        style = NxType.titleLarge,
                        color = NxInk.main,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    NxIconButton(icon = NxIcon.Close, contentDescription = s.text("installDialogClose"), onClick = onDismiss)
                }
                SubjectBlock(subject)
                if (tabs.size > 1) {
                    Row(
                        Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tabs.forEach { t -> NxChoiceChip(label = t.label(s), selected = tab == t) { tab = t } }
                    }
                } else {
                    Spacer(Modifier.height(14.dp))
                }
                NxDivider(color = NxInk.line)
                val fade = Motion.fade
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fade.enter togetherWith fade.exit },
                    modifier = Modifier.fillMaxWidth().height(BODY_HEIGHT).background(NxColor.wash(NxInk.quiet, 0.04f)),
                    label = "installTab",
                ) { t ->
                    when (t) {
                        InstallTab.Existing -> ExistingPacks(current)
                        InstallTab.New -> NewPack(current)
                    }
                }
                NxDivider(color = NxInk.line)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Symbol(NxIcon.Inventory2, contentDescription = null, tint = NxInk.quiet, size = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    NxText(
                        current.candidates?.let { list -> s.text("installDialogFitCount", list.count { it.verdict == CandidateVerdict.Fits }) }.orEmpty(),
                        style = NxType.bodyMedium,
                        color = NxInk.quiet,
                        modifier = Modifier.weight(1f),
                    )
                    NxButton(label = s.text("installDialogClose"), onClick = onDismiss, style = NxButtonStyle.Secondary, icon = NxIcon.Close, compact = true)
                }
            }
        }
    }
}

private enum class InstallTab { Existing, New }

private fun InstallTab.label(s: Strings): String = when (this) {
    InstallTab.Existing -> s.text("installDialogExisting")
    InstallTab.New -> s.text("installDialogNew")
}

private val DIALOG_WIDTH = 560.dp
private val BODY_HEIGHT = 400.dp

@Composable
private fun SubjectBlock(subject: InstallSubject) {
    val s = strings(CatalogueKitModule.ID)
    Row(
        Modifier.padding(horizontal = 24.dp).padding(top = 12.dp).fillMaxWidth()
            .clip(NxShapes.card)
            .background(NxColor.wash(NxInk.quiet, 0.08f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Picture(subject.iconUrl, subject.title, Modifier.size(56.dp).clip(NxShapes.mark))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NxText(subject.title, style = NxType.titleMedium, color = NxInk.main, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subject.author.isNotBlank()) {
                NxText(s.text("browseByAuthor", subject.author), style = NxType.bodySmall, color = NxInk.quiet, maxLines = 1)
            }
        }
    }
}

// ── The model ───────────────────────────────────────────────────────────────

private class InstallDialogModel(
    val candidates: List<InstallCandidate>?,
    val failed: Boolean,
    /** The source the project was found in cannot install it yet. */
    val unsupported: Boolean,
    val newPackChoices: NewPackChoices,
    val rows: Map<String, CandidateState>,
    val newPack: NewPackState,
    val install: (InstallCandidate) -> Unit,
    val retry: () -> Unit,
    val createAndInstall: (name: String, mc: String, loader: String?) -> Unit,
    val openPack: (String) -> Unit,
)

/**
 * The window's choice for [subject], opened as the dialog comes up and closed as it
 * goes. Until the choice for this subject is in, the dialog reads as still reading.
 */
@Composable
private fun rememberInstallDialogModel(subject: InstallSubject): InstallDialogModel {
    val choose = rememberScopedCommand(CatalogueKeys.ChooseInstall)
    val dismiss = rememberScopedAction(CatalogueKeys.DismissInstall)
    val into = rememberScopedCommand(CatalogueKeys.InstallInto)
    val newPack = rememberScopedCommand(CatalogueKeys.InstallNewPack)
    val retry = rememberScopedAction(CatalogueKeys.RetryChoice)
    // Resolved here, where the dialog is asked for, rather than on the layer it is drawn on.
    val show = rememberScopedCommand(PagesKeys.Show)
    val choice: InstallChoiceView? = rememberScopedSource(CatalogueKeys.InstallChoice).valueOrNull()?.takeIf { it.subject == subject }

    LaunchedEffect(subject, choose != null) { choose?.invoke(subject) }
    DisposableEffect(subject) { onDispose { dismiss?.invoke() } }

    val listing = choice?.listing.orEmpty()
    val loadersOf = rememberLoadersOf()
    return InstallDialogModel(
        candidates = choice?.candidates,
        failed = choice?.failed == true,
        unsupported = choice?.unsupported == true,
        newPackChoices = remember(listing, loadersOf) { NewPackChoices(listing, loadersOf) },
        rows = choice?.rows.orEmpty(),
        newPack = choice?.newPack ?: NewPackState.Idle,
        install = { candidate -> into?.invoke(candidate.packId) },
        // The choice itself may never have come in, and then there is no read to repeat.
        retry = { if (choice == null) choose?.invoke(subject) else retry?.invoke() },
        createAndInstall = { name, mc, loader -> newPack?.invoke(NewPackRequest(name, mc, loader)) },
        openPack = { id -> show?.invoke(PackPage.show(id)) },
    )
}

/**
 * What a pack made for a project can be, out of the [listing] of its builds and the loaders the modules bring for each
 * Minecraft version, [loadersOf].
 */
internal class NewPackChoices(private val listing: List<ProjectBuild>, private val loadersOf: (mcVersion: String) -> List<LoaderChoice>) {
    /**
     * The loaders such a pack could run. Null stands for a pack with no loader, which is where a resource pack goes. One
     * that wants its build named is left out, since the dialog has no field for it. Empty where no pack the launcher can
     * make would take the project, which keeps the new-pack tab off: a shader needs a shader loader the new pack would
     * not have.
     */
    val loaders: List<LoaderChoice?> = buildList {
        val published = listing.flatMapTo(HashSet()) { it.loaders }
        if (NO_LOADER in published) add(null)
        val brought = listing.flatMapTo(LinkedHashSet()) { it.gameVersions }.flatMap(loadersOf)
        addAll(brought.distinctBy { it.loader }.filter { it.loader in published && !it.needsVersion })
    }

    /** What the dialog opens on: the loader the newest build is for, or none where only a pack without one takes the project. */
    val first: String? = listing.firstNotNullOfOrNull { build -> loaders.firstOrNull { it != null && it.loader in build.loaders } }?.loader

    /** Game versions the project has builds for under [loader] and the loader has too, newest first, releases unless [all]. */
    fun versions(loader: String?, all: Boolean): List<String> = listing.asSequence()
        .filter { (loader ?: NO_LOADER) in it.loaders }
        .flatMap { it.gameVersions.asSequence() }
        .distinct()
        .filter { all || RELEASE.matches(it) }
        .filter { version -> loader == null || loadersOf(version).any { it.loader == loader } }
        .sortedWith { a, b -> compareVersions(b, a) }
        .toList()

    private companion object {
        /** What the catalogue calls a build that wants no loader. */
        const val NO_LOADER = "minecraft"
        val RELEASE = Regex("""^\d+\.\d+(\.\d+)?$""")
    }
}

private fun compareVersions(a: String, b: String): Int {
    val x = a.split('.', '-').map { it.toIntOrNull() ?: -1 }
    val y = b.split('.', '-').map { it.toIntOrNull() ?: -1 }
    for (i in 0 until maxOf(x.size, y.size)) {
        val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
        if (c != 0) return c
    }
    return a.compareTo(b)
}

// ── Existing packs ──────────────────────────────────────────────────────────

@Composable
private fun ExistingPacks(model: InstallDialogModel) {
    val s = strings(CatalogueKitModule.ID)
    var query by remember { mutableStateOf("") }
    var hideUnfit by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(top = 14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NxField(value = query, onValueChange = { query = it }, placeholder = s.text("installDialogSearch"), modifier = Modifier.weight(1f))
            NxTooltip(text = if (hideUnfit) s.text("installDialogShowUnfit") else s.text("installDialogHideUnfit")) {
                NxIconButton(
                    icon = if (hideUnfit) NxIcon.VisibilityOff else NxIcon.Visibility,
                    contentDescription = if (hideUnfit) s.text("installDialogShowUnfit") else s.text("installDialogHideUnfit"),
                    onClick = { hideUnfit = !hideUnfit },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        val list = model.candidates
        when {
            list == null -> StillReading(model.retry)
            model.unsupported -> Note(s.text("installSourceCannotInstall"))
            model.failed -> Note(s.text("installPickerFailed"), retry = model.retry)
            else -> {
                val shown = list
                    .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
                    .filter { !hideUnfit || it.verdict == CandidateVerdict.Fits || model.rows[it.packId] != null }
                if (shown.isEmpty()) {
                    Note(if (list.isEmpty()) s.text("installPickerNoPacks") else s.text("contentEmpty"))
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
                        items(shown, key = { it.packId }) { candidate ->
                            CandidateRow(
                                candidate = candidate,
                                state = model.rows[candidate.packId],
                                onInstall = { model.install(candidate) },
                                onOpen = { model.openPack(candidate.packId) },
                                modifier = Modifier.animateItem(fadeInSpec = Motion.fade, placementSpec = Motion.reveal.of<IntOffset>(), fadeOutSpec = Motion.fade),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The wait for the packs. The read goes on past [LONG_READ] and its answer still draws, but from then on the person has a
 * way to start it over.
 */
@Composable
private fun StillReading(retry: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var late by remember(attempt) { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        delay(LONG_READ)
        late = true
    }
    if (late) {
        Note(
            strings(CatalogueKitModule.ID).text("installPickerSlow"),
            retry = {
                attempt++
                retry()
            },
        )
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            NxSpinner(color = NxColor.lead(), strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        }
    }
}

/** How long the packs are read before the dialog offers to read them again. */
private val LONG_READ = 15.seconds

@Composable
private fun CandidateRow(
    candidate: InstallCandidate,
    /** What came of an install into it, null where none was started. */
    state: CandidateState?,
    onInstall: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = strings(CatalogueKitModule.ID)
    val verdict = candidate.verdict
    val fits = verdict == CandidateVerdict.Fits
    val present = verdict == CandidateVerdict.Present || state is CandidateState.Done
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val wash by animateColorAsState(
        if (hovered && fits && !present) NxColor.wash(NxInk.quiet, 0.08f) else Color.Transparent,
        animationSpec = Motion.tap.of(),
        label = "candidateHover",
    )
    val dim = !fits && !present
    Row(
        modifier.fillMaxWidth().hoverable(interaction).background(wash).padding(horizontal = 24.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PackMark(candidate.packId, candidate.name, 32.dp, dimmed = dim)
            Column(Modifier.weight(1f)) {
                NxText(
                    candidate.name,
                    style = NxType.bodyMedium,
                    color = if (dim) NxInk.quiet else NxInk.main,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val missing = (state as? CandidateState.Done)?.missing?.takeIf { it > 0 }
                val note = (state as? CandidateState.Failed)?.problem?.label(s)
                    ?: missing?.let { s.text("modPageInstallMissing", it) }
                    ?: unfitReason(verdict, s)
                NxText(
                    note ?: runtimeLabel(candidate.mcVersion, candidate.loader),
                    style = NxType.labelMedium,
                    color = when {
                        state is CandidateState.Failed -> NxColor.status(state.problem.tone)
                        missing != null -> NxColor.status(Status.Error)
                        else -> NxInk.quiet
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val tap = Motion.tap
        // One control whose phase moves, so the change animates where the eye already is.
        val phase = when {
            present -> CardPhase.Installed
            state == CandidateState.Working -> CardPhase.Working
            state is CandidateState.Failed -> state.problem.phase
            fits -> CardPhase.Offered
            else -> null
        }
        if (phase != null) {
            CardInstall(phase, onInstall)
        } else {
            Symbol(NxIcon.Block, contentDescription = null, tint = NxInk.off, size = 18.dp)
        }
    }
}

private fun unfitReason(verdict: CandidateVerdict, s: Strings): String? = when (verdict) {
    CandidateVerdict.NoBuild -> s.text("installTargetNoBuild")
    CandidateVerdict.NotTaken -> s.text("installTargetNotTaken")
    CandidateVerdict.Unknown -> s.text("installTargetUnknown")
    CandidateVerdict.Fits, CandidateVerdict.Present -> null
}

@Composable
private fun Note(text: String, retry: (() -> Unit)? = null) {
    val s = strings(CatalogueKitModule.ID)
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        NxText(text, style = NxType.bodyMedium, color = NxInk.quiet)
        retry?.let { NxButton(label = s.text("browseRetry"), onClick = it, style = NxButtonStyle.Secondary, icon = NxIcon.Refresh, compact = true) }
    }
}

// ── A new pack ──────────────────────────────────────────────────────────────

/** The loader in the words of the module that brings it. */
@Composable
private fun LoaderChoice?.name(): String = this?.let { strings(it.brought).text(it.label) } ?: "Vanilla"

@Composable
private fun NewPack(model: InstallDialogModel) {
    val s = strings(CatalogueKitModule.ID)
    val choices = model.newPackChoices
    var loader by remember(choices) { mutableStateOf(choices.first) }
    var showAll by remember { mutableStateOf(false) }
    val versions = remember(choices, loader, showAll) { choices.versions(loader, showAll) }
    // The pick survives the list changing under it: showing snapshots used to throw
    // away a chosen 1.20.1 for the newest snapshot, with the list still open.
    var mc by remember(loader) { mutableStateOf(versions.firstOrNull().orEmpty()) }
    LaunchedEffect(versions) { if (mc !in versions) mc = versions.firstOrNull().orEmpty() }
    var name by remember { mutableStateOf("") }
    val defaultName = listOf(choices.loaders.firstOrNull { it?.loader == loader }.name(), mc).filter { it.isNotBlank() }.joinToString(" ")

    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (val state = model.newPack) {
            NewPackState.Idle, is NewPackState.Failed -> {
                Label(s.text("createPackName"))
                NxField(value = name, onValueChange = { name = it }, placeholder = defaultName, modifier = Modifier.fillMaxWidth())
                Label(s.text("createPackLoader"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    choices.loaders.forEach { l -> NxChoiceChip(label = l.name(), selected = l?.loader == loader) { loader = l?.loader } }
                }
                Label(s.text("createPackMc"))
                NxSelect(
                    options     = versions,
                    selected    = mc.takeIf { it.isNotBlank() },
                    onSelect    = { mc = it },
                    label       = { it },
                    placeholder = "—",
                    maxHeight   = 240.dp,
                    modifier    = Modifier.fillMaxWidth(),
                    footer      = {
                        NxChoiceFooterItem(
                            label = if (showAll) s.text("createPackHideSnapshots") else s.text("createPackShowSnapshots"),
                            icon  = if (showAll) NxIcon.VisibilityOff else NxIcon.Visibility,
                        ) { showAll = !showAll }
                    },
                )
                Spacer(Modifier.weight(1f))
                if (state is NewPackState.Failed) {
                    NxText(
                        installFailureText(state.refusedLoader),
                        style = NxType.labelMedium,
                        color = NxColor.status(Status.Error),
                        maxLines = 2,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    NxButton(
                        label = s.text("installDialogCreate"),
                        onClick = { model.createAndInstall(name.trim().ifBlank { defaultName }, mc, loader) },
                        icon = NxIcon.Download,
                        enabled = mc.isNotBlank(),
                        compact = true,
                    )
                }
            }
            is NewPackState.Creating, NewPackState.Installing -> CreatingNote(state)
            is NewPackState.Done -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                Symbol(NxIcon.CheckCircle, contentDescription = null, tint = NxColor.lead(), size = 40.dp)
                NxText(s.text("installDialogDone", state.packName), style = NxType.titleMedium, color = NxInk.main, fontWeight = FontWeight.SemiBold)
                if (state.missing > 0) {
                    NxText(s.text("modPageInstallMissing", state.missing), style = NxType.labelMedium, color = NxColor.status(Status.Error))
                }
                NxButton(label = s.text("installDialogOpenPack"), onClick = { model.openPack(state.packId) }, style = NxButtonStyle.Secondary, compact = true)
            }
        }
    }
}

@Composable
private fun CreatingNote(state: NewPackState) {
    val s = strings(CatalogueKitModule.ID)
    val creating = state as? NewPackState.Creating
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        NxSpinner(color = NxColor.lead(), strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        NxText(
            if (state is NewPackState.Creating) s.text("installDialogCreating") else s.text("modPageInstalling"),
            style = NxType.titleSmall,
            color = NxInk.main,
        )
        creating?.takeIf { it.total > 0 }?.let {
            NxText("${it.done} / ${it.total}", style = NxType.labelMedium, color = NxInk.quiet)
        }
    }
}

@Composable
private fun Label(text: String) {
    NxText(text, style = NxType.labelLarge, color = NxInk.main, fontWeight = FontWeight.SemiBold)
}

/**
 * A pack's own mark, its icon or its initials over its hue. The icon is the library's,
 * read through the packs module, and a pack it does not list draws its initials.
 */
@Composable
fun PackMark(packId: String, name: String, size: Dp, dimmed: Boolean = false) {
    val pack = rememberScopedSource(PackKeys.Library).valueOrNull()?.firstOrNull { it.id == packId }
    val alpha = if (dimmed) 0.5f else 1f
    Picture(pack?.iconUrl, name, Modifier.size(size).clip(NxShapes.mark).alpha(alpha))
}

/**
 * The install for a project page with no pack behind it: the same button a card
 * carries, and the same dialog behind it.
 */
@Composable
fun InstallChooser(subject: InstallSubject) {
    val s = strings(CatalogueKitModule.ID)
    var open by remember { mutableStateOf(false) }
    NxButton(label = s.text("modPageInstallChoose"), onClick = { open = true }, icon = NxIcon.Download)
    if (open) InstallDialog(subject) { open = false }
}
