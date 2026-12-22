package dev.hivens.pack.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.accounts.api.SessionState
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.console.api.LogEntry
import dev.hivens.console.page.ConsoleContent
import dev.hivens.console.page.ConsoleSource
import dev.hivens.i18n.api.strings
import dev.hivens.pack.page.FileBrowserPane
import dev.hivens.pack.page.content.ContentTabPane
import dev.hivens.pack.page.content.ContentVersionsOverlay
import dev.hivens.pack.page.content.rememberContentTabState
import dev.hivens.pack.page.settings.PackSettingsCategory
import dev.hivens.pack.page.settings.PackSettingsSheet
import dev.hivens.pack.ui.kit.StageEdge
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.packs.api.PackInstance
import dev.hivens.scope.rememberCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.rememberSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.CalloutBanner
import dev.hivens.ui.nx.CalloutTone
import dev.hivens.ui.nx.CenteredProgress
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxChoiceDivider
import dev.hivens.ui.nx.NxChoiceItem
import dev.hivens.ui.nx.NxChoiceMenu
import dev.hivens.ui.nx.NxDivider
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.worlds.api.WorldsWidgets
import dev.hivens.worlds.api.packWorldsWidget
import java.io.File
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * An installed pack's page: its picture across the window with its name on it, its launch and its facts under that
 * ([PackHeader]), and its sections. A section that scrolls folds the picture into a strip first ([HeaderFold]). [PackDetailState] resolves the instance from its id, which is what the
 * page is opened with, so the screen itself renders rather than fetches.
 *
 * Tabs are scoped to a single per-instance dir (`<dataDir>/instances/
 * <instance.instanceDirName>`) for Files / Logs; the Content tab
 * uses [PackInstance.packRef] to fetch the mirror manifest on each
 * open.
 */
