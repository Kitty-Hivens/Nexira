package dev.hivens.library.page

import dev.hivens.pack.ui.kit.noLoaderLabel
import dev.hivens.pack.ui.kit.rememberLoaderChoices
import dev.hivens.pack.ui.kit.LoaderPicker
import dev.hivens.pack.ui.kit.loaderNeedsVersion
import dev.hivens.ui.nx.NxFab
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.nx.ContentInset
import dev.hivens.ui.nx.ContentMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.launcher.InstallPhase
import dev.hivens.launcher.PackInstallService
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxChoiceFooterItem
import dev.hivens.ui.nx.NxChoiceItem
import dev.hivens.ui.nx.NxChoiceMenu
import dev.hivens.ui.nx.NxContextMenu
import dev.hivens.ui.nx.NxDialog
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.press.clickable
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.ui.puppet.PuppetField
import dev.hivens.ui.puppet.PuppetScreen
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.widget.api.PickedCopies
import dev.hivens.widget.api.FileRequest
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.pickFiles
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.Paths
import java.util.UUID
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

/**
 * Library = user's collection of installed packs. The bottom-right action opens
 * a menu: create a from-scratch local pack or import one from a local archive.
 * Both run through the app-scoped [PackInstallService] so a runtime download
 * survives the dialog closing, and both open the new instance when done -- a
 * created pack lands on its Content tab, where the Modrinth mod browser and
 * local-jar add fill it in.
 */
