package dev.hivens.library.page

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.i18n.api.strings
import dev.hivens.launcher.InstallPhase
import dev.hivens.look.stroke.api.Stroke
import dev.hivens.look.stroke.api.stroke
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.ui.kit.importFailureText
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.widget.api.FileRequest
import dev.hivens.widget.api.PickedCopies
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.pickFiles
import java.io.IOException
import java.nio.file.Paths
import java.util.UUID
import kotlinx.coroutines.launch

/**
 * The tile that adds a pack: one found in the catalogue, one made from nothing, one out of a file. The last two run on
 * the app's scope through the install service, so leaving the page does not stop them, and open the pack once it is there.
 */
@Composable
internal fun AddPackTile(width: Dp, height: Dp) {
    val s = strings(LibraryPageModule.ID)
    val show = rememberScopedCommand(PagesKeys.Show) ?: {}
    val pick = rememberScopedCommand(WindowKeys.PickFiles)
    val engine = libraryEngine()
    val scope = rememberCoroutineScope()
    val copies = remember(engine) { PickedCopies.scratch(engine.paths.dataDir) }
    var naming by remember { mutableStateOf(false) }
    var createKey by rememberSaveable { mutableStateOf<String?>(null) }
    var importKey by rememberSaveable { mutableStateOf<String?>(null) }
    val create = rememberAdding(createKey, onOver = { createKey = null }, onAdded = { show(PackPage.show(it)) })
    val import = rememberAdding(importKey, onOver = { importKey = null }, onAdded = { show(PackPage.show(it)) })

    fun startImport() {
        val picker = pick ?: return
        scope.launch {
            val request = FileRequest(title = s.text("browseImport"), extensions = listOf("mrpack", "zip"))
            val picked = pickFiles(picker, request).getOrNull()?.firstOrNull() ?: return@launch
            // Keyed on the whole path, for the reason a create gets its own key: keyed
            // on the name, a second `pack.mrpack` from another folder, picked while the
            // first was still unpacking, was dropped without a word. The same file
            // picked twice is still one import. A file with no path, a phone's, has
            // nothing to know a second pick of it by, so each pick is an import of its own.
            val key = picked.path?.let { "import:${Paths.get(it).toAbsolutePath().normalize()}" } ?: "import:${UUID.randomUUID()}"
            // The copy is made inside the import, on the app's scope, so leaving the
            // page does not drop it halfway, and it goes once the import is over.
            importKey = engine.installs.run(key = key, title = picked.name) { reserve, progress ->
                val local = copies.onDisk(listOf(picked))
                try {
                    val file = local.paths.firstOrNull() ?: throw IOException("${picked.name} could not be read")
                    engine.imports.import(file, reserve, progress)
                } finally {
                    local.discard()
                }
            }
        }
    }

    Column(
        Modifier.size(width, height).clip(NxShapes.card).background(NxColor.wash(NxInk.main, 0.06f)).stroke(Stroke.placeholder, NxInk.line, NxShapes.card),
    ) {
        AddRow(NxIcon.Search, s.text("libraryFindInCatalogue"), Modifier.weight(1f)) { show(Show(BrowsePage.Screen)) }
        AddRow(NxIcon.Add, s.text("libraryNewLocalPack"), Modifier.weight(1f), create) { naming = true }
        AddRow(NxIcon.Download, s.text("libraryImportPack"), Modifier.weight(1f), import, enabled = pick != null) { startImport() }
    }

    if (naming) {
        NewLocalPackDialog(
            onDismiss = { naming = false },
            onCreate = { name, mc, loader, loaderVersion ->
                naming = false
                // Its own key per create: keyed on the name, a second pack of the same name
                // started while the first ran was a silent no-op after the dialog had closed.
                createKey = engine.installs.run(key = "create:${UUID.randomUUID()}", title = name) { reserve, progress ->
                    engine.creator.create(name, mc, loader, loaderVersion, reserve, progress)
                }
            },
        )
    }
}

/** Where a pack being added stands: under way, or [failed] until somebody has seen it. */
private class Adding(val running: Boolean, val failed: InstallPhase.Failed?, val dismiss: () -> Unit)

/** Follows the job [key], null for none: a pack that is there is handed to [onAdded], and a job that ended is let go of. */
@Composable
private fun rememberAdding(key: String?, onOver: () -> Unit, onAdded: (id: String) -> Unit): Adding? {
    val installs = libraryEngine().installs
    val all by installs.installs.collectAsState()
    val phase = key?.let { all[it] }?.phase
    LaunchedEffect(key, phase) {
        if (key == null) return@LaunchedEffect
        when (phase) {
            is InstallPhase.Succeeded -> { installs.dismiss(key); onOver(); onAdded(phase.instanceId) }
            // The person stopped it, and there is nothing left to say about it.
            InstallPhase.Cancelled -> { installs.dismiss(key); onOver() }
            is InstallPhase.Running, is InstallPhase.Failed, null -> Unit
        }
    }
    if (key == null || phase == null) return null
    return Adding(phase is InstallPhase.Running, phase as? InstallPhase.Failed) { installs.dismiss(key); onOver() }
}

/** One way to add a pack. While it runs it waits, and what went wrong with it is said in its place until it is pressed. */
@Composable
private fun AddRow(icon: IconKey, label: String, modifier: Modifier, adding: Adding? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val failed = adding?.failed
    val ready = enabled && adding?.running != true
    Row(
        modifier.fillMaxWidth()
            .background(if (hovered && ready) NxColor.wash(NxInk.main, 0.1f) else Color.Transparent)
            .hoverable(interaction)
            .layerTrigger()
            .clickable(interactionSource = interaction, indication = null, enabled = ready, onClick = if (failed != null) adding.dismiss else onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            when {
                adding?.running == true -> NxSpinner(color = NxInk.main, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                else -> Symbol(if (failed == null) icon else NxIcon.Warning, contentDescription = null, tint = if (ready) NxInk.main else NxInk.quiet, size = 26.dp)
            }
        }
        NxText(
            if (failed == null) label else importFailureText(failed.refusedLoader, failed.archive),
            fontSize = if (failed == null) 17.sp else 14.sp,
            color = if (ready) NxInk.main else NxInk.quiet,
            maxLines = if (failed == null) 1 else 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
