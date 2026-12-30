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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import dev.hivens.look.stroke.api.Stroke
import dev.hivens.look.stroke.api.stroke
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.ui.kit.importFailureText
import dev.hivens.packs.api.CreatePackRequest
import dev.hivens.packs.api.ImportPackRequest
import dev.hivens.packs.api.InstallStatus
import dev.hivens.packs.api.InstallView
import dev.hivens.packs.api.PackArchive
import dev.hivens.packs.api.PackKeys
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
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
import dev.hivens.filepicker.api.FileRequest
import dev.hivens.filepicker.api.PickedFile
import dev.hivens.filepicker.api.FilePickerKeys
import dev.hivens.filepicker.api.pickFiles
import java.io.InputStream
import java.nio.file.Paths
import java.util.UUID
import kotlinx.coroutines.launch

/**
 * The tile that adds a pack: one found in the catalogue, one made from nothing, one out of a file. The packs module makes
 * the last two, so leaving the page does not stop them. One that ends while the page is still open is opened.
 */
@Composable
internal fun AddPackTile(width: Dp, height: Dp) {
    val s = strings(LibraryPageModule.ID)
    val show = rememberScopedCommand(PagesKeys.Show) ?: {}
    val pick = rememberScopedCommand(FilePickerKeys.Pick)
    val create = rememberScopedCommand(PackKeys.CreatePack)
    val import = rememberScopedCommand(PackKeys.ImportPack)
    val endings = rememberScopedSource(PackKeys.FileEndings).valueOrNull().orEmpty()
    val installs by rememberUpdatedState(rememberScopedSource(PackKeys.Installs).valueOrNull().orEmpty())
    val scope = rememberCoroutineScope()
    var naming by remember { mutableStateOf(false) }
    val created = remember { mutableStateListOf<String>() }
    val imported = remember { mutableStateListOf<String>() }
    val creating = rememberAdding(created) { show(PackPage.show(it)) }
    val importing = rememberAdding(imported) { show(PackPage.show(it)) }

    fun startImport() {
        val picker = pick ?: return
        scope.launch {
            val request = FileRequest(title = s.text("browseImport"), extensions = endings)
            val picked = pickFiles(picker, request).getOrNull()?.firstOrNull() ?: return@launch
            // The whole path, so a file picked again while it is imported is that import, and two of one name are two. A
            // file with no path, a phone's, has nothing to know a second pick of it by.
            val file = picked.path?.let { "import:${Paths.get(it).toAbsolutePath().normalize()}#" } ?: "import:#"
            val running = installs.values.firstOrNull { picked.path != null && it.key.startsWith(file) && it.status is InstallStatus.Running }
            val key = running?.key ?: "$file${UUID.randomUUID()}"
            if (key !in imported) imported += key
            if (running == null) import?.invoke(ImportPackRequest(key, PickedArchive(picked)))
        }
    }

    Column(
        Modifier.size(width, height).clip(NxShapes.card).background(NxColor.wash(NxInk.main, 0.06f)).stroke(Stroke.placeholder, NxInk.line, NxShapes.card),
    ) {
        AddRow(NxIcon.Search, s.text("libraryFindInCatalogue"), Modifier.weight(1f)) { show(Show(BrowsePage.Screen)) }
        AddRow(NxIcon.Add, s.text("libraryNewLocalPack"), Modifier.weight(1f), creating) { naming = true }
        AddRow(NxIcon.Download, s.text("libraryImportPack"), Modifier.weight(1f), importing, enabled = pick != null && endings.isNotEmpty()) { startImport() }
    }

    if (naming) {
        NewLocalPackDialog(
            onDismiss = { naming = false },
            onCreate = { name, mc, loader, loaderVersion ->
                naming = false
                val key = "create:${UUID.randomUUID()}"
                created += key
                create?.invoke(CreatePackRequest(key, name, mc, loader, loaderVersion))
            },
        )
    }
}

/** A picked file as the packs module takes one. */
private class PickedArchive(private val picked: PickedFile) : PackArchive {
    override val name: String get() = picked.name
    override val path: String? get() = picked.path
    override fun openStream(): InputStream = picked.openStream()
}

/** Where the packs being added one way stand: some under way, or one [failed] until somebody has seen it. */
private class Adding(val running: Boolean, val failed: InstallStatus.Failed?, val dismiss: () -> Unit)

/** Follows the packs added under [keys]. One that is there is handed to [onAdded], and one that ended leaves the list. */
@Composable
private fun rememberAdding(keys: MutableList<String>, onAdded: (id: String) -> Unit): Adding {
    val installs = rememberScopedSource(PackKeys.Installs).valueOrNull().orEmpty()
    val forget = rememberScopedCommand(PackKeys.DismissInstall) ?: {}
    val asked = keys.mapNotNull { installs[it] }
    fun over(install: InstallView) {
        forget(install.key)
        keys -= install.key
    }
    val ended = asked.filter { it.status is InstallStatus.Succeeded || it.status == InstallStatus.Cancelled }
    LaunchedEffect(ended) {
        ended.forEach { install ->
            over(install)
            (install.status as? InstallStatus.Succeeded)?.let { onAdded(it.packId) }
        }
    }
    val failed = asked.firstOrNull { it.status is InstallStatus.Failed }
    return Adding(
        running = asked.any { it.status is InstallStatus.Running },
        failed = failed?.status as? InstallStatus.Failed,
        dismiss = { failed?.let(::over) },
    )
}

/** One way to add a pack. What went wrong with it is said in its place until it is pressed. */
@Composable
private fun AddRow(icon: IconKey, label: String, modifier: Modifier, adding: Adding? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val failed = adding?.failed
    Row(
        modifier.fillMaxWidth()
            .background(if (hovered && enabled) NxColor.wash(NxInk.main, 0.1f) else Color.Transparent)
            .hoverable(interaction)
            .layerTrigger()
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = if (failed != null) adding.dismiss else onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            when {
                adding?.running == true -> NxSpinner(color = NxInk.main, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                else -> Symbol(if (failed == null) icon else NxIcon.Warning, contentDescription = null, tint = if (enabled) NxInk.main else NxInk.quiet, size = 26.dp)
            }
        }
        NxText(
            if (failed == null) label else importFailureText(failed.refusedLoader, failed.archive),
            fontSize = if (failed == null) 17.sp else 14.sp,
            color = if (enabled) NxInk.main else NxInk.quiet,
            maxLines = if (failed == null) 1 else 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