@Composable
fun LibraryScreen(
    instance: WidgetInstance,
    onOpenPack: (id: String) -> Unit,
) {
    PuppetScreen("Library")

    val s = strings(LibraryPageModule.ID)
    val engine = libraryEngine()
    val importService = engine.imports
    val installService = engine.installs
    val creator = engine.creator
    val dataDir = engine.paths.dataDir
    val copies = remember(dataDir) { PickedCopies.scratch(dataDir) }
    val scope = rememberCoroutineScope()

    var menuOpen by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var createKey by remember { mutableStateOf<String?>(null) }
    var importKey by remember { mutableStateOf<String?>(null) }

    val installs by installService.installs.collectAsState()
    val createSnap = createKey?.let { installs[it] }
    val creating = createSnap?.phase is InstallPhase.Running
    val createError = (createSnap?.phase as? InstallPhase.Failed)?.message
    val importSnap = importKey?.let { installs[it] }
    val importing = importSnap?.phase is InstallPhase.Running
    val importError = (importSnap?.phase as? InstallPhase.Failed)?.message

    // A finished create opens the new instance's detail (Content tab), then
    // evicts the snapshot.
    LaunchedEffect(createSnap?.phase) {
        val key = createKey ?: return@LaunchedEffect
        when (val phase = createSnap?.phase) {
            is InstallPhase.Succeeded -> {
                installService.dismiss(key)
                createKey = null
                onOpenPack(phase.instanceId)
            }
            // The user stopped it; there is nothing left to say about it.
            InstallPhase.Cancelled -> {
                installService.dismiss(key)
                createKey = null
            }
            else -> Unit
        }
    }

    // Same for a finished import, which now takes the same road.
    LaunchedEffect(importSnap?.phase) {
        val key = importKey ?: return@LaunchedEffect
        when (val phase = importSnap?.phase) {
            is InstallPhase.Succeeded -> {
                installService.dismiss(key)
                importKey = null
                onOpenPack(phase.instanceId)
            }
            InstallPhase.Cancelled -> {
                installService.dismiss(key)
                importKey = null
            }
            else -> Unit
        }
    }

    val pick = rememberScopedCommand(WindowKeys.PickFiles)

    // The picker is UI and stays on the composition; the unpacking does not. It ran
    // on rememberCoroutineScope, which is the screen's own scope, so leaving the
    // Library while a .mrpack was being extracted cancelled it mid-way and left a
    // half-written instance directory with nothing said about it -- and an import is
    // slow enough that clicking away is the ordinary thing to do. The file's own
    // KDoc already claimed both paths ran app-scoped; only create did.
    //
    // Going through the same service as create also gives the import the progress it
    // could always report: import() takes a progress lambda that no caller passed.
    fun startImport() {
        val pick = pick ?: return
        scope.launch {
            val request = FileRequest(title = s.text("browseImport"), extensions = listOf("mrpack", "zip"))
            val picked = pickFiles(pick, request).getOrNull()?.firstOrNull() ?: return@launch
            // Keyed on the whole path, for the reason a create gets its own key: keyed
            // on the name, a second `pack.mrpack` from another folder, picked while the
            // first was still unpacking, was dropped without a word. The same file
            // picked twice is still one import. A file with no path, a phone's, has
            // nothing to know a second pick of it by, so each pick is an import of its own.
            val key = picked.path?.let { "import:${Paths.get(it).toAbsolutePath().normalize()}" } ?: "import:${UUID.randomUUID()}"
            // The copy is made inside the import, on the app's scope, so leaving the
            // Library does not drop it halfway, and it goes once the import is over.
            importKey = installService.run(key = key, title = picked.name) { reserve, progress ->
                val local = copies.onDisk(listOf(picked))
                try {
                    val file = local.paths.firstOrNull() ?: throw IOException("${picked.name} could not be read")
                    importService.import(file, reserve, progress)
                } finally {
                    local.discard()
                }
            }
        }
    }

    fun startCreate(name: String, mc: String, loader: String?, loaderVersion: String) {
        showCreate = false
        // Its own key per create: keyed on the name, a second pack of the same name
        // started while the first ran was a silent no-op after the dialog had closed.
        createKey = installService.run(key = "create:${UUID.randomUUID()}", title = name) { reserve, progress ->
            creator.create(name, mc, loader, loaderVersion, reserve, progress)
        }
    }

    Box(Modifier.fillMaxSize()) {
        // Centred under the same ceiling Browse uses: past a point the extra
        // width of a wide monitor stops being room and starts stretching the
        // rows, which keep their height while their width tracks the window.
        // Its own Box so the error overlay below keeps its own alignment.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.fillMaxHeight()
                    .widthIn(max = ContentMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = ContentInset, vertical = 20.dp),
            ) {
                SlotRenderer(instance, SlotId("header"), modifier = Modifier.fillMaxWidth(), spacing = 8.dp)
                SlotRenderer(instance, SlotId("body"), modifier = Modifier.weight(1f).fillMaxWidth(), spacing = 8.dp)
            }
        }

        (importError ?: createError)?.let { err ->
            NxText(
                text = err,
                style = NxType.bodySmall,
                color = NxColor.status(Status.Error),
                // Clipped and inset, so what answers the pointer is a rounded plate
                // behind the words and not a control's rectangle on their glyph bounds.
                modifier = Modifier.align(Alignment.BottomStart)
                    .padding(start = 16.dp, end = 88.dp, bottom = 30.dp)
                    .clip(NxShapes.control)
                    .clickable {
                        if (importError != null) {
                            importKey?.let(installService::dismiss)
                            importKey = null
                        } else {
                            createKey?.let(installService::dismiss)
                            createKey = null
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        Box(Modifier.align(Alignment.BottomEnd).padding(24.dp)) {
            val lead = NxColor.lead()
            val onLead = NxColor.on(lead)
            NxFab(
                onClick = { menuOpen = true },
                modifier = Modifier.layerTrigger(),
                color = lead,
            ) {
                if (importing || creating) {
                    NxSpinner(color = onLead, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Symbol(NxIcon.Add, contentDescription = s.text("libraryAddAction"), tint = onLead)
                }
            }
            NxContextMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                NxMenuItem(label = s.text("libraryNewLocalPack"), icon = NxIcon.Add) { menuOpen = false; showCreate = true }
                NxMenuItem(label = s.text("libraryImportPack"), icon = NxIcon.Download, enabled = pick != null) { menuOpen = false; startImport() }
            }
            PuppetClick("library.newLocalPack") { menuOpen = false; showCreate = true }
            PuppetClick("library.importPack", enabled = pick != null) { menuOpen = false; startImport() }
        }
    }

    if (showCreate) {
        NewLocalPackDialog(onDismiss = { showCreate = false }, onCreate = ::startCreate)
    }
}

/** Name + Minecraft version (picked from Mojang's list) + loader, for a from-scratch local pack. */
@Composable
private fun NewLocalPackDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, mc: String, loader: String?, loaderVersion: String) -> Unit,
) {
    val s = strings(LibraryPageModule.ID)
    val provisioner = libraryEngine().provisioner

    var name by remember { mutableStateOf("") }
    var mc by remember { mutableStateOf("") }
    var mcMenuOpen by remember { mutableStateOf(false) }
    var showSnapshots by remember { mutableStateOf(false) }
    var loaderVersion by remember { mutableStateOf("") }
    var versions by remember { mutableStateOf<List<String>>(emptyList()) }
    var loaderId by remember { mutableStateOf<String?>(null) }
    // The loaders the modules brought for this Minecraft version, which the picker draws and which say which
    // of them needs a build named: one published as a release page has no index to ask for a latest.
    val loaderChoices = rememberLoaderChoices(mc.trim())
    val versionRequired = loaderNeedsVersion(loaderId, loaderChoices)

    // Smart default name from the loader and the version ("Fabric 1.20.1"); the name field is optional and
    // falls back to it. The loader's own label, in the words of the module that brought it.
    val chosen = loaderChoices.firstOrNull { it.loader == loaderId }
    val chosenLabel = chosen?.let { strings(it.brought).text(it.label) } ?: noLoaderLabel()
    val defaultName = remember(chosenLabel, mc) {
        listOf(chosenLabel, mc.trim()).filter { it.isNotBlank() }.joinToString(" ")
    }
    val effectiveName = name.ifBlank { defaultName }
    val canCreate = mc.isNotBlank() && (!versionRequired || loaderVersion.isNotBlank())

    LaunchedEffect(Unit) {
        versions = runCatching { withContext(Dispatchers.IO) { provisioner.availableMinecraftVersions() } }.getOrDefault(emptyList())
    }
    // Releases only by default (a plain a.b or a.b.c id); snapshots / rc / pre are
    // behind a toggle, so the common case is not buried under nightly builds.
    val matches = remember(mc, versions, showSnapshots) {
        val release = Regex("""^\d+\.\d+(\.\d+)?$""")
        val pool = if (showSnapshots) versions else versions.filter { release.matches(it) }
        (if (mc.isBlank()) pool else pool.filter { it.contains(mc.trim(), ignoreCase = true) }).take(60)
    }

    // Unfold on open: the scrim fades in and the card arrives. Both are motion
    // roles, so a still style collapses the unfold to instant on its own.
    NxDialog(
        onDismissRequest = onDismiss,
        defaultWidth     = false,
        scrim            = NxColor.page.copy(alpha = 0.72f),
        enter            = Motion.emphasis.enter,
        paneTitle        = s.text("libraryNewLocalPack"),
    ) {
        NxSurface(
            kind = SurfaceKind.Dialog,
            shape = NxShapes.sheet,
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(0.9f),
        ) {
            // A low window, a phone on its side, has less height than the form with a loader version in it
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Symbol(NxIcon.Inventory2, contentDescription = null, tint = NxColor.lead(), size = 22.dp)
                    NxText(s.text("libraryNewLocalPack"), style = NxType.titleMedium, color = NxInk.main, fontWeight = FontWeight.Bold)
                }

                FieldLabel(s.text("createPackName"))
                NxField(value = name, onValueChange = { name = it }, placeholder = defaultName.ifBlank { s.text("createPackName") }, modifier = Modifier.fillMaxWidth())
                PuppetField("createPack.name", name) { name = it }

                FieldLabel(s.text("createPackMc"))
                Box {
                    NxField(
                        value = mc,
                        onValueChange = { mc = it; mcMenuOpen = true },
                        placeholder = "1.20.1",
                        // Open the picker on focus (a click focuses the field) rather than a
                        // clickable -- clickable's default hover/press state layer is an
                        // unclipped square whose corners poke past the field's rounded shape.
                        modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) mcMenuOpen = true },
                    )
                    // The list hangs off the field's leading edge and takes its
                    // width, because it belongs to that field. It owns the height
                    // cap and the scroll, and the snapshots switch is a footer so
                    // it stays reachable with sixty versions listed.
                    NxChoiceMenu(
                        expanded         = mcMenuOpen && versions.isNotEmpty(),
                        onDismissRequest = { mcMenuOpen = false },
                        maxHeight        = 240.dp,
                        // The list follows what is typed into the field above it.
                        yieldsToField    = true,
                        footer           = {
                            NxChoiceFooterItem(
                                label = if (showSnapshots) s.text("createPackHideSnapshots") else s.text("createPackShowSnapshots"),
                                icon  = if (showSnapshots) NxIcon.VisibilityOff else NxIcon.Visibility,
                            ) { showSnapshots = !showSnapshots }
                        },
                    ) {
                        matches.forEach { v ->
                            NxChoiceItem(label = v, selected = v == mc) {
                                mc = v
                                mcMenuOpen = false
                            }
                        }
                    }
                }
                PuppetField("createPack.mc", mc) { mc = it; mcMenuOpen = true }

                FieldLabel(s.text("createPackLoader"))
                LoaderPicker(
                    mcVersion       = mc.trim(),
                    mcKnown         = mc.trim() in versions,
                    loaderId        = loaderId,
                    onLoader        = { loaderId = it },
                    loaderVersion   = loaderVersion,
                    onLoaderVersion = { loaderVersion = it },
                    puppetKey       = "createPack.loaderVersion",
                    choices         = loaderChoices,
                    label           = { FieldLabel(it) },
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                    NxButton(label = s.text("createPackCancel"), onClick = onDismiss, style = NxButtonStyle.Tertiary, compact = true)
                    NxButton(
                        label = s.text("createPackConfirm"),
                        onClick = { onCreate(effectiveName.trim(), mc.trim(), loaderId, loaderVersion.trim().takeIf { loaderId != null }.orEmpty()) },
                        style = NxButtonStyle.Primary,
                        icon = NxIcon.Add,
                        enabled = canCreate,
                        compact = true,
                    )
                    PuppetClick("createPack.create", enabled = canCreate) {
                        onCreate(effectiveName.trim(), mc.trim(), loaderId, loaderVersion.trim().takeIf { loaderId != null }.orEmpty())
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    NxText(text, style = NxType.labelMedium, color = NxInk.quiet)
}
