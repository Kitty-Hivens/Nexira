package dev.hivens.editor.presets

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.hivens.editor.editorStrings
import dev.hivens.ui.nx.NxBasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxDialog
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.surface.NxCard
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("PresetManagerPanel")

// Modal preset manager. Reached through the "Presets" chip on the edit-mode pill.
// Lists the saved presets with Apply, Export and Delete per row, and a "Save the
// current interface as..." field at the top. A preset is the whole interface.
@Composable
fun PresetManagerPanel(
    visible: Boolean,
    onDismiss: () -> Unit,
    onSaveCurrent: suspend (String) -> Unit,
    onLoad: (PresetMeta) -> Unit,
    onDelete: suspend (PresetMeta) -> Unit,
    onExport: (PresetMeta) -> Unit,
    listProvider: () -> List<PresetMeta>,
) {
    if (!visible) return

    val s = editorStrings()
    val scope = rememberCoroutineScope()
    var presets by remember(visible) { mutableStateOf(emptyList<PresetMeta>()) }
    var newName by remember(visible) { mutableStateOf("") }
    var writeFailed by remember(visible) { mutableStateOf(false) }
    // A save, a delete or the listing, with a failure said in the dialog. They run
    // on this composition's scope, where an exception nothing catches restarts the
    // shell, as the file pickers' own guard explains: a full disk or a read-only
    // profile took the edit session down with it.
    fun guarded(action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
                writeFailed = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Preset storage failed", e)
                writeFailed = true
            }
        }
    }
    // Init empty + load off the UI thread: listProvider() is a directory scan and
    // ran twice before (once here during composition, once in the effect).
    LaunchedEffect(Unit) { guarded { presets = withContext(Dispatchers.IO) { listProvider() } } }

    NxDialog(onDismissRequest = onDismiss, defaultWidth = false, paneTitle = s.text("editorPresetsTitle")) {
        NxSurface(
            kind     = SurfaceKind.Dialog,
            shape    = NxShapes.sheet,
            shadowDp = 18f,
            modifier = Modifier
                .width(520.dp)
                .height(620.dp),
        ) {
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                // Header
                Row(
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier              = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Symbol(icon = NxIcon.Inventory2,
                            contentDescription = null,
                            tint               = NxColor.lead(),
                            modifier           = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        NxText(
                            text       = s.text("editorPresetsTitle"),
                            style      = NxType.titleMedium,
                            color      = NxInk.main,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Symbol(NxIcon.Close, contentDescription = s.text("editorClose"),
                             tint = NxInk.quiet)
                    }
                }
                Spacer(Modifier.height(4.dp))
                NxText(
                    text  = s.text("editorPresetsIntro"),
                    style = NxType.bodySmall,
                    color = NxInk.quiet,
                )

                Spacer(Modifier.height(16.dp))

                // Save row
                NxSurface(
                    kind     = SurfaceKind.Field,
                    shape    = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        NxBasicTextField(
                            value         = newName,
                            onValueChange = { newName = it },
                            singleLine    = true,
                            textStyle     = NxType.bodyMedium.copy(
                                color = NxInk.main,
                            ),
                            cursorBrush   = SolidColor(NxColor.lead()),
                            modifier      = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (newName.isEmpty()) {
                                    NxText(
                                        text  = s.text("editorPresetNamePlaceholder"),
                                        color = NxInk.quiet,
                                        style = NxType.bodyMedium,
                                    )
                                }
                                inner()
                            },
                        )
                        Spacer(Modifier.width(10.dp))
                        NxButton(
                            label   = s.text("editorSave"),
                            onClick = {
                                val n = newName.trim()
                                if (n.isNotEmpty()) {
                                    guarded {
                                        onSaveCurrent(n)
                                        newName = ""
                                        // Reload AFTER the write lands (and off the UI
                                        // thread): listing before the suspend save
                                        // completed showed a stale set missing the
                                        // just-saved preset.
                                        presets = withContext(Dispatchers.IO) { listProvider() }
                                    }
                                }
                            },
                            icon    = NxIcon.Save,
                            enabled = newName.isNotBlank(),
                            compact = true,
                        )
                    }
                }

                if (writeFailed) {
                    Spacer(Modifier.height(8.dp))
                    NxText(
                        text  = s.text("editorPresetWriteFailed"),
                        style = NxType.bodySmall,
                        color = NxColor.status(Status.Error),
                    )
                }

                Spacer(Modifier.height(16.dp))

                LazyColumn(
                    modifier            = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "saved-header") { SectionLabel(s.text("editorPresetsSaved", presets.size)) }
                    if (presets.isEmpty()) {
                        item(key = "saved-empty") {
                            NxSurface(
                                kind     = SurfaceKind.Panel,
                                shape    = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(96.dp),
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    NxText(
                                        text  = s.text("editorPresetsEmpty"),
                                        style = NxType.bodySmall,
                                        color = NxInk.quiet,
                                    )
                                }
                            }
                        }
                    } else {
                        // By file: two files can carry one name, see PresetRepository.load.
                        items(items = presets, key = { it.sourcePath.toString() }) { meta ->
                            PresetRow(
                                meta     = meta,
                                onLoad   = { onLoad(meta) },
                                onDelete = {
                                    guarded {
                                        onDelete(meta)
                                        presets = withContext(Dispatchers.IO) { listProvider() }
                                    }
                                },
                                onExport = { onExport(meta) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    NxText(
        text       = text,
        style      = NxType.labelMedium,
        color      = NxInk.quiet,
        fontWeight = FontWeight.Medium,
        modifier   = Modifier.padding(bottom = 2.dp),
    )
}

@Composable
private fun PresetRow(
    meta: PresetMeta,
    onLoad: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
) {
    val s = editorStrings()
    NxCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                NxText(
                    text       = if (meta.name == PresetRepository.FOUND) s.text("editorPresetFound") else meta.name,
                    style      = NxType.bodyLarge,
                    color      = NxInk.main,
                    fontWeight = FontWeight.SemiBold,
                    maxLines   = 1,
                    overflow   = TextOverflow.Ellipsis,
                )
                NxText(
                    text       = formatTime(meta.createdAt),
                    style      = NxType.labelSmall,
                    color      = NxInk.quiet,
                    fontFamily = NxType.mono,
                )
                // Its arrangement is in a form nothing reads now, so it can be kept, sent on or deleted, not applied.
                if (meta.older) {
                    NxText(
                        text  = s.text("editorPresetOlder"),
                        style = NxType.bodySmall,
                        color = NxInk.quiet,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            NxButton(label = s.text("editorApply"), onClick = onLoad, enabled = !meta.older, compact = true)
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onExport, modifier = Modifier.size(36.dp)) {
                Symbol(icon = NxIcon.Upload,
                    contentDescription = s.text("editorExport"),
                    tint               = NxInk.quiet,
                    modifier           = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Symbol(icon = NxIcon.Delete,
                    contentDescription = s.text("editorDelete"),
                    tint               = NxColor.status(Status.Error),
                    modifier           = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun formatTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMs))
}
