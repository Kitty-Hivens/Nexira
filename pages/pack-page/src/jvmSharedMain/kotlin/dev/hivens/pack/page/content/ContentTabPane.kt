package dev.hivens.pack.page.content

import dev.hivens.packs.api.EntryProblem
import dev.hivens.ui.nx.StandInWords
import dev.hivens.ui.nx.NxStandIn
import dev.hivens.ui.nx.GhostShape
import dev.hivens.pack.content.ContentKind
import dev.hivens.pack.content.ContentRef
import dev.hivens.pack.page.PackPageModule
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.InitialsAvatar
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.nx.pictureGround
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.ui.press.clickable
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.snapshotFlow
import dev.hivens.ui.theme.Motion
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import dev.hivens.ui.nx.NxBasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.packs.api.PackInstance
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.pack.scan.DependencyIssue
import dev.hivens.pack.scan.InstalledContent
import dev.hivens.pack.scan.InstanceContentScanner
import dev.hivens.launcher.instance.InstanceContentUpdater
import dev.hivens.launcher.instance.ModUpdate
import dev.hivens.activity.api.ActivityKeys
import dev.hivens.activity.api.Selection
import dev.hivens.activity.api.SelectionRequest
import dev.hivens.scope.PublishCommand
import dev.hivens.scope.PublishSource
import dev.hivens.pack.page.content.dragSelect
import dev.hivens.activity.api.SelectionAction
import dev.hivens.activity.api.SelectionActionKind
import dev.hivens.activity.api.SelectionItem
import dev.hivens.ui.nx.ConfirmDialog
import dev.hivens.ui.nx.DestructiveConfirmDialog
import dev.hivens.pack.ui.kit.rememberRunningPackGuard
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.NxAnchoredCard
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxChoiceChip
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxMetaChip
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxKebabButton
import dev.hivens.ui.nx.NxContextMenu
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.nx.NxPanelGroup
import dev.hivens.ui.nx.NxPopoverPanel
import dev.hivens.ui.nx.NxSteadyText
import dev.hivens.ui.nx.NxSwitch
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxVerticalScrollbar
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.theme.familyForText
import dev.hivens.pack.ui.kit.rememberLinkFollower
import dev.hivens.pack.page.picker.pickerIntentFor
import dev.hivens.pack.page.picker.pickerVersionsOf
import dev.hivens.pack.page.picker.VersionPickerWindow
import dev.hivens.filepicker.api.FilePickerKeys
import dev.hivens.scope.rememberScopedCommand
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status

/**
 * Library PackDetail Content tab. Reads what is ACTUALLY installed under the
 * instance (its `mods/`, `resourcepacks/`, `shaderpacks/` folders) via
 * [InstanceContentScanner] -- origin-agnostic, so it works for mirror, Modrinth
 * and from-scratch packs alike. Display is always on; managing (toggle / delete)
 * is unlocked once the instance is detached from its pack ([PackOrigin.Local]),
 * matching "detach, then make it your own". Detaching itself lives in the pack's
 * Data settings, not here: it costs the instance its update source, so it must not
 * sit one click away on a browsing surface.
 *
 * The scan, the pack manifest, the caches and every mutation live in
 * [ContentTabState]; this renders that state and forwards intents.
 */
