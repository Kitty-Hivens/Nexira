package dev.hivens.pack.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderVersionOption
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxChoiceChip
import dev.hivens.ui.nx.NxChoiceItem
import dev.hivens.ui.nx.NxChoiceMenu
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.puppet.PuppetField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

/**
 * The loaders a pack can be made with for [mcVersion], as the modules brought them, with no loader at the front
 * for a pack that wants none.
 *
 * Read once per Minecraft version rather than listed here: a loader is a module, so a list written in this kit
 * would be the launcher's own guess about which modules a person brought in, and a loader arriving as a jar
 * would be absent from it however correctly it installs.
 */
@Composable
fun rememberLoaderChoices(mcVersion: String): List<LoaderChoice> {
    val provisioner = packKit().provisioner
    return remember(mcVersion, provisioner) { provisioner.availableLoaders(mcVersion) }
}

/** What a pack with no loader at all is called, which is the kit's own word, since no module brings the absence. */
@Composable
fun noLoaderLabel(): String = strings(PackUiKitModule.ID).text("createPackLoaderNone")

/** Whether a build has to be named for [loaderId], which is what its own module declared. */
fun loaderNeedsVersion(loaderId: String?, choices: List<LoaderChoice>): Boolean =
    loaderId != null && choices.any { it.loader == loaderId && it.needsVersion }

/**
 * The loader chips and, for a loader, its version field with what the loader
 * publishes for [mcVersion] listed under it. One composable for the create dialog
 * and the pack's own settings, so a pack is changed with the choices it was made
 * with.
 *
 * The versions are asked for only once [mcKnown] says [mcVersion] is one Mojang
 * lists, not on every keystroke of one being typed. The field stays free text: a
 * build the listing does not carry is still one a person may name. A different
 * loader clears the version, since a version typed for one loader is not a version
 * of another.
 *
 * [label] draws the caption over the version field in the caller's own voice.
 */
@Composable
fun LoaderPicker(
    mcVersion: String,
    mcKnown: Boolean,
    loaderId: String?,
    onLoader: (String?) -> Unit,
    loaderVersion: String,
    onLoaderVersion: (String) -> Unit,
    puppetKey: String,
    choices: List<LoaderChoice> = rememberLoaderChoices(mcVersion),
    label: @Composable (String) -> Unit,
) {
    val s = strings(PackUiKitModule.ID)
    val provisioner = packKit().provisioner

    var loaderVersions by remember { mutableStateOf<List<LoaderVersionOption>>(emptyList()) }
    var menuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(loaderId, mcVersion, mcKnown) {
        loaderVersions = emptyList()
        if (loaderId == null || !mcKnown) return@LaunchedEffect
        delay(300.milliseconds)
        loaderVersions = runCatching {
            withContext(Dispatchers.IO) { provisioner.availableLoaderVersions(loaderId, mcVersion) }
        }.getOrDefault(emptyList())
    }
    val matches = remember(loaderVersion, loaderVersions) {
        val typed = loaderVersion.trim()
        (if (typed.isEmpty()) loaderVersions else loaderVersions.filter { it.version.contains(typed, ignoreCase = true) }).take(60)
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // No loader at all is the launcher's own choice to offer, since no module brings the absence of one.
        NxChoiceChip(label = s.text("createPackLoaderNone"), selected = loaderId == null) {
            if (loaderId != null) {
                onLoaderVersion("")
                onLoader(null)
            }
        }
        choices.forEach { choice ->
            // The label is a key in the words of the module that brought the loader, shown as written where
            // that module has no entry, which is what a loader named after its own product has.
            NxChoiceChip(label = strings(choice.brought).text(choice.label), selected = loaderId == choice.loader) {
                if (loaderId != choice.loader) {
                    onLoaderVersion("")
                    onLoader(choice.loader)
                }
            }
        }
    }

    if (loaderId != null) {
        label(s.text("createPackLoaderVersion"))
        Box {
            NxField(
                value = loaderVersion,
                onValueChange = { onLoaderVersion(it); menuOpen = true },
                placeholder = if (loaderNeedsVersion(loaderId, choices)) s.text("createPackLoaderVersionRequired") else s.text("createPackLoaderVersionLatest"),
                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) menuOpen = true },
            )
            NxChoiceMenu(
                expanded         = menuOpen && matches.isNotEmpty(),
                onDismissRequest = { menuOpen = false },
                maxHeight        = 240.dp,
            ) {
                matches.forEach { option ->
                    NxChoiceItem(
                        label = option.version,
                        hint = when {
                            option.recommended -> s.text("createPackLoaderRecommended")
                            !option.stable -> s.text("createPackLoaderPreRelease")
                            else -> null
                        },
                        selected = option.version == loaderVersion,
                    ) {
                        onLoaderVersion(option.version)
                        menuOpen = false
                    }
                }
            }
        }
        PuppetField(puppetKey, loaderVersion) { onLoaderVersion(it); menuOpen = true }
    }
}
