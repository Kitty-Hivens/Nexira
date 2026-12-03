package dev.hivens.editor.props

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.Strings
import dev.hivens.editor.editorStrings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxSwitch
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.ui.puppet.PuppetToggle
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Status
import dev.hivens.widget.api.ModuleEntry
import dev.hivens.widget.api.ModuleList
import dev.hivens.widget.api.nameOf
import dev.hivens.widget.api.SystemKeys
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.model.ModuleWait
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The widget modules, and the switches that change them while the launcher runs.
 *
 * Every line is one module or one jar: loaded with how many widgets it brought and
 * which modules stop with it, waiting for what it requires, switched off (and why,
 * when it crashed), refused (and why), or gone from the folder with its widgets
 * still kept. Nothing is refused to the person: a module others require can be
 * switched off, and they wait until it is back. Reading the folder again picks up a jar
 * added, replaced or taken away, without a restart.
 */
@Composable
internal fun WidgetModulesPanel(
    visible: Boolean,
    modules: ModuleList,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = editorStrings()
    val entries by modules.entries.collectAsState()
    val scope = rememberCoroutineScope()
    val openFolder = rememberScopedCommand(SystemKeys.OpenFolder)
    // Off the UI thread: a scan opens and copies jars.
    fun inBackground(work: () -> Unit) {
        scope.launch { withContext(Dispatchers.IO) { work() } }
    }
    EditorSidePanel(visible = visible, title = s.text("modulesTitle"), icon = NxIcon.Folder, onDismiss = onDismiss, modifier = modifier) {
        if (entries.isEmpty()) {
            NxText(s.text("modulesEmpty"), style = NxType.bodySmall, color = NxInk.quiet)
        }
        entries.forEach { entry ->
            NxSurface(SurfaceKind.Field, Modifier.fillMaxWidth(), shape = NxShapes.card) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (entry) {
                        is ModuleEntry.Loaded -> {
                            ModuleHeader(entry.name, on = true) { inBackground { modules.setEnabled(entry.id, false) } }
                            PuppetToggle("modules.${entry.id}", true) { on -> inBackground { modules.setEnabled(entry.id, on) } }
                            Detail(s.text("moduleWidgets", entry.kinds))
                            if (entry.contributions > 0) Detail(s.text("moduleContributions", entry.contributions))
                            if (entry.stops.isNotEmpty()) Detail(s.text("moduleStops", entry.stops.joinToString(", ")))
                            Detail(entry.file.fileName.toString())
                        }
                        is ModuleEntry.Waiting -> {
                            ModuleHeader(entry.name, on = true) { inBackground { modules.setEnabled(entry.id, false) } }
                            PuppetToggle("modules.${entry.id}", true) { on -> inBackground { modules.setEnabled(entry.id, on) } }
                            entry.reasons.forEach { reason ->
                                NxText(
                                    words(s, reason, entries::nameOf),
                                    style = NxType.bodySmall,
                                    color = NxColor.status(Status.Warning),
                                )
                            }
                            entry.reasons.filterIsInstance<ModuleWait.Off>().map { it.module }.distinct().forEach { id ->
                                NxButton(
                                    label   = s.text("moduleSwitchOn", entries.nameOf(id)),
                                    onClick = { inBackground { modules.setEnabled(id, true) } },
                                    style   = NxButtonStyle.Secondary,
                                    compact = true,
                                )
                                PuppetClick("modules.switchOn.$id") { inBackground { modules.setEnabled(id, true) } }
                            }
                        }
                        is ModuleEntry.Off -> {
                            ModuleHeader(entry.name, on = false) { inBackground { modules.setEnabled(entry.id, true) } }
                            PuppetToggle("modules.${entry.id}", false) { on -> inBackground { modules.setEnabled(entry.id, on) } }
                            if (entry.crash != null) {
                                NxText(
                                    s.text("moduleOffAfterCrash", entry.crash),
                                    style = NxType.bodySmall,
                                    color = NxColor.status(Status.Warning),
                                )
                            } else {
                                Detail(s.text("moduleOff"))
                            }
                        }
                        is ModuleEntry.Refused -> {
                            NxText(entry.file.fileName.toString(), color = NxInk.main, fontWeight = FontWeight.SemiBold)
                            NxText(
                                s.text("moduleRefused", entry.reason),
                                style = NxType.bodySmall,
                                color = NxColor.status(Status.Error),
                            )
                        }
                        is ModuleEntry.Gone -> {
                            NxText(entry.id, color = NxInk.main, fontWeight = FontWeight.SemiBold)
                            Detail(s.text("moduleGone"))
                            NxButton(
                                label   = s.text("moduleForget"),
                                onClick = { inBackground { modules.forget(entry.id) } },
                                style   = NxButtonStyle.Secondary,
                                compact = true,
                            )
                            PuppetClick("modules.forget.${entry.id}") { inBackground { modules.forget(entry.id) } }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        NxButton(
            label    = s.text("modulesReload"),
            onClick  = { inBackground { modules.reload() } },
            icon     = NxIcon.Refresh,
            modifier = Modifier.fillMaxWidth(),
        )
        PuppetClick("modules.reload") { inBackground { modules.reload() } }
        NxButton(
            label    = s.text("modulesOpenFolder"),
            onClick  = {
                if (openFolder != null) inBackground { openFolder(modules.folder.toString()) }
            },
            enabled  = openFolder != null,
            style    = NxButtonStyle.Secondary,
            icon     = NxIcon.FolderOpen,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Why a module waits, in the person's words, each module by the name the list gives it. */
internal fun words(s: Strings, reason: ModuleWait, nameOf: (id: String) -> String): String = when (reason) {
    is ModuleWait.Missing -> s.text("moduleWaitsMissing", reason.name, reason.needed.toString())
    is ModuleWait.OtherVersion -> s.text("moduleWaitsVersion", reason.name, reason.needed.toString(), reason.here.toString())
    is ModuleWait.Off -> s.text("moduleWaitsOff", nameOf(reason.module))
    is ModuleWait.Stopped -> s.text("moduleWaitsStopped", nameOf(reason.module))
    is ModuleWait.Cycle -> s.text("moduleWaitsCycle", reason.modules.joinToString(", ", transform = nameOf))
}

@Composable
private fun ModuleHeader(name: String, on: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NxText(name, color = NxInk.main, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        NxSwitch(checked = on, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun Detail(text: String) {
    NxText(text, style = NxType.bodySmall, color = NxInk.quiet)
}
