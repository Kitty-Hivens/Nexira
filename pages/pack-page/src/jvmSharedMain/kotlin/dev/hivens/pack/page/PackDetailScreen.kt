package dev.hivens.pack.page

import dev.hivens.console.api.ConsoleKeys
import dev.hivens.scope.valueOrNull
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberCommand
import dev.hivens.scope.rememberSource
import dev.hivens.ui.nx.NxDivider
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.core.update.PackUpdateStatus
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.accounts.api.SessionState
import dev.hivens.i18n.api.Strings
import dev.hivens.pack.ui.kit.LaunchControl
import dev.hivens.pack.ui.kit.sourceName
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.MediaWidgets
import dev.hivens.media.api.VideoEmbed
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isVideoUrl
import dev.hivens.media.api.videoWidget
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.ui.effects.pixelArtBackground
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.CenteredProgress
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.CalloutBanner
import dev.hivens.ui.nx.CalloutTone
import dev.hivens.ui.nx.NxChoiceDivider
import dev.hivens.ui.nx.NxChoiceItem
import dev.hivens.ui.nx.NxChoiceMenu
import dev.hivens.ui.nx.NxSteadyText
import dev.hivens.ui.nx.PlayButton
import dev.hivens.ui.nx.PlayGround
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.press.clickable
import dev.hivens.console.page.ConsoleContent
import dev.hivens.console.page.ConsoleSource
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.pack.page.settings.PackSettingsCategory
import dev.hivens.pack.page.settings.PackSettingsSheet
import dev.hivens.pack.page.FileBrowserPane
import dev.hivens.pack.page.content.ContentTabPane
import dev.hivens.pack.page.content.ContentVersionsOverlay
import dev.hivens.pack.page.content.rememberContentTabState
import dev.hivens.pack.ui.kit.rememberPackArt
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.familyForText
import dev.hivens.pack.ui.kit.decorativePair
import dev.hivens.console.api.LogEntry
import java.io.File
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.Status
import dev.hivens.pack.ui.kit.originColor
import dev.hivens.worlds.api.WorldsWidgets
import dev.hivens.worlds.api.packWorldsWidget

