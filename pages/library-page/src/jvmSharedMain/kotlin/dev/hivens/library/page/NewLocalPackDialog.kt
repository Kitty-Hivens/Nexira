package dev.hivens.library.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.pack.ui.kit.LoaderPicker
import dev.hivens.pack.ui.kit.loaderNeedsVersion
import dev.hivens.pack.ui.kit.noLoaderLabel
import dev.hivens.pack.ui.kit.rememberLoaderChoices
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxChoiceFooterItem
import dev.hivens.ui.nx.NxChoiceItem
import dev.hivens.ui.nx.NxChoiceMenu
import dev.hivens.ui.nx.NxDialog
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Name + Minecraft version (picked from Mojang's list) + loader, for a from-scratch local pack. */
@Composable
internal fun NewLocalPackDialog(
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
    // falls back to it. The label is localized by the module that brings the loader.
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

                FieldLabel(s.text("createPackLoader"))
                LoaderPicker(
                    mcVersion       = mc.trim(),
                    mcKnown         = mc.trim() in versions,
                    loaderId        = loaderId,
                    onLoader        = { loaderId = it },
                    loaderVersion   = loaderVersion,
                    onLoaderVersion = { loaderVersion = it },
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
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    NxText(text, style = NxType.labelMedium, color = NxInk.quiet)
}