@Composable
fun PackDetailScreen(
    instanceId: String,
    appState: SessionState?,
    onBack: () -> Unit,
    initialShowSettings: Boolean = false,
    initialSettingsSection: PackSettingsCategory? = null,
    /** Opens the pack's builds from its settings. */
    onOpenVersions: () -> Unit = {},
    /** Opens the project page for one of this instance's files. */
    onOpenProject: (ProjectTarget) -> Unit = {},
    /** Opens the launcher's browse aimed at this pack. */
    onFindProjects: () -> Unit = {},
) {

    val state = rememberPackDetailState(instanceId)

    // Following the record covers every writer at once: the settings window, an
    // update or repair running on the app scope, the auto-updater, and the launch
    // writing playtime back when the game exits.
    LaunchedEffect(state) { state.observe() }

    when (val resolution = state.resolution) {
        PackResolution.NotFound -> {
            NotFound(onBack = onBack)
            return
        }
        is PackResolution.Ready -> Unit
    }
    val pack = state.pack ?: return
    val instanceDir = state.instanceDir ?: return

    // What draws the worlds is another module's, and without it there is no tab for them.
    val worlds = LocalWidgetRegistry.current[WorldsWidgets.Pack]
    val tabs = PackTab.entries.filter { it != PackTab.Worlds || worlds != null }
    var picked by rememberSaveable(pack.id) { mutableStateOf(PackTab.Content) }
    val tab = picked.takeIf { it in tabs } ?: PackTab.Content
    val s = strings(PackPageModule.ID)

    // Which section the sheet opens on. The gear opens it at the top; a locked
    // content row opens it where detaching is, since that is what its menu offers.
    val settings = rememberSettingsPanel(pack.id, initialShowSettings, initialSettingsSection)
    // Owned here rather than inside the tab, because one thing it holds -- the
    // version picker -- is a modal over the whole screen, and a modal drawn
    // inside a tab body is sized and clipped by that body.
    val contentState = rememberContentTabState(pack)
    // The same decision the home widgets make: whether this pack can be played, and
    // when not, why not in words the control can show.
    val launchControl = rememberLaunchControl(pack.id, pack.instanceDirName, appState)

    val fold = remember(pack.id) { HeaderFold() }
    val unfolding = Motion.pageSwap
    val scope = rememberCoroutineScope()
    val unfold: () -> Unit = { val _ = scope.launch { fold.open(unfolding.of()) } }
    // A section shorter than the page has nothing to scroll the header back open with.
    LaunchedEffect(tab) { fold.open(unfolding.of()) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    val low = maxHeight < LOW_WINDOW
    val narrow = maxWidth < NARROW
    val short = maxHeight < SHORT_WINDOW
    val edge = if (narrow || low) 12.dp else StageEdge
    val tall = if (low) FOLDED_HEADER else (maxHeight * if (short) 0.36f else 0.42f).coerceIn(170.dp, 620.dp)
    fold.range = with(LocalDensity.current) { (tall - FOLDED_HEADER).toPx() }
    Column(Modifier.fillMaxSize().unfoldsByWheel(fold, unfold).nestedScroll(fold)) {
        PackHeader(
            pack = pack,
            size = PackHeaderSize(tall = tall, edge = edge, narrow = narrow, short = short, low = low),
            fold = fold,
            launchControl = launchControl,
            onUnfold = unfold,
            onOpenSettings = { settings.section = null; settings.open = true },
            onOpenFolder = { state.openFolder() },
        )

        // Import/provenance notice (e.g. a CurseForge import whose project/file-id
        // mods need a manual download). It was only ever written to the instance and
        // never shown, so a half-populated import read as an empty success.
        if (pack.notes.isNotBlank()) {
            CalloutBanner(
                body      = pack.notes,
                tone      = CalloutTone.Info,
                modifier  = Modifier.padding(start = edge, end = edge, top = 12.dp),
                // It reports how this instance came to be, which is read once and
                // then is a band across the page forever. Closing it clears the
                // note on the record, so it does not come back next launch.
                onDismiss = state::dismissNotes,
            )
        }

        // A tab body is disposed when another is selected, so an expanded file
        // tree, a selected file and every scroll position in it were gone by the
        // time the reader came back one click later.
        val tabRetention = rememberSaveableStateHolder()
        // One plane under the sections and their names, from edge to edge, which stays while the section on it changes.
        // The page may stand on a picture somebody chose, and no ink reads on one the theme has never seen.
        NxSurface(SurfaceKind.Panel, modifier = Modifier.fillMaxSize(), shape = RectangleShape) {
            Column {
            PackTabBar(tabs = tabs, selected = tab, small = narrow || short, onSelect = { picked = it })
            Box(Modifier.fillMaxSize().padding(horizontal = edge)) {
            // The body being left goes quickly and the next fades in after it. Cut, a
            // body that fills itself in after its first frame (a file tree listed
            // off-thread, worlds scanned) showed as a run of jumps; and a plain
            // crossfade left both bodies half clear at once, which doubles every line of
            // print on them at the midpoint.
            val leave = Motion.tap
            val arrive = Motion.fade
            AnimatedContent(
                targetState    = tab,
                transitionSpec = {
                    fadeIn(arrive.of(delayMs = leave.durationMs / 2)) togetherWith
                        fadeOut(leave.of())
                },
                label          = "packTab",
            ) { shown ->
            tabRetention.SaveableStateProvider(shown) {
            when (shown) {
                PackTab.Content -> ContentTabPane(
                    instance = pack,
                    state = contentState,
                    onOpenProject = onOpenProject,
                    onFindProjects = onFindProjects,
                    onOpenPackSettings = {
                        settings.section = PackSettingsCategory.Data
                        settings.open = true
                    },
                )
                PackTab.Files -> FileBrowserPane(rootDir = instanceDir)
                PackTab.Worlds -> worlds?.Render(remember(pack.id) { packWorldsWidget("pack.page.worlds", pack.id) })
                PackTab.Logs -> PackLogsTab(packId = pack.id, instanceDir = instanceDir)
            }
            }
            }
            }
            }
        }
    }
    }

    // Above the tabs: it covers the screen.
    ContentVersionsOverlay(instance = pack, state = contentState)

    // A sheet over the whole window, so it is mounted here only for its state: where
    // it draws is not this screen's bounds.
    if (settings.open) {
        PackSettingsSheet(
            pack            = pack,
            instanceDir     = instanceDir,
            onDismiss       = { settings.open = false },
            onOpenVersions  = onOpenVersions,
            initialCategory = settings.section,
        )
    }
}

/** The sections of a pack's page, in the order they are shown. [label] is a key into the page's words. */
private enum class PackTab(val icon: IconKey, val label: String) {
    Content(NxIcon.Widgets, "packDetailTabContent"),
    Files(NxIcon.FolderOpen, "packDetailTabFiles"),
    Worlds(NxIcon.Public, "packDetailTabWorlds"),
    Logs(NxIcon.Description, "packDetailTabLogs"),
}

/** Whether a pack page's settings sheet is open, and which section it opens on. */
@Stable
internal class SettingsPanel(open: Boolean, section: PackSettingsCategory?) {
    var open by mutableStateOf(open)
    var section by mutableStateOf(section)
}

/**
 * The settings sheet of the pack [packId], open as the history entry says at first.
 *
 * The router updates the page in place when the history moves between two entries of
 * the same pack, so a change in what the entry says, [entryOpen] or [entrySection],
 * is followed too. Read only at first, an entry that closed the settings left them
 * open over the page it led to.
 */