/**
 * Library PackDetail. Hero header + Play bar + tabs (Content / Files /
 * Worlds). [PackDetailState] resolves the instance from its id, which is what the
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
    onOpenVersions: (fromSettings: Boolean) -> Unit = {},
    /** Opens the project page for one of this instance's files. */
    onOpenProject: (ProjectTarget) -> Unit = {},
    /** Opens the launcher's browse aimed at this pack. */
    onFindProjects: () -> Unit = {},
) {

    val state = rememberPackDetailState(instanceId)
    val updateHub = packPageEngine().hub
    val autoUpdateStatuses by updateHub.statuses.collectAsState()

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

    // The hero's play/abort are the only way to drive a pack launch, so the control
    // surface has to reach them -- a scenario that cannot start a launch cannot check
    // what a launch does to the instance.

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // A low window, a phone on its side, has to leave the tab body room under the hero
    val lowWindow = maxHeight < LOW_WINDOW
    Column(Modifier.fillMaxSize()) {
        Hero(
            pack           = pack,
            compact        = lowWindow,
            launchControl  = launchControl,
            onBack         = onBack,
            onOpenSettings = { settings.section = null; settings.open = true },
            onOpenFolder   = { state.openFolder() },
            // Any source that pins a version has one worth naming; this used to
            // ask whether the pack came from the mirror, which hid the version of
            // a Modrinth instance that had one all along.
            versionLabel   = pack.installedVersion,
            pending        = autoUpdateStatuses[pack.id] as? PackUpdateStatus.Pending,
            onOpenVersions = { onOpenVersions(false) },
        )

        // Import/provenance notice (e.g. a CurseForge import whose project/file-id
        // mods need a manual download). It was only ever written to the instance and
        // never shown, so a half-populated import read as an empty success.
        if (pack.notes.isNotBlank()) {
            CalloutBanner(
                body      = pack.notes,
                tone      = CalloutTone.Info,
                modifier  = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                // It reports how this instance came to be, which is read once and
                // then is a band across the page forever. Closing it clears the
                // note on the record, so it does not come back next launch.
                onDismiss = state::dismissNotes,
            )
        }

        PackTabBar(tabs = tabs, selected = tab, onSelect = { picked = it })

        // A tab body is disposed when another is selected, so an expanded file
        // tree, a selected file and every scroll position in it were gone by the
        // time the reader came back one click later.
        val tabRetention = rememberSaveableStateHolder()
        // One inset for every tab body, decided here instead of four times over.
        // Each pane used to bring its own, and the three that disagreed with the
        // Logs pane put a different amount of air under the same tab strip --
        // switching tabs nudged the content up and down for no reason anyone
        // reading the screen could see.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        ) {
            // One plane under every section, which stays while the section on it changes.
            // Each body used to bring its own, so switching sections swapped one surface
            // for another and the whole area changed at once. The bodies draw on this one
            // now, and what carries the eye across is the plane that does not move.
            NxSurface(SurfaceKind.Panel, modifier = Modifier.fillMaxSize(), shape = NxShapes.card) {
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

    // Above the tabs: it covers the screen.
    ContentVersionsOverlay(instance = pack, state = contentState)

    // A sheet over the whole window, so it is mounted here only for its state: where
    // it draws is not this screen's bounds.
    if (settings.open) {
        PackSettingsSheet(
            pack            = pack,
            instanceDir     = instanceDir,
            onDismiss       = { settings.open = false },
            onOpenVersions  = { onOpenVersions(true) },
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

@Composable
private fun Hero(
    pack: PackInstance,
    compact: Boolean,
    launchControl: LaunchControl,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFolder: () -> Unit,
    versionLabel: String?,
    pending: PackUpdateStatus.Pending?,
    onOpenVersions: () -> Unit,
) {
    val s = strings(PackPageModule.ID)
    val art = rememberPackArt(pack)
    val bannerUrl = art.bannerUrl
    val bannerIsVideo = bannerUrl != null && isVideoUrl(bannerUrl)
    // The window's video, where a media module plays one: the banner opens in it.
    val showOverWindow = rememberScopedCommand(MediaKeys.ShowVideo)
    val (hueA, hueB) = decorativePair(pack.id)
    // Floated card treatment: the app's cards round via the cardCorner token,
    // and a full-bleed square banner read as a foreign element next to them.
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 8.dp, end = 16.dp)
            .height(if (compact) 88.dp else 196.dp)
            .clip(NxShapes.card),
    ) {
        // Pixel-art base -> real banner -> scrim, same layering as the cards.
        Box(Modifier.fillMaxSize().pixelArtBackground(pack.id, hueA, hueB))
        if (bannerUrl != null) {
            if (bannerIsVideo) {
                BannerVideo(url = bannerUrl, modifier = Modifier.fillMaxSize())
            } else {
                AsyncImage(
                    model              = bannerUrl,
                    contentDescription = null,
                    contentScale       = ContentScale.Crop,
                    modifier           = Modifier.fillMaxSize(),
                )
            }
        }
        Box(Modifier.fillMaxSize().background(NxMedia.scrim.copy(alpha = if (bannerUrl != null) 0.5f else 0.4f)))

        val actions: @Composable () -> Unit = {
            Row {
                if (bannerIsVideo && showOverWindow != null) HeroAction(NxIcon.OpenInFull, s.text("videoFullscreen")) { showOverWindow(VideoShow(bannerUrl)) }
                HeroAction(NxIcon.FolderOpen, null, onOpenFolder)
                HeroAction(NxIcon.Settings, s.text("packCardSettings"), onOpenSettings)
            }
        }

        // Bottom row: avatar + name + chips, Play pinned to the end. Sheds the
        // hours, then the source chip, and collapses Play to an icon as the hero
        // narrows (right panel open / small window).
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val showPlaytime = maxWidth >= 560.dp
            val showSource   = maxWidth >= 460.dp
            val playIconOnly = maxWidth < 500.dp
            // Play beside the name left a phone held upright a name four letters wide, so it joins the top row.
            val playOnTop = !compact && maxWidth < PLAY_ON_TOP
            val play: @Composable () -> Unit = {
                // The pill walks the launch: Play -> wait (prepare/sync, inert)
                // -> Exit (stop the running game) -> Play again, and names the
                // reason when Play is not on offer. Failed falls back to Play --
                // the error toast carries the diagnosis.
                PlayButton(
                    label    = launchControl.label,
                    icon     = launchControl.icon,
                    tone     = launchControl.tone,
                    progress = launchControl.progress,
                    onClick  = launchControl.onClick,
                    ground   = PlayGround.Media,
                    iconOnly = playIconOnly,
                )
            }
            // Top row: folder + settings (end). Back lives in the top-bar breadcrumb
            // now, so the hero no longer draws its own arrow. A compact hero has one row,
            // and they sit in it beside Play.
            if (!compact) {
                Row(
                    modifier              = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment     = Alignment.CenterVertically,
                ) {
                    actions()
                    if (playOnTop) play()
                }
            }
            Row(
                modifier              = if (compact) {
                    Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)
                } else {
                    Modifier.fillMaxSize().padding(start = if (playOnTop) 16.dp else 24.dp, end = if (playOnTop) 16.dp else 24.dp, top = 52.dp, bottom = 20.dp)
                },
                verticalAlignment     = if (compact) Alignment.CenterVertically else Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
            ) {
                HeroAvatar(iconUrl = art.iconUrl, displayName = pack.displayName, hue = hueA, size = if (compact) 56.dp else 72.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
                    NxText(
                        text       = pack.displayName,
                        fontFamily = familyForText(pack.displayName),
                        style      = when {
                            compact   -> NxType.titleMedium
                            playOnTop -> NxType.titleLarge
                            else      -> NxType.headlineMedium
                        },
                        color      = NxMedia.ink,
                        fontWeight = FontWeight.Bold,
                        maxLines   = if (compact) 1 else 2,
                        overflow   = TextOverflow.Ellipsis,
                    )
                    // Wraps rather than squeezes: squeezed, a chip broke its words letter by letter.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement   = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                        maxLines              = if (compact) 1 else 2,
                    ) {
                        if (showSource) SourceChip(pack.packRef.origin)
                        pack.cachedManifest?.let { HeroChip(loaderMcLabel(it)) }
                        versionLabel?.let { HeroChip("v$it") }
                        pending?.let { p ->
                            val rollback = p.direction == UpdateDirection.Older
                            HeroUpdateBadge(
                                text     = if (rollback) s.text("packVersionRollbackBadge") else s.text("packVersionUpdateBadge"),
                                rollback = rollback,
                                onClick  = onOpenVersions,
                            )
                        }
                        if (showPlaytime && pack.playtimeSeconds > 0L) HeroChip(playtimeLabel(pack.playtimeSeconds, s))
                        HeroChip(lastPlayedShort(pack.lastPlayedEpochOrZero, s))
                    }
                }
                if (compact) actions()
                if (!playOnTop) play()
            }
        }
    }
}

