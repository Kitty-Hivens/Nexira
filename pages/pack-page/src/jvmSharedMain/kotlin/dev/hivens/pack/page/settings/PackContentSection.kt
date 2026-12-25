package dev.hivens.pack.page.settings

import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.problems
import dev.hivens.packs.api.switched
import dev.hivens.packs.api.switches
import dev.hivens.packs.api.toggles
import dev.hivens.pack.page.packPageEngine
import dev.hivens.pack.page.PackPageModule
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import dev.hivens.packs.api.EntrySide
import dev.hivens.packs.api.PackInstance
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.pack.page.content.problemReason
import dev.hivens.ui.nx.NxMetaChip
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxSettingBlock
import dev.hivens.ui.nx.NxSettingGroup
import dev.hivens.ui.nx.NxSettingRow
import dev.hivens.ui.nx.NxSwitch
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Status
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.icons.NxIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * The mods the installed build of a pack lets the player switch off, as switches
 * driven by the same rules the Content tab uses. The contents are read of the pack's source, and an offline read collapses to a plain
 * unavailable state. Only a pack whose source says what its builds contain reaches
 * this section at all, see [PackSettingsCategory.needsOptionalContent].
 *
 * A switch here can move others: turning a mod on turns on what it needs and off
 * what it cannot run beside. The group says so before anyone flips one, because a
 * neighbouring switch moving on its own reads as a fault when nothing explained it.
 */
@Composable
internal fun PackContentSection(pack: PackInstance, adopt: (PackEdit) -> Unit) {
    val s = strings(PackPageModule.ID)
    val engine = packPageEngine()
    val controller = packPageEngine().controller
    val version = pack.installedVersion

    var contents by remember(pack.id) { mutableStateOf<BuildContents?>(null) }
    var loading by remember(pack.id) { mutableStateOf(true) }

    // Keyed on the installed build, not the instance id: an update applied in the
    // footer of this same sheet leaves the id alone, and the optional list it
    // offers belongs to the build that is now on disk.
    LaunchedEffect(pack.id, version) {
        loading = true
        // A cancellation is passed on rather than read as offline: the effect is
        // restarted by a new build, and the old one finishing as "unavailable" wrote
        // over the loading state of the fetch that replaced it.
        val fetched = try {
            engine.workOf(pack)?.contents?.read(pack.packRef.id, version)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        contents = fetched
        loading = false
    }

    // The switches read the instance record rather than a copy of it seeded once:
    // the Content tab writes the same field, and this is what keeps the two
    // surfaces from telling the user different things about the same mod.
    val state = remember(contents, pack.optionalContent) {
        contents?.switches(pack.optionalContent).orEmpty()
    }

    val scope = rememberCoroutineScope()
    // The switches that could not be written. They stand as the record has them, and say why they went back.
    var unswitched by remember(pack.id) { mutableStateOf(emptySet<String>()) }

    // The whole choice in one write, so a flip of one entry does not drop what was chosen about another.
    fun choose(build: BuildContents, path: String, on: Boolean) {
        val toggles = build.toggles(build.switched(state, path, on))
        // Shown at once and composed onto by the next flip: the write is the
        // launcher's and lands behind it, and a pair of flips made inside that
        // window must not both start from the record.
        adopt { it.copy(optionalContent = toggles) }
        val written = controller.setOptionalModsAsync(pack, build, toggles)
        scope.launch { unswitched = if (written.await()) emptySet() else unswitched + path }
    }
    val problems = remember(contents, state) { contents?.problems(state).orEmpty() }

    NxSettingGroup(s.text("packSettingsOptional")) {
        val build = contents
        when {
            loading -> Muted(s.text("packSettingsContentLoading"))
            build == null -> Muted(s.text("packSettingsContentUnavailable"))
            build.optional.isEmpty() -> Muted(s.text("packSettingsOptionalNone"))
            else -> {
                Muted(s.text("packSettingsOptionalCoToggle"))
                build.optional.forEach { entry ->
                    val problem = problems[entry.path]?.firstOrNull()
                    // What the rules say will go wrong in place of the description, and
                    // nothing more: the switch still does what the player asks.
                    val detail = if (entry.path in unswitched) s.text("contentSwitchFailed") else problem?.let { problemReason(it, s) } ?: entry.about
                    NxSettingRow(entry.label, detail = detail) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (problem != null) Symbol(NxIcon.Warning, contentDescription = null, tint = NxColor.status(Status.Error), size = 18.dp)
                            entry.side?.let { NxMetaChip(it.label(s), tone = NxMetaChipTone.Surface) }
                            NxSwitch(state[entry.path] ?: entry.defaultOn, onCheckedChange = { on -> choose(build, entry.path, on) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Muted(text: String) {
    NxSettingBlock {
        NxText(text, style = NxType.bodySmall, color = NxInk.quiet)
    }
}

/** Where an optional entry is needed, as its badge says it. */
private fun EntrySide.label(s: Strings): String = when (this) {
    EntrySide.Client -> s.text("packContentPresenceClient")
    EntrySide.Server -> s.text("packContentPresenceServer")
    EntrySide.Both -> s.text("packContentPresenceBoth")
    EntrySide.Coremod -> s.text("packContentPresenceCoremod")
}