@Composable
internal fun ContentTabPane(
    instance: PackInstance,
    state: ContentTabState,
    /**
     * Opens the project page. A page and not a dialog, because its metadata
     * blocks live in the shell's right rail and a dialog has no rail beside it.
     */
    onOpenProject: (ProjectTarget) -> Unit,
    /** Opens the launcher's browse aimed at this pack, on the kind the tab shows, null where it shows every kind. */
    onFindProjects: (ProjectKind?) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the pack's settings where detaching lives, offered from a locked row's menu. */
    onOpenPackSettings: () -> Unit = {},
) {
    val s = strings(PackPageModule.ID)
    // Replacing files the running game has open is the pack update's risk too, and
    // asked about the same way: on Windows the old jar cannot be removed and the
    // next start finds two builds of one mod.
    val runningGuard = rememberRunningPackGuard(instance.id)
    val scope = rememberCoroutineScope()
    val pick = rememberScopedCommand(FilePickerKeys.Pick)

    LaunchedEffect(state) { state.load() }
    // Separate from load(): this one runs for as long as the tab is on screen,
    // picking up anything added to the folders from outside the launcher.
    LaunchedEffect(state) { state.watchContentFolders() }
    // A batch of updates belongs to the app, not to this tab, so the tab
    // subscribes to it rather than owning it: come back mid-run and the line is
    // where the run actually is.
    LaunchedEffect(state) { state.watchUpdateRun() }
    // Asked once, when the scan first lands. Detecting this up front is what
    // lets the toolbar offer the update instead of making someone click
    // something to find out whether there is anything to click.
    LaunchedEffect(state, state.items) {
        if (state.items != null && !state.checked && !state.checkingUpdates) state.checkUpdates()
    }

    // Shown and acted on by the window's activity surface, for as long as this tab is
    // on screen: a bar left behind would offer to delete rows nobody can see.
    val picked = state.picked
    val blocked = if (state.lockedCount > 0) s.text("selectionBlockedByPack", state.lockedCount) else null
    val selection = if (picked.isEmpty()) null else Selection(
        items = picked.map { SelectionItem(it.selectionKey(), state.nameOf(it), state.iconFor(it)?.model()) },
        // A resource or shader pack is selected in the game, so there is nothing to switch among those alone.
        actions = SelectionActionKind.entries
            .filter { it == SelectionActionKind.Delete || blocked != null || picked.any { row -> state.rulesFor(row).showToggle } }
            .map { SelectionAction(it, blocked) },
    )
    PublishSource(ActivityKeys.Selection, selection)
    PublishCommand(ActivityKeys.ActOnSelection) { request ->
        when (request) {
            SelectionRequest.Clear -> state.clearSelection()
            is SelectionRequest.Run -> if (state.lockedCount == 0) when (request.kind) {
                SelectionActionKind.Enable -> state.setEnabledForSelection(state.picked, true)
                SelectionActionKind.Disable -> state.setEnabledForSelection(state.picked, false)
                SelectionActionKind.Delete -> state.requestBulkDelete()
            }
        }
    }

    Column(
        modifier            = modifier.fillMaxSize().padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Toolbar(
            query          = state.query,
            onQuery        = { state.query = it },
            filter         = state.filter,
            onFilter       = { state.filter = it },
            filters        = state.filters,
            onFilters      = { state.filters = it },
            offersOptional = state.hasOptional,
            offersOwner    = state.hasPackContent,
            shownCount     = state.visible.size,
            scannedCount   = state.scannedCount,
            // Adding mods is gated behind detach; resource / shader packs can be added
            // any time (switch to their filter to target that folder).
            canAdd         = state.canAddContent ||
                state.filter.kind == ContentKind.ResourcePack ||
                state.filter.kind == ContentKind.ShaderPack,
            // A pack held to its build refuses the player's mods and still takes their resource
            // packs and shaders, so the browse aimed at it never opens on mods.
            canFindProjects = state.canAddContent || state.keepsMods,
            onAddFiles     = { state.addFiles(pick, s.text("contentAddFiles")) },
            onFindProjects = { onFindProjects(state.filter.kind?.toProjectKind()) },
            // Updating is offered wherever replacing a file is: on a tracked pack
            // the pack decides what its mods are, and a swap behind its back is
            // undone by the next sync.
            updateCount    = state.liveUpdates.size,
            offersUpdates  = state.updatable.isNotEmpty(),
            checkFailed    = state.checkFailed,
            run            = state.updateRun,
            onUpdateAll    = state::requestUpdateAll,
            onCheck        = { scope.launch { state.checkUpdates(force = true) } },
        )

        // The outcome of a batch is NOT drawn here. It goes to the activity pill,
        // which is where the launcher accounts for work it is doing -- a band
        // across the list would push the content down to report on itself, and
        // the batch outlives this tab anyway.

        val visible = state.visible
        when {
            state.items == null -> NxStandIn(GhostShape.Row, Modifier.fillMaxSize())
            state.scannedCount == 0 -> NxStandIn(GhostShape.Row, Modifier.fillMaxSize(), StandInWords(NxIcon.Widgets, s.text("contentNone")))
            visible.isEmpty() -> NxStandIn(GhostShape.Row, Modifier.fillMaxSize(), StandInWords(NxIcon.Search, s.text("contentEmpty")))
            else -> {
                val listState = rememberLazyListState()
                val settle = Motion.scroll
                LaunchedEffect(listState, settle) { listState.settleOnRows(settle.of()) }
                val hover = remember { MutableInteractionSource() }
                Box(Modifier.fillMaxSize().hoverable(hover)) {
                    LazyColumn(
                        state               = listState,
                        // No content padding at the top: the list clips at its own edge, so a
                        // row settled there has nothing above it. Content padding is drawn
                        // into, and the row before showed a sliver.
                        modifier            = Modifier.fillMaxSize().dragSelect(
                            listState   = listState,
                            keyAt       = { index -> visible.getOrNull(index)?.selectionKey() },
                            isSelected  = { it in state.selectedKeys },
                            setSelected = state::setSelected,
                            selecting   = state.selectedKeys.isNotEmpty(),
                        ),
                        contentPadding      = PaddingValues(bottom = FloatingRoom),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(items = visible, key = { _, c -> c.selectionKey() }) { index, c ->
                            val rules = state.rulesFor(c)
                            val ref = ContentRef(c.kind, c.fileName)
                            ContentRow(
                                content        = c,
                                name           = state.nameOf(c),
                                about          = state.aboutOf(c),
                                striped        = index % 2 == 1,
                                selected       = c.selectionKey() in state.selectedKeys,
                                iconState      = state.iconFor(c),
                                rules          = rules,
                                onToggle       = { enabled -> state.toggle(c, enabled) },
                                onDelete       = if (rules.canDelete) ({ state.requestDelete(c) }) else null,
                                onDetails      = {
                                    onOpenProject(ProjectTarget.Installed(instance.id, c.kind.toProjectKind(), c.fileName))
                                },
                                resolveProject = { state.resolveProject(c) },
                                update         = state.liveUpdates[ref],
                                warning        = (if (c.packPath() in state.unswitched) s.text("contentSwitchFailed") else null)
                                    ?: rules.problem?.let { problemReason(it, s) }
                                    ?: state.dependencyProblems[ref]?.firstOrNull()?.let { dependencyReason(it, state::providerName, s) }
                                    ?: state.liveBehind[ref]?.let { s.text("contentBehindPin", it.neededBy, it.pinned.versionNumber) },
                                onUpdate       = { runningGuard.run { state.update(c) } },
                                // Switching versions is the same write as an update,
                                // so it is offered on the same rows.
                                onVersions     = if (rules.canDelete) ({ state.openVersions(c) }) else null,
                                onOpenPackSettings = onOpenPackSettings,
                            )
                        }
                    }
                    RowsScrollbar(listState, hover, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                }
            }
        }
    }

    // Replacing fifty files is worth one question. It is not destructive enough
    // for the red gate, so it takes the ordinary one with its own verb.
    if (state.pendingUpdateAll > 0) {
        ConfirmDialog(
            title        = s.text("contentUpdateConfirmTitle"),
            body         = s.text("contentUpdateConfirmBody", state.pendingUpdateAll) + "\n\n" + updateLines(state.items.orEmpty(), state.liveUpdates, state::nameOf),
            confirmLabel = s.text("contentUpdateConfirmAction"),
            dismissLabel = s.text("editorCancel"),
            onConfirm    = { runningGuard.run(state::updateAll) },
            onDismiss    = state::cancelUpdateAll,
        )
    }

    if (state.pendingBulkDelete.isNotEmpty()) {
        DestructiveConfirmDialog(
            title        = s.text("contentDeleteTitle"),
            body         = s.text("contentBulkDeleteBody", state.pendingBulkDelete.size),
            confirmLabel = s.text("editorDelete"),
            dismissLabel = s.text("editorCancel"),
            onConfirm    = state::confirmDelete,
            onDismiss    = state::cancelDelete,
        )
    }

    if (state.pendingDelete != null) {
        DestructiveConfirmDialog(
            title        = s.text("contentDeleteTitle"),
            body         = s.text("contentDeleteBody"),
            confirmLabel = s.text("editorDelete"),
            dismissLabel = s.text("editorCancel"),
            onConfirm    = state::confirmDelete,
            onDismiss    = state::cancelDelete,
        )
    }

    runningGuard.Dialog()

}

/** Reads the scroll and the pointer in a scope of its own, or each start and stop of a scroll composes the whole tab again. */
@Composable
private fun RowsScrollbar(state: LazyListState, hover: MutableInteractionSource, modifier: Modifier) {
    val hovered by hover.collectIsHoveredAsState()
    NxVerticalScrollbar(state = state, revealed = hovered || state.isScrollInProgress, modifier = modifier)
}

/**
 * The Content tab's version picker, hosted by the SCREEN rather than by the tab.
 *
 * It sizes itself against what contains it, and what contained it was the tab
 * body -- so the window came out inset by the tab's own padding, clipped on the
 * right, and scaled to a panel instead of to the app. A modal belongs to the
 * surface it covers, which is the screen; the same reason the pack's settings
 * window is hosted there and not inside whichever section opened it.
 */
@Composable
internal fun ContentVersionsOverlay(instance: PackInstance, state: ContentTabState) {
    val runningGuard = rememberRunningPackGuard(instance.id)
    runningGuard.Dialog()
    val target = state.versionsOf ?: return
    ModVersionsWindow(
        content       = target,
        name          = state.nameOf(target),
        versions      = state.versionList,
        failed        = state.versionsFailed,
        unknown       = state.versionsUnknown,
        installedId   = state.installedVersionId(target),
        icon          = state.iconFor(target)?.model(),
        busyVersionId = state.switchingTo,
        mcVersion     = instance.cachedManifest?.minecraftVersion.orEmpty(),
        runs          = state.runs,
        onPick        = { v -> runningGuard.run { state.switchTo(target, v) } },
        onDismiss     = state::closeVersions,
    )
}

/**
 * Every build its source has of one installed file, in the picker the pack's own
 * version switch uses.
 *
 * The same window on purpose: picking a build of a mod and picking a build of a
 * pack are the same decision at a different scale, and the pack's picker already
 * answers what a person asks at that moment -- which one am I on, what is the
 * newest, what changed, and is this a step forward or back.
 *
 * Versions that cannot run here are left out rather than shown and refused, with
 * the installed one always kept: a file can be installed under a version that no
 * longer lists this game version, and hiding the row the reader is standing on
 * makes the list unreadable.
 */
@Composable
internal fun ModVersionsWindow(
    content: InstalledContent,
    name: String = content.displayName,
    versions: List<ProjectBuild>?,
    failed: Boolean,
    unknown: Boolean,
    installedId: String?,
    icon: Any?,
    busyVersionId: String?,
    mcVersion: String,
    runs: List<String>,
    onPick: (ProjectBuild) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = strings(PackPageModule.ID)
    // A pack that has not said what it runs holds the builds to nothing.
    val loaders = runs.takeUnless { mcVersion.isBlank() }
    // Everything with a file, marked rather than filtered. Dropping the builds
    // that do not fit answered "is there one for me" by making it unaskable: an
    // absence read the same whether the project never shipped one or shipped one
    // for another loader. The window folds them away by default and says how many.
    val all = versions.orEmpty()
    val rows = remember(all, mcVersion, loaders, installedId, s) {
        pickerVersionsOf(all, mcVersion, loaders, installedId, s)
    }
    val installedAt = all.firstOrNull { it.id == installedId }?.datePublished

    VersionPickerWindow(
        title       = s.text("contentVersionsTitle"),
        packName    = name,
        packIcon    = icon,
        packIconKey = iconMemoryKey(content.fileName),
        versions    = rows,
        intentFor   = { picked -> pickerIntentFor(picked, all, installedAt) },
        onConfirm   = { picked -> all.firstOrNull { it.id == picked.id }?.let(onPick) },
        onDismiss   = onDismiss,
        busyVersionId = busyVersionId,
        // The window opens on the click and the listing is a request behind it.
        loading     = versions == null && !unknown && !failed,
        // The list is empty for two different reasons and they need different
        // words: no source has ever seen this file, or it has and the fetch
        // failed. Neither is "this mod has no versions".
        warning     = when {
            unknown -> s.text("contentVersionsUnknown")
            failed  -> s.text("contentVersionsLoadFailed")
            versions != null && rows.isEmpty() -> s.text("contentVersionsUnknown")
            else -> null
        },
    )
}

@Composable
internal fun Toolbar(
    query: String,
    onQuery: (String) -> Unit,
    filter: ContentFilter,
    onFilter: (ContentFilter) -> Unit,
    filters: ContentFilters,
    onFilters: (ContentFilters) -> Unit,
    offersOptional: Boolean,
    offersOwner: Boolean,
    shownCount: Int,
    scannedCount: Int,
    canAdd: Boolean,
    canFindProjects: Boolean,
    onAddFiles: () -> Unit,
    onFindProjects: () -> Unit,
    updateCount: Int,
    offersUpdates: Boolean,
    checkFailed: Boolean,
    run: InstanceContentUpdater.Run?,
    onUpdateAll: () -> Unit,
    onCheck: () -> Unit,
) {
    val s = strings(PackPageModule.ID)
    var filtersOpen by remember { mutableStateOf(false) }
    val kinds: @Composable RowScope.() -> Unit = {
        FilterChip(s.text("contentFilterAll"), filter == ContentFilter.All) { onFilter(ContentFilter.All) }
        FilterChip(s.text("contentFilterMods"), filter == ContentFilter.Mods) { onFilter(ContentFilter.Mods) }
        FilterChip(s.text("contentFilterResourcePacks"), filter == ContentFilter.ResourcePacks) { onFilter(ContentFilter.ResourcePacks) }
        FilterChip(s.text("contentFilterShaderPacks"), filter == ContentFilter.ShaderPacks) { onFilter(ContentFilter.ShaderPacks) }
    }
    // The chips answer what kind of thing a row is. Everything that
    // narrows WITHIN a section lives in one panel, so the row does not
    // grow a control per axis.
    val narrowing: @Composable () -> Unit = {
        ContentFilterButton(
            filters        = filters,
            onFilters      = onFilters,
            offersOptional = offersOptional,
            offersOwner    = offersOwner,
            shownCount     = shownCount,
            scannedCount   = scannedCount,
        )
    }
    val actions: @Composable RowScope.() -> Unit = {
        if (offersUpdates) {
            UpdateControls(
                count       = updateCount,
                checkFailed = checkFailed,
                run         = run,
                onUpdateAll = onUpdateAll,
                onCheck     = onCheck,
            )
        }
        if (canFindProjects) {
            NxButton(label = s.text("contentFindProjects"), onClick = onFindProjects, style = NxButtonStyle.Secondary, icon = NxIcon.Search, compact = true)
        }
        if (canAdd) {
            NxButton(label = s.text("contentAddFiles"), onClick = onAddFiles, style = NxButtonStyle.Secondary, icon = NxIcon.Add, compact = true)
        }
    }
    val apart = Arrangement.spacedBy(6.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxWidth
        if (room >= ONE_LINE_TOOLBAR) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = apart, verticalAlignment = Alignment.CenterVertically) {
                kinds()
                Box(Modifier.weight(1f).padding(horizontal = 10.dp)) { ContentSearch(query, onQuery, s.text("contentSearchPlaceholder")) }
                narrowing()
                actions()
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = apart, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { ContentSearch(query, onQuery, s.text("contentSearchPlaceholder")) }
                    narrowing()
                }
                if (room >= TWO_LINE_TOOLBAR) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = apart, verticalAlignment = Alignment.CenterVertically) {
                        // The actions keep their width, and the kinds scroll in what is left where a language makes them longer.
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = apart, content = kinds)
                        actions()
                    }
                } else {
                    // Side by side the actions left the kinds no width at all, so here the line scrolls.
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = apart, verticalAlignment = Alignment.CenterVertically) {
                        kinds()
                        actions()
                    }
                }
            }
        }
    }
}