/**
 * A looping, silent video behind the hero, with no controls: the media module's video widget drawn by its kind. Where
 * no media module brought it, nothing is drawn and the art under it stays.
 */
@Composable
private fun BannerVideo(url: String, modifier: Modifier) {
    val descriptor = LocalWidgetRegistry.current[MediaWidgets.Video] ?: return
    val banner = remember(url) {
        videoWidget("pack.page.banner", VideoEmbed(url = url, autoPlay = true, loop = true, sound = false, controls = false, fill = true))
    }
    Box(modifier) { descriptor.Render(banner) }
}

/** A round icon button over the hero's banner. It opens the settings sheet and the fullscreen video, so it marks itself for the focus to come back to. */
@Composable
internal fun HeroAction(icon: IconKey, contentDescription: String?, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.layerTrigger()) {
        Symbol(icon, contentDescription = contentDescription, tint = NxMedia.ink)
    }
}

/**
 * Compact pill tab strip, left-aligned -- Material's PrimaryTabRow read too big
 * and stretched. FlowRow (not Row) so a narrow content area (the right panel
 * eats width) wraps the trailing pills to a second line instead of clipping
 * Worlds / Logs off the right edge.
 *
 * The pills sit on a panel of their own, sized to them. Laid straight over the page,
 * an unselected pill was a faint wash on whatever the wallpaper had there, the same
 * reason the content toolbar has its panel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackTabBar(tabs: List<PackTab>, selected: PackTab, onSelect: (PackTab) -> Unit) {
    val s = strings(PackPageModule.ID)
    NxSurface(
        kind     = SurfaceKind.Panel,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        shape    = NxShapes.card,
    ) {
    FlowRow(
        modifier              = Modifier.padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement   = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEach { tab ->
            val active = tab == selected
            val fill = if (active) NxColor.lead() else NxColor.wash(NxInk.quiet, 0.12f)
            OnFill(fill) {
                val tint = if (active) NxColor.on(fill) else NxInk.quiet
                Row(
                    modifier = Modifier
                        .clip(NxShapes.control)
                        .background(fill)
                        .clickable { onSelect(tab) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Symbol(tab.icon, contentDescription = null, tint = tint, size = 16.dp)
                    // Steady, not a plain Text: the active tab is bold, bold is wider,
                    // and the strip used to re-lay itself out on every click -- the tab
                    // the user pressed moved, and so did the three beside it.
                    NxSteadyText(
                        text     = s.text(tab.label),
                        style    = NxType.labelLarge,
                        color    = tint,
                        maxLines = 1,
                        weight   = if (active) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun SourceChip(origin: PackOrigin) {
    val label = sourceName(origin)
    val fill = originColor(origin).copy(alpha = 0.9f)
    Box(
        modifier = Modifier
            .clip(NxShapes.tooltip)
            .background(fill)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        NxText(label, style = NxType.labelSmall, color = NxColor.on(fill), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HeroChip(text: String) {
    Box(
        modifier = Modifier
            .clip(NxShapes.tooltip)
            .background(NxMedia.scrim.copy(alpha = 0.4f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        NxText(text, style = NxType.labelSmall, color = NxMedia.ink.copy(alpha = 0.9f), maxLines = 1)
    }
}

@Composable
private fun HeroUpdateBadge(text: String, rollback: Boolean, onClick: () -> Unit) {
    val fill = if (rollback) NxColor.status(Status.Warning) else NxColor.lead()
    Box(
        modifier = Modifier
            .clip(NxShapes.tooltip)
            .background(fill)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        NxText(text, style = NxType.labelSmall, color = NxColor.on(fill), fontWeight = FontWeight.Bold)
    }
}

private fun loaderMcLabel(m: CachedManifestSnapshot): String {
    val loader = m.loaderName
        .takeIf { it.isNotBlank() && !it.equals("vanilla", ignoreCase = true) }
        ?.let(::loaderLabel)
    return listOfNotNull(loader, m.minecraftVersion).joinToString(" ")
}

private fun playtimeLabel(seconds: Long, s: Strings): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) s.text("packPlaytimeHours", hours) else s.text("packPlaytimeMinutes", minutes)
}

private fun lastPlayedShort(epoch: Long, s: Strings): String {
    if (epoch <= 0L) return s.text("packCardNeverPlayed")
    val dur = Duration.between(Instant.ofEpochSecond(epoch), Instant.now())
    return when {
        dur.toMinutes() < 1  -> s.text("packCardPlayedJustNow")
        dur.toHours()   < 1  -> s.text("packCardPlayedMinutesAgo", dur.toMinutes())
        dur.toDays()    < 1  -> s.text("packCardPlayedHoursAgo", dur.toHours())
        dur.toDays()    < 14 -> s.text("packCardPlayedDaysAgo", dur.toDays())
        else                 -> s.text("packCardPlayedLongAgo")
    }
}

@Composable
private fun HeroAvatar(iconUrl: String?, displayName: String, hue: Color, size: Dp) {
    val initials = displayName
        .split(' ', '-', '_')
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "?" }
    SubcomposeAsyncImage(
        model              = iconUrl,
        contentDescription = null,
        contentScale       = ContentScale.Crop,
        modifier           = Modifier.size(size).clip(RoundedCornerShape(14.dp)),
        loading            = { Box(Modifier.fillMaxSize().background(hue)) },
        error              = {
            Box(Modifier.fillMaxSize().background(hue), contentAlignment = Alignment.Center) {
                NxText(initials, color = Color.White, style = NxType.titleLarge, fontWeight = FontWeight.Bold)
            }
        },
    )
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

/** Below this height the hero gives up its banner space. */
private val LOW_WINDOW = 480.dp
private val PLAY_ON_TOP = 420.dp