@Composable
internal fun rememberSettingsPanel(packId: String, entryOpen: Boolean, entrySection: PackSettingsCategory?): SettingsPanel {
    val panel = remember(packId) { SettingsPanel(entryOpen, entrySection) }
    var followed by remember(packId) { mutableStateOf(entryOpen to entrySection) }
    LaunchedEffect(panel, entryOpen, entrySection) {
        if (followed == (entryOpen to entrySection)) return@LaunchedEffect
        followed = entryOpen to entrySection
        panel.open = entryOpen
        panel.section = entrySection
    }
    return panel
}

/**
 * Logs tab body: a "General" live console plus a picker over every log
 * file relevant to this pack.
 *
 * - "General" -> the launcher's live console buffer (the same one the
 *   standalone window tails). Default selection.
 * - The instance's own logs (logs/latest.log, dated logs, crash
 *   reports) -- these are the logs that were "already in the pack", and
 *   they are what a user reaches for. Listed by full filename.
 * - The launcher's redacted stdout captures for this pack.
 *
 * Picking any file opens a read-only file-backed view. Files are read
 * off-thread and run through the redactor so an external latest.log is
 * as safe to screenshot as our own capture.
 *
 * ConsoleSettings come from the store AppShell + the standalone window
 * read, so font / wrap / gutter / timestamps are one source of truth
 * across every console surface rather than three copies of one file.
 */
@Composable
private fun PackLogsTab(packId: String, instanceDir: Path) {
    val gameConsole = rememberScopedSource(ConsoleKeys.Console).valueOrNull() ?: return
    val consoleSettings by rememberSource(ConsoleKeys.Settings)
    val updateConsoleSettings = rememberCommand(ConsoleKeys.UpdateSettings)

    // Re-list when a session starts: a new captured file appears and the
    // instance's latest.log gets rewritten. Keyed on the monotonic
    // session counter, NOT the pack id -- relaunching the SAME pack
    // keeps the id but must still refresh the list.
    val sessionEpoch by gameConsole.sessionStarts.collectAsState()
    // Instance's own logs first (latest.log pinned to the top), then the
    // launcher's redacted captures for this pack. Off the composition thread:
    // two directory listings and a lastModified sort dropped frames on a cold
    // cache, and ran again on every launch.
    val logFiles by produceState(emptyList<File>(), packId, instanceDir, sessionEpoch) {
        value = withContext(Dispatchers.IO) {
            listInstanceLogs(instanceDir) + gameConsole.capturedSessions(packId).map(::File)
        }
    }

    // null = the "General" live launcher console; a File = a read-only view.
    var selectedFile by remember(packId) { mutableStateOf<File?>(null) }

    val fileEntries by produceState<List<LogEntry>?>(null, selectedFile) {
        // Cleared before the read: the previous file's lines would otherwise stay on
        // screen under the new file's name for as long as the new one takes to load.
        value = null
        val f = selectedFile
        value = if (f == null) null
                else withContext(Dispatchers.IO) { gameConsole.readLog(f.path, consoleSettings.maxInMemoryLines) }
    }

    val source: ConsoleSource? = when {
        selectedFile == null -> ConsoleSource.Live
        else                 -> fileEntries?.let { ConsoleSource.FileBacked(it) }  // null while loading
    }

    // On the plane the tab host draws, which is solid: dense monospace needs a ground it
    // is read against, which a tint over the wallpaper could never promise.
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            LogSessionPicker(
                files           = logFiles,
                selectedFile    = selectedFile,
                onSelectGeneral = { selectedFile = null },
                onSelectFile    = { selectedFile = it },
            )
            NxDivider(color = NxColor.wash(NxInk.line, 0.3f))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (source == null) {
                    // A file is selected but still reading -- show the spinner
                    // rather than a blank pane (a slow disk makes this visible).
                    CenteredProgress(Modifier.fillMaxSize())
                } else {
                    ConsoleContent(
                        settings = consoleSettings,
                        onSettingsChange = updateConsoleSettings,
                        gameConsole = gameConsole,
                        source = source,
                    )
                }
            }
        }
    }
}

// List the instance's own log files, latest.log pinned first, then by
// recency: the logs dir's .log files plus crash-reports .txt / .log.
// These are the logs the game itself wrote -- the ones a user expects
// to find here.
private fun listInstanceLogs(instanceDir: Path): List<File> {
    val out = mutableListOf<File>()
    val _ = runCatching {
        instanceDir.resolve("logs").toFile()
            .listFiles { f -> f.isFile && f.name.endsWith(".log") }
            ?.let { out.addAll(it) }
    }
    val _ = runCatching {
        instanceDir.resolve("crash-reports").toFile()
            .listFiles { f -> f.isFile && (f.name.endsWith(".txt") || f.name.endsWith(".log")) }
            ?.let { out.addAll(it) }
    }
    return out.sortedWith(
        compareByDescending<File> { it.name == "latest.log" }
            .thenByDescending { it.lastModified() },
    )
}