/** From this width the kinds, the search and the actions of a pack's content stand in one line. */
private val ONE_LINE_TOOLBAR = 1100.dp

/** From this width the kinds and the actions fit one line without the search. */
private val TWO_LINE_TOOLBAR = 820.dp

/**
 * The toolbar's update control: one button, and only when there is something to
 * press it for.
 *
 * A folder with nothing to update, and a check still running, both draw NOTHING.
 * The previous version narrated itself -- "checking", "everything is up to
 * date" -- which put a line of prose in a row of controls to report the absence
 * of work. A control that is not there says the same thing and takes no room.
 *
 * Two states do draw. Updates found: the download action, counted. A batch in
 * flight: the same slot, inert, carrying the count as it goes, because a minute
 * of downloads with no sign of progress reads as nothing happening.
 *
 * A check that FAILED is the exception, and it is a glyph rather than a
 * sentence: silence there would be indistinguishable from "nothing new", which
 * is the one wrong thing this can say. It is also the retry -- the only way back
 * from a check that did not run.
 */
@Composable
private fun UpdateControls(
    count: Int,
    checkFailed: Boolean,
    run: InstanceContentUpdater.Run?,
    onUpdateAll: () -> Unit,
    onCheck: () -> Unit,
) {
    val s = strings(PackPageModule.ID)
    val active = run?.takeIf { !it.finished }
    when {
        active != null -> Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment     = Alignment.CenterVertically,
            modifier              = Modifier.padding(horizontal = 6.dp),
        ) {
            NxSpinner(color = NxColor.lead(), strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            NxText(
                text     = s.text("contentUpdateRunning", active.done, active.total),
                style    = NxType.labelLarge,
                color    = NxInk.quiet,
                maxLines = 1,
            )
        }
        count > 0 -> NxButton(
            label   = s.text("contentUpdateAll", count),
            onClick = onUpdateAll,
            icon    = NxIcon.Download,
            compact = true,
        )
        checkFailed -> NxIconButton(
            icon               = NxIcon.Warning,
            contentDescription = s.text("contentUpdateCheckFailed"),
            onClick            = onCheck,
            tint               = NxColor.status(Status.Warning),
        )
    }
}

