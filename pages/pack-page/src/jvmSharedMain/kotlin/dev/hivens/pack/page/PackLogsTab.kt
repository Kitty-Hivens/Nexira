package dev.hivens.pack.page

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.console.api.LogEntry
import dev.hivens.console.page.ConsoleContent
import dev.hivens.console.page.ConsoleSource
import dev.hivens.i18n.api.strings
import dev.hivens.scope.rememberCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.rememberSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.CenteredProgress
import dev.hivens.ui.nx.NxChoiceDivider
import dev.hivens.ui.nx.NxChoiceItem
import dev.hivens.ui.nx.NxChoiceMenu
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import java.io.File
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
internal fun PackLogsTab(packId: String, instanceDir: Path) {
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

    val picker: @Composable () -> Unit = {
        LogSessionPicker(
            files           = logFiles,
            selectedFile    = selectedFile,
            onSelectGeneral = { selectedFile = null },
            onSelectFile    = { selectedFile = it },
        )
    }

    // On the plane the tab host draws, which is solid: dense monospace needs a ground it
    // is read against, which a tint over the wallpaper could never promise.
    if (source == null) {
        // A file is selected but still reading: a spinner rather than a blank pane, with
        // the choice still there to leave it by.
        Column(Modifier.fillMaxSize().padding(vertical = 12.dp)) {
            picker()
            CenteredProgress(Modifier.weight(1f).fillMaxWidth())
        }
    } else {
        ConsoleContent(
            settings = consoleSettings,
            onSettingsChange = updateConsoleSettings,
            gameConsole = gameConsole,
            source = source,
            lead = picker,
        )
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
internal fun LogSessionPicker(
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
        NxColor.wash(NxInk.main, if (hovered || open || shown) 0.14f else 0.06f),
        animationSpec = Motion.tap.of(),
        label = "logPickerWash",
    )

    Box {
        Row(
            modifier = Modifier
                .clip(NxShapes.capsule)
                .background(wash)
                .hoverable(interaction)
                .layerTrigger()
                .clickable(interactionSource = interaction, indication = null) { open = true }
                .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            NxText(
                text       = selectedFile?.name ?: s.text("consoleSessionLive"),
                // The sign after it is measured first, or a long name leaves it no room on a phone.
                modifier   = Modifier.weight(1f, fill = false).widthIn(max = 320.dp),
                style      = NxType.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color      = NxInk.main,
                maxLines   = 1,
                overflow   = TextOverflow.Ellipsis,
            )
            Symbol(
                icon               = NxIcon.ExpandMore,
                contentDescription = s.text("consoleSessionPickerLabel", selectedFile?.name ?: s.text("consoleSessionLive")),
                tint               = NxInk.quiet,
                modifier           = Modifier.size(22.dp).rotate(turn),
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