/**
 * Compact log selector for the Logs tab. The collapsed button shows the
 * current selection ("General" or a full filename). The list holds General,
 * then every file by full name, newest first, the one on screen filled with
 * the accent.
 */
@Composable
private fun LogSessionPicker(
    files: List<File>,
    selectedFile: File?,
    onSelectGeneral: () -> Unit,
    onSelectFile: (File) -> Unit,
) {
    val s = strings(PackPageModule.ID)
    var open by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, animationSpec = Motion.tap, label = "logChevron")
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    // Lit for as long as its list is on screen, not only while the pointer is over
    // it: the list takes the pointer, and the trigger went dark under it otherwise.
    val wash by animateColorAsState(
        if (hovered || open || shown) NxColor.wash(NxInk.quiet, 0.12f) else Color.Transparent,
        animationSpec = Motion.tap.of(),
        label = "logPickerWash",
    )

    val currentLabel = selectedFile?.name ?: s.text("consoleSessionLive")

    Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier
                .clip(NxShapes.control)
                .background(wash)
                .hoverable(interaction)
                .layerTrigger()
                .clickable(interactionSource = interaction, indication = null) { open = true }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NxText(
                text     = s.text("consoleSessionPickerLabel", currentLabel),
                color    = NxInk.quiet,
                style    = NxType.labelSmall,
            )
            Symbol(
                icon               = NxIcon.ExpandMore,
                contentDescription = null,
                tint               = NxInk.quiet,
                modifier           = Modifier.size(16.dp).rotate(turn),
            )
        }
        NxChoiceMenu(expanded = open, onDismissRequest = { open = false }, onShownChange = { shown = it }) {
            NxChoiceItem(
                label    = s.text("consoleSessionLive"),
                selected = selectedFile == null,
                onClick  = { onSelectGeneral(); open = false },
            )
            if (files.isNotEmpty()) NxChoiceDivider()
            files.forEach { f ->
                NxChoiceItem(
                    label    = f.name,
                    selected = f == selectedFile,
                    onClick  = { onSelectFile(f); open = false },
                )
            }
        }
    }
}

/** The sections in the middle of the page, the one on screen a pill in the colour of the text. */
@Composable
private fun PackTabBar(tabs: List<PackTab>, selected: PackTab, small: Boolean, onSelect: (PackTab) -> Unit) {
    val s = strings(PackPageModule.ID)
    FlowRow(
        modifier              = Modifier.fillMaxWidth().padding(vertical = if (small) 8.dp else 18.dp),
        horizontalArrangement = Arrangement.spacedBy(if (small) 2.dp else 8.dp, Alignment.CenterHorizontally),
    ) {
        tabs.forEach { tab ->
            val active = tab == selected
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val ink = NxInk.main
            val tint = if (active) NxColor.page else if (hovered) ink else NxInk.quiet
            Row(
                modifier = Modifier
                    .clip(NxShapes.capsule)
                    .background(if (active) ink else if (hovered) NxColor.wash(ink, 0.1f) else Color.Transparent)
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null) { onSelect(tab) }
                    .padding(horizontal = if (small) 12.dp else 22.dp, vertical = if (small) 7.dp else 10.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (small) 6.dp else 10.dp),
            ) {
                Symbol(tab.icon, contentDescription = null, tint = tint, size = if (small) 16.dp else 22.dp)
                NxText(s.text(tab.label), fontSize = if (small) 14.sp else 18.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1)
            }
        }
    }
}

@Composable
private fun NotFound(onBack: () -> Unit) {
    val s = strings(PackPageModule.ID)
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NxText(s.text("packDetailNotFoundTitle"), style = NxType.titleLarge, color = NxInk.main)
            NxText(s.text("packDetailNotFoundHint"), style = NxType.bodyMedium, color = NxInk.quiet)
            NxButton(label = s.text("packDetailNotFoundBack"), onClick = onBack)
        }
    }
}

/** Below this height the header is a strip with the launch in it, and the rest of the window is the section's. */
private val LOW_WINDOW = 480.dp

/** Below this height, a laptop's, the header is lower and its controls are small, so the section keeps half the page. */
private val SHORT_WINDOW = 860.dp

/** Below this width the page keeps small margins and small controls. */
private val NARROW = 720.dp
