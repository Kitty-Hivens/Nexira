package dev.hivens.pack.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.SessionState
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.i18n.api.strings
import dev.hivens.pack.page.api.PackPageKeys
import dev.hivens.pack.page.content.ContentTabPane
import dev.hivens.pack.page.content.ContentVersionsOverlay
import dev.hivens.pack.page.content.rememberContentTabState
import dev.hivens.pack.page.settings.PackSettingsCategory
import dev.hivens.pack.page.settings.PackSettingsSheet
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.packs.api.PackInstance
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.nx.CalloutBanner
import dev.hivens.ui.nx.CalloutTone
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.worlds.api.WorldsWidgets
import dev.hivens.worlds.api.packWorldsWidget
import kotlinx.coroutines.launch

/**
 * An installed pack's page. [PackDetailState] resolves the pack from its id, which is what the page is opened with, and
 * this makes its parts ([PackPageParts]) and draws them in the style the person chose. What covers the page, the
 * settings and the versions of a mod, is the page's own and the same in every style.
 *
 * The files and the logs are of the pack's own folder (`<dataDir>/instances/<instance.instanceDirName>`), and the content
 * takes [PackInstance.packRef] to read the source's manifest on each open.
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
    val installed = state.pack ?: return
    val instanceDir = state.instanceDir ?: return

    // What draws the worlds is another module's, and without it there is no section for them.
    val worlds = LocalWidgetRegistry.current[WorldsWidgets.Pack]
    val offered = PackSection.entries.filter { it != PackSection.Worlds || worlds != null }
    var picked by rememberSaveable(installed.id) { mutableStateOf(PackSection.Content) }
    val shown = picked.takeIf { it in offered } ?: PackSection.Content

    // Which section the sheet opens on. The gear opens it at the top; a locked
    // content row opens it where detaching is, since that is what its menu offers.
    val settings = rememberSettingsPanel(installed.id, initialShowSettings, initialSettingsSection)
    // Owned here rather than inside the tab, because one thing it holds -- the
    // version picker -- is a modal over the whole screen, and a modal drawn
    // inside a tab body is sized and clipped by that body.
    val contentState = rememberContentTabState(installed)
    // The same decision the home widgets make: whether this pack can be played, and
    // when not, why not in words the control can show.
    val launchControl = rememberLaunchControl(installed.id, installed.instanceDirName, appState)
    // A tab body is disposed when another is selected, so an expanded file
    // tree, a selected file and every scroll position in it were gone by the
    // time the reader came back one click later.
    val retention = rememberSaveableStateHolder()

    val parts = object : PackPageParts {
        override val pack = installed
        override val launch = launchControl
        override val sections = offered
        override val section = shown
        override fun show(section: PackSection) { picked = section }
        override fun openSettings() { settings.section = null; settings.open = true }
        override fun openFolder() = state.openFolder()

        @Composable
        override fun Note(modifier: Modifier) {
            // An import that could not fetch every file reads as an empty success without it.
            if (pack.notes.isNotBlank()) CalloutBanner(body = pack.notes, tone = CalloutTone.Info, modifier = modifier, onDismiss = state::dismissNotes)
        }

        @Composable
        override fun Section(modifier: Modifier) = SwitchingSection(shown, retention, modifier) { drawn ->
            when (drawn) {
                PackSection.Content -> ContentTabPane(
                    instance = pack,
                    state = contentState,
                    onOpenProject = onOpenProject,
                    onFindProjects = onFindProjects,
                    onOpenPackSettings = {
                        settings.section = PackSettingsCategory.Data
                        settings.open = true
                    },
                )
                PackSection.Files -> FileBrowserPane(rootDir = instanceDir)
                PackSection.Worlds -> worlds?.Render(remember(pack.id) { packWorldsWidget("pack.page.worlds", pack.id) })
                PackSection.Logs -> PackLogsTab(packId = pack.id, instanceDir = instanceDir)
            }
        }
    }
    val style = rememberScopedSource(PackPageKeys.Styles).valueOrNull()?.drawn
    val drawn = style?.let { LocalWidgetRegistry.current[it.kind] }
    CompositionLocalProvider(LocalPackPageParts provides parts) {
        if (style != null && drawn != null) drawn.Render(remember(style.kind) { WidgetInstance(style.kind, "pack.page.style") })
        else StagePage(parts)
    }

    // Above the tabs: it covers the screen.
    ContentVersionsOverlay(instance = installed, state = contentState)

    // A sheet over the whole window, so it is mounted here only for its state: where
    // it draws is not this screen's bounds.
    if (settings.open) {
        PackSettingsSheet(
            pack            = installed,
            instanceDir     = instanceDir,
            onDismiss       = { settings.open = false },
            onOpenVersions  = onOpenVersions,
            initialCategory = settings.section,
        )
    }
}

/**
 * The section [current], the one before it leaving quickly and this one fading in after it. Cut, a body that fills itself
 * in after its first frame (a file tree listed off-thread, worlds scanned) showed as a run of jumps, and a plain crossfade
 * left both bodies half clear at once, which doubles every line of print on them at the midpoint.
 */
@Composable
private fun SwitchingSection(current: PackSection, retention: SaveableStateHolder, modifier: Modifier, body: @Composable (PackSection) -> Unit) {
    val leave = Motion.tap
    val arrive = Motion.fade
    AnimatedContent(
        targetState    = current,
        modifier       = modifier,
        transitionSpec = { fadeIn(arrive.of(delayMs = leave.durationMs / 2)) togetherWith fadeOut(leave.of()) },
        label          = "packSection",
    ) { shown -> retention.SaveableStateProvider(shown) { body(shown) } }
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