/**
 * The filter trigger and its panel.
 *
 * Badged with the number of active axes and tinted while any is on: a list quietly
 * shorter than the folder reads as content having gone missing, and the badge is
 * what separates "nothing matches" from "nothing is there".
 *
 * An axis whose data the pack does not carry is not offered -- a local pack curates
 * nothing, so "optional" and "who added it" would be questions with one answer.
 */
@Composable
private fun ContentFilterButton(
    filters: ContentFilters,
    onFilters: (ContentFilters) -> Unit,
    offersOptional: Boolean,
    offersOwner: Boolean,
    shownCount: Int,
    scannedCount: Int,
) {
    val s = strings(PackPageModule.ID)
    var open by remember { mutableStateOf(false) }
    Box {
        Box(contentAlignment = Alignment.TopEnd) {
            NxIconButton(
                // Turns into the close while the panel is out, and the panel's own
                // close lands on this exact spot -- so the control the user pressed
                // reads as having become the corner of what opened. Otherwise the
                // plain funnel: the crossed-out one reads as "no filtering", which
                // is the opposite of what an active filter means, so the badge and
                // the tint carry that instead.
                icon               = if (open) NxIcon.Close else NxIcon.FilterAlt,
                contentDescription = s.text("contentFiltersTitle"),
                onClick            = { open = !open },
                tint               = if (filters.isEmpty && !open) NxInk.quiet
                                     else NxColor.lead(),
            )
            if (!filters.isEmpty && !open) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, end = 2.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(NxColor.lead()),
                    contentAlignment = Alignment.Center,
                ) {
                    NxText(
                        text       = filters.activeCount.toString(),
                        style      = NxType.labelSmall,
                        color      = NxColor.on(NxColor.lead()),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        NxPopoverPanel(
            expanded         = open,
            onDismissRequest = { open = false },
            title            = s.text("contentFiltersTitle"),
            footer           = {
                NxText(
                    text  = s.text("contentFiltersShown", shownCount, scannedCount),
                    style = NxType.labelSmall,
                    color = NxInk.quiet,
                )
                NxButton(
                    label   = s.text("contentFiltersReset"),
                    onClick = { onFilters(ContentFilters()) },
                    style   = NxButtonStyle.Tertiary,
                    enabled = !filters.isEmpty,
                    compact = true,
                )
            },
        ) {
            if (offersOptional) {
                // A chip, not a settings toggle: every axis in this panel is asked
                // the same way, and a switch row among chip rows reads as a
                // different kind of thing than it is.
                NxPanelGroup(s.text("contentFilterGroupCurated"), hint = s.text("contentFilterOptionalOnlyHint")) {
                    NxChoiceChip(s.text("contentFilterOptionalOnly"), filters.optionalOnly) {
                        onFilters(filters.copy(optionalOnly = !filters.optionalOnly))
                    }
                }
            }
            NxPanelGroup(s.text("contentFilterGroupStatus")) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NxChoiceChip(s.text("contentFilterAny"), filters.status == ContentStatus.Any) {
                        onFilters(filters.copy(status = ContentStatus.Any))
                    }
                    NxChoiceChip(s.text("contentFilterEnabled"), filters.status == ContentStatus.Enabled) {
                        onFilters(filters.copy(status = ContentStatus.Enabled))
                    }
                    NxChoiceChip(s.text("contentFilterDisabled"), filters.status == ContentStatus.Disabled) {
                        onFilters(filters.copy(status = ContentStatus.Disabled))
                    }
                }
            }
            if (offersOwner) {
                NxPanelGroup(s.text("contentFilterGroupOwner")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NxChoiceChip(s.text("contentFilterAny"), filters.owner == ContentOwner.Any) {
                            onFilters(filters.copy(owner = ContentOwner.Any))
                        }
                        NxChoiceChip(s.text("contentFilterOwnerPack"), filters.owner == ContentOwner.Pack) {
                            onFilters(filters.copy(owner = ContentOwner.Pack))
                        }
                        NxChoiceChip(s.text("contentFilterOwnerUser"), filters.owner == ContentOwner.User) {
                            onFilters(filters.copy(owner = ContentOwner.User))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContentSearch(query: String, onQuery: (String) -> Unit, placeholder: String) {
    NxSurface(SurfaceKind.Field, modifier = Modifier.fillMaxWidth(), shape = NxShapes.sheet) {
        NxBasicTextField(
            value         = query,
            onValueChange = onQuery,
            singleLine    = true,
            textStyle     = NxType.bodyMedium.copy(color = NxInk.main),
            cursorBrush   = SolidColor(NxColor.lead()),
            modifier      = Modifier.fillMaxWidth(),
        ) { inner ->
            Row(
                modifier          = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Symbol(NxIcon.Search, contentDescription = null, tint = NxInk.quiet, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) NxText(placeholder, style = NxType.bodyMedium, color = NxInk.quiet)
                    inner()
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val fill = if (selected) NxColor.lead() else NxColor.wash(NxInk.quiet, UNSELECTED_CHIP_WASH)
    Box(
        modifier = Modifier
            .clip(NxShapes.control)
            .background(fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        OnFill(fill) {
            // The selected chip is bold and a bold chip is wider, which moved the rest
            // of the row sideways on every click; the box is measured at the weight the
            // label can grow to, so only the ink changes.
            NxSteadyText(
                text     = label,
                style    = NxType.labelLarge,
                color    = if (selected) NxColor.on(fill) else NxInk.quiet,
                weight   = if (selected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val UNSELECTED_CHIP_WASH = 0.10f

/** How much of a row the update chip may take before its label yields. */
private val UPDATE_CHIP_MAX = 200.dp

/**
 * One content row, drawn from the [rules] the state computed for it: what the
 * switch reads, whether there is one at all, and whether the row may be deleted.
 * [onDelete] is null unless the row is user-owned.
 */
@Composable
internal fun ContentRow(
    content: InstalledContent,
    /** What the row is called, see [contentName]. */
    name: String = content.displayName,
    /** What the pack says of a file of its own, for one that says nothing itself. */
    about: String? = null,
    iconState: ContentIconState?,
    rules: ContentRowRules,
    // Every row selects. A control that appears on some rows and not others
    // ragged the left edge of the whole list and told the user the difference
    // before they had asked a question it answers; what a row can have DONE to it
    // is a property of the action, not of whether it may be pointed at.
    //
    // The gesture itself belongs to the list: a drag is followed across children,
    // and a row only ever hears about itself.
    selected: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: (() -> Unit)?,
    onDetails: () -> Unit,
    /**
     * Whether this is every second row, drawn a shade off the rows around it, so the
     * eye keeps its line across a row as wide as the window.
     */
    striped: Boolean = false,
    resolveProject: suspend () -> ProjectDetails?,
    update: ModUpdate?,
    onUpdate: () -> Unit,
    onVersions: (() -> Unit)?,
    onOpenPackSettings: () -> Unit = {},
    /**
     * What will go wrong with this file as things are set: a conflict or a missing
     * requirement the pack's rules name, or a library older than a build another
     * mod pinned. Drawn light red with the sentence under the name, never acted on.
     */
    warning: String? = null,
) {
    val s = strings(PackPageModule.ID)
    val dim = if (rules.effectiveEnabled) 1f else 0.5f
    // A row that cannot be deleted is the pack's: only a mod is ever held back, the
    // rest of the content is the player's whatever the pack shipped.
    val lock = when {
        rules.canDelete -> null
        rules.showToggle -> RowLock.PackOptional
        else -> RowLock.Pack
    }
    var menuAt by remember(content.fileName) { mutableStateOf<Offset?>(null) }
    // A locked row answers a right-click with a card rather than a menu, see PackLockCard.
    var cardAt by remember(content.fileName) { mutableStateOf<Offset?>(null) }
    var cardFromKebab by remember(content.fileName) { mutableStateOf(false) }
    val currentLock by rememberUpdatedState(lock)
    // Where the row is, asked when it is pressed. Worked out as it moved, it was a state written per row in every frame of a scroll.
    val placed = remember(content.fileName) { arrayOfNulls<LayoutCoordinates>(1) }
    NxSurface(SurfaceKind.Card, modifier = Modifier.fillMaxWidth(), shape = NxShapes.control) {
        val rowFill = when {
            selected -> NxColor.wash(NxColor.lead(), 0.14f)
            warning != null -> NxColor.wash(NxColor.status(Status.Error), PROBLEM_WASH)
            striped -> NxColor.wash(NxInk.main, STRIPE_WASH)
            else -> Color.Transparent
        }
        OnFill(rowFill) {
            Row(
                modifier              = Modifier
                    .fillMaxWidth()
                    .background(rowFill)
                    .onPlaced { placed[0] = it }
                    .pointerInput(content.fileName) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type != PointerEventType.Press) continue
                                if (!event.buttons.isSecondaryPressed) continue
                                val change = event.changes.first()
                                val row = placed[0]?.takeIf { it.isAttached } ?: continue
                                val at = row.boundsInWindow().topLeft + change.position
                                if (currentLock != null) cardAt = at else menuAt = at
                                change.consume()
                            }
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // The tick rides the icon rather than taking a column of its own, which
                // is what keeps every row the same shape whether or not anything is
                // selected. Messaging apps settled on this for the same reason.
                Box {
                    ContentIcon(iconState, content.fileName, name, dim)
                    if (selected) {
                        Box(
                            Modifier.matchParentSize().clip(NxShapes.control)
                                .background(NxColor.lead().copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Symbol(NxIcon.Check, contentDescription = null, tint = NxColor.on(NxColor.lead()), size = 16.dp)
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    NxText(
                        text       = name,
                        fontFamily = familyForText(name),
                        style      = NxType.bodyMedium,
                        color      = if (rules.effectiveEnabled) NxInk.main else NxInk.quiet,
                        fontWeight = FontWeight.SemiBold,
                        maxLines   = 1,
                        overflow   = TextOverflow.Ellipsis,
                    )
                    (content.version ?: about)?.let { line ->
                        NxText(line, style = NxType.labelSmall, color = if (rules.effectiveEnabled) NxInk.quiet else NxInk.off, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    // Said on the row and left to the player: the switch still does what
                    // they ask, and an update on offer is the chip beside it.
                    warning?.let {
                        NxText(it, style = NxType.labelSmall, color = NxColor.status(Status.Error), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                // The chip both reports the newer build and is the way to take it: the
                // row already says what is installed, so the one thing worth a control
                // here is the one thing the reader would do about it.
                if (update != null) {
                    NxMetaChip(
                        text    = s.text("contentUpdateTo", update.versionNumber),
                        // Capped: the label is a sentence WITH a version number in it, a
                        // Modrinth build number runs to forty characters, and a plain Row
                        // measures this before the name column beside it -- so one long
                        // build number ate the mod's own name off its row.
                        modifier = Modifier.widthIn(max = UPDATE_CHIP_MAX),
                        tone    = NxMetaChipTone.Success,
                        onClick = onUpdate,
                    )
                }
                // Beside the switch rather than buried in the overflow: picking a build
                // is a thing done TO this row, and the overflow is where actions go to
                // be found only by someone already looking for them.
                if (onVersions != null) {
                    NxIconButton(
                        // Swap, not a clock: History reads as "put back what was here
                        // before", and this picks WHICH build to run -- forward, back or
                        // sideways onto a beta.
                        icon               = NxIcon.SwapHoriz,
                        contentDescription = s.text("contentActionVersions"),
                        onClick            = onVersions,
                        tint               = NxInk.quiet,
                    )
                }
                if (rules.showToggle) {
                    NxSwitch(
                        checked         = rules.effectiveEnabled,
                        onCheckedChange = onToggle,
                    )
                }
                // One overflow instead of a bare trash can: Details is always available
                // (local metadata at minimum); Open page and Delete appear only when the
                // caller passed them (a mod with a known URL / a user-owned row).
                if (lock != null) {
                    Box {
                        NxIconButton(
                            icon               = NxIcon.MoreVert,
                            contentDescription = s.text("packCardMore"),
                            onClick            = { cardFromKebab = true },
                            tint               = NxInk.quiet,
                        )
                        NxAnchoredCard(expanded = cardFromKebab, onDismissRequest = { cardFromKebab = false }) {
                            PackLockCard(
                                content            = content,
                                name               = name,
                                about              = about,
                                lock               = lock,
                                mark               = { ContentIcon(iconState, content.fileName, name, 1f) },
                                resolveProject     = resolveProject,
                                onDetails          = onDetails,
                                onOpenPackSettings = onOpenPackSettings,
                                dismiss            = { cardFromKebab = false },
                            )
                        }
                    }
                } else {
                    NxKebabButton(contentDescription = s.text("packCardMore")) { dismiss ->
                        ContentRowMenuItems(content, update, resolveProject, onDetails, onUpdate, onDelete, dismiss)
                    }
                }
            }
        }
    }

    // The same menu on a right-click, which is where a desktop reader looks for it
    // first. Anchored in window coordinates because the row is not the window, and
    // consumed on the MAIN pass so the editor's own right-click entry -- which
    // listens on the final pass over the whole shell -- never sees it. Without that
    // the gesture opened "edit layout" over a mod, which is a menu about the panel
    // answering a question asked about a file in it.
    menuAt?.let { at ->
        NxContextMenu(anchorInWindow = at, expanded = true, onDismissRequest = { menuAt = null }) {
            ContentRowMenuItems(content, update, resolveProject, onDetails, onUpdate, onDelete) { menuAt = null }
        }
    }
    cardAt?.let { at ->
        val held = lock ?: return@let
        NxAnchoredCard(anchorInWindow = at, expanded = true, onDismissRequest = { cardAt = null }) {
            PackLockCard(
                content            = content,
                name               = name,
                about              = about,
                lock               = held,
                mark               = { ContentIcon(iconState, content.fileName, name, 1f) },
                resolveProject     = resolveProject,
                onDetails          = onDetails,
                onOpenPackSettings = onOpenPackSettings,
                dismiss            = { cardAt = null },
            )
        }
    }
}

/**
 * What a content row offers, in one place so the kebab and the right-click cannot
 * drift into two different menus about the same file.
 */
@Composable
private fun ContentRowMenuItems(
    content: InstalledContent,
    update: ModUpdate?,
    resolveProject: suspend () -> ProjectDetails?,
    onDetails: () -> Unit,
    onUpdate: () -> Unit,
    onDelete: (() -> Unit)?,
    dismiss: () -> Unit,
) {
    val s = strings(PackPageModule.ID)
    val follow = rememberLinkFollower()
    NxMenuItem(label = s.text("contentActionDetails"), icon = NxIcon.Info, onClick = { dismiss(); onDetails() })
    if (update != null) {
        NxMenuItem(label = s.text("contentUpdateTo", update.versionNumber), icon = NxIcon.Download, onClick = { dismiss(); onUpdate() })
    }
    // "Open page" is kind-agnostic: the embedded homepage if the archive declared
    // one, else the page of the project the file is of, found by its hash. Resolved while the menu is open, so it appears once a
    // URL is known and never sits there dead for content with no page anywhere.
    var page by remember(content.fileName) { mutableStateOf(content.homepageUrl) }
    if (page == null) {
        LaunchedEffect(content.fileName) {
            // A lookup that could not be made leaves the entry off the menu, the
            // same as a file the catalogue does not know. Nothing here can report
            // a failure, and a menu is not where someone would read one.
            page = runCatching { resolveProject() }.getOrNull()?.pageUrl
        }
    }
    page?.let { url ->
        NxMenuItem(label = s.text("contentActionOpenPage"), icon = NxIcon.OpenInNew, onClick = { dismiss(); follow(url) })
    }
    if (onDelete != null) {
        NxMenuItem(label = s.text("editorDelete"), icon = NxIcon.Delete, destructive = true, onClick = { dismiss(); onDelete() })
    }
}

/**
 * Pure icon renderer: draws the pre-resolved [state] that the panel's prefetch put in
 * the shared cache, so a row does no resolution of its own. `null` = still resolving
 * (the bare plate); [ContentIconState.None] = nothing found anywhere (a letter).
 * Resolution order lives in the prefetch: embedded -> Modrinth-by-hash -> jar probe.
 */
@Composable
private fun ContentIcon(state: ContentIconState?, seed: String, displayName: String, dim: Float) {
    val box = Modifier.size(30.dp).clip(NxShapes.mark).alpha(dim)
    // What is drawn WHILE and INSTEAD of a picture, never UNDERNEATH one. Behind a loaded
    // image it killed the flash through an empty hole and tinted every icon that has clear
    // parts: a mod whose art is a tree on nothing came out as a tree on a square that was
    // never part of it.
    when (state) {
        // Filed under the file it came out of, since bytes carry no address to file them by.
        is ContentIconState.Bytes -> Picture(state.data, iconMemoryKey(seed), displayName, box)
        is ContentIconState.Url -> Picture(state.url, displayName, box)
        // Nothing found anywhere, which is the one case the letter stands for.
        ContentIconState.None -> Box(box) { InitialsAvatar(displayName) }
        // Still being looked for: the bare plate, which is what an icon settles onto.
        null -> Box(box.background(pictureGround))
    }
}

/** What a picture read out of a file is filed under in memory. */
private fun iconMemoryKey(seed: String): String = "jar:$seed"

/** The light red under a row with a [ContentRow] warning. */
private const val PROBLEM_WASH = 0.10f

/** The shade every second [ContentRow] takes. The main ink, so it lightens on a dark theme and darkens on a light one. */
private const val STRIPE_WASH = 0.035f

/** How long the list has to stay still before it settles, so a wheel turned in steps is not pulled between them. */
private const val SETTLE_AFTER_MS = 140L

/**
 * Brings the list to rest on a row boundary each time a scroll stops, so the top row is
 * never cut: on to the next one the way it went, since a notch of the wheel can be less
 * than half a row and the nearer boundary would take it back. A list scrolled to its end
 * stays there: settling would pull the last row back out of view.
 */
internal suspend fun LazyListState.settleOnRows(spec: AnimationSpec<Float>) {
    // Settling is a scroll as well. Taken for one by hand it called itself off with its first frame, and began again.
    var settling by mutableStateOf(false)
    snapshotFlow { isScrollInProgress && !settling }.collectLatest { moving ->
        if (moving) return@collectLatest
        delay(SETTLE_AFTER_MS)
        val offset = firstVisibleItemScrollOffset
        val first = layoutInfo.visibleItemsInfo.firstOrNull() ?: return@collectLatest
        if (offset == 0 || !canScrollForward) return@collectLatest
        val delta = if (lastScrolledForward) first.size + layoutInfo.mainAxisItemSpacing - offset else -offset
        settling = true
        try {
            animateScrollBy(delta.toFloat(), spec)
        } finally {
            settling = false
        }
    }
}

/** The sentence under a mod the pack's rules have something to say about. */
internal fun problemReason(problem: EntryProblem, s: Strings): String {
    val name = problem.other.label
    return when (problem) {
        is EntryProblem.ConflictsWith -> s.text("optionalConflictsWith", name)
        is EntryProblem.NeedsDisabled -> s.text("optionalNeedsOff", name)
        is EntryProblem.NeededBy -> s.text("optionalNeededBy", name)
    }
}

/** The sentence under a mod whose own metadata asks for something nothing enabled gives it. */
internal fun dependencyReason(issue: DependencyIssue, nameOf: (String) -> String, s: Strings): String {
    val wanted = issue.requirement.ranges.joinToString(" / ")
    return when (issue) {
        is DependencyIssue.Missing -> s.text("contentDependencyMissing", issue.requirement.id)
        is DependencyIssue.WrongVersion ->
            s.text("contentDependencyVersion", nameOf(issue.requirement.id), wanted, issue.installed.joinToString(", "))
    }
}

/** What the image loader should be handed for this icon, if anything. */
private fun ContentIconState.model(): Any? = when (this) {
    is ContentIconState.Bytes -> data
    is ContentIconState.Url -> url
    ContentIconState.None -> null
}

/** What a row's folder holds, as the catalogue names it for a page opened on the file. */
internal fun ContentKind.toProjectKind(): ProjectKind = when (this) {
    ContentKind.Mod -> ProjectKind.Mod
    ContentKind.ResourcePack -> ProjectKind.ResourcePack
    ContentKind.ShaderPack -> ProjectKind.ShaderPack
}
