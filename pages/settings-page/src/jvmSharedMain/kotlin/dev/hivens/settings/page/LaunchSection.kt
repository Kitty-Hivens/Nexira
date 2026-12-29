package dev.hivens.settings.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.jvm.AutomaticHeap
import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.machine.SystemMemory
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pack.ui.kit.RamSelector
import dev.hivens.pack.ui.kit.formatRam
import dev.hivens.pack.ui.kit.humanSize
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.SettingsChange
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxReveal
import dev.hivens.ui.nx.NxSection
import dev.hivens.ui.nx.NxSettingBlock
import dev.hivens.ui.nx.NxSettingRow
import dev.hivens.ui.nx.NxSwitch
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType

/**
 * What a game is launched with where its pack sets nothing of its own: the memory, the window and the JVM arguments. The
 * launch module keeps them, and the pack's page offers "as in the launcher" against them. Nothing where the build carries
 * no launch.
 */
@Composable
internal fun LaunchDefaultsSection() {
    val now = rememberScopedSource(LaunchKeys.Defaults).valueOrNull() ?: return
    val update = rememberScopedCommand(LaunchKeys.UpdateDefaults) ?: return
    val s = strings(SettingsPageModule.ID)
    val kit = strings(PackUiKitModule.ID)
    fun set(change: (LaunchDefaults) -> LaunchDefaults) = update(SettingsChange { change(it) })

    val automaticMb = remember { AutomaticHeap.compute(SystemMemory.heapBudgetMb()) }
    NxSection(s.text("settingsSectionLaunch"), spacing = 0.dp) {
        NxText(s.text("settingsLaunchNote"), style = NxType.bodySmall, color = NxInk.quiet)
        RamSelector(
            isAuto         = !now.setsMemory,
            resolvedAutoMb = automaticMb,
            currentMb      = if (now.setsMemory) now.memoryMb else automaticMb,
            onAutoSelected = { set { it.copy(memoryMb = LaunchDefaults.AUTOMATIC_MEMORY) } },
            onValueChanged = { mb -> set { it.copy(memoryMb = mb) } },
            jvmArgs        = now.jvmArgs,
            autoDetail     = s.text("settingsLaunchMemoryAuto", formatRam(automaticMb, kit)),
        )
        // Shown with an amount set as well: a pack can go back to automatic memory on its own page.
        NxSettingRow(s.text("settingsAdaptiveMemory"), detail = s.text("settingsAdaptiveMemoryDesc")) {
            NxSwitch(now.adaptiveMemory, { on -> set { it.copy(adaptiveMemory = on) } })
        }

        NxSettingRow(s.text("settingsLaunchWindowSize"), detail = s.text("settingsLaunchWindowSizeDesc")) {
            NxSwitch(now.hasWindowSize, { on -> set { it.withWindowSize(on) } })
        }
        NxReveal(visible = now.hasWindowSize) {
            NxSettingBlock {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WindowSide(s.text("settingsLaunchWidth"), now.windowWidth, Modifier.weight(1f)) { side -> set { it.copy(windowWidth = side) } }
                    WindowSide(s.text("settingsLaunchHeight"), now.windowHeight, Modifier.weight(1f)) { side -> set { it.copy(windowHeight = side) } }
                }
            }
        }
        NxSettingRow(s.text("settingsLaunchFullscreen")) {
            NxSwitch(now.fullScreen, { on -> set { it.copy(fullScreen = on) } })
        }

        NxSettingRow(s.text("settingsLaunchJvmArgs"), detail = s.text("settingsLaunchJvmArgsDesc"))
        // As it is typed, a space at the end included, which the kept value does without.
        var typed by remember { mutableStateOf(now.jvmArgs.orEmpty()) }
        NxField(
            value         = typed,
            onValueChange = { text ->
                typed = text
                set { it.copy(jvmArgs = text.trim().ifEmpty { null }) }
            },
            placeholder   = s.text("settingsLaunchJvmArgsDefault"),
            singleLine    = false,
            modifier      = Modifier.fillMaxWidth(),
        )
    }
    Spacer(Modifier.height(16.dp))
}

/** With a size to open the game's window at, starting from the one it had, or without. */
internal fun LaunchDefaults.withWindowSize(on: Boolean): LaunchDefaults =
    if (on) copy(windowWidth = windowWidth ?: FIRST_WIDTH, windowHeight = windowHeight ?: FIRST_HEIGHT) else copy(windowWidth = null, windowHeight = null)

/** The side of a window [typed] says, null where a window cannot be that. */
internal fun windowSide(typed: String): Int? = typed.toIntOrNull()?.takeIf { it in SIDES }

/** One side of the window in pixels. What cannot be one is left in the field and not kept. */
@Composable
private fun WindowSide(name: String, pixels: Int?, modifier: Modifier, onSet: (Int) -> Unit) {
    // From the kept value once a size is switched on, and what is typed from then on.
    var typed by remember(pixels == null) { mutableStateOf(pixels?.toString().orEmpty()) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NxText(name, style = NxType.bodySmall, color = NxInk.quiet)
        NxField(
            value         = typed,
            onValueChange = { raw ->
                typed = raw.filter { it.isDigit() }.take(5)
                windowSide(typed)?.let(onSet)
            },
            placeholder   = name,
            modifier      = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The Javas the launcher keeps for games, one row for each major. Which one a pack runs on is its loader's to say, so there
 * is none to choose here: one can be had ahead of time, or taken off the disk for its room.
 */
@Composable
internal fun JavasSection(javas: JavaShelf) {
    val rows by javas.rows.collectAsState()
    if (rows.isEmpty()) return
    val s = strings(SettingsPageModule.ID)
    val kit = strings(PackUiKitModule.ID)
    LaunchedEffect(javas) { javas.look() }
    NxSection(s.text("settingsSectionJavas"), spacing = 0.dp) {
        NxText(s.text("settingsJavasNote"), style = NxType.bodySmall, color = NxInk.quiet)
        rows.forEach { row ->
            NxSettingRow("Java ${row.major}", detail = row.line(s, kit)) {
                val there = row.here != null
                NxButton(
                    s.text(if (there) "settingsJavaRemove" else "settingsJavaBring"),
                    onClick = { if (there) javas.remove(row.major) else javas.bring(row.major) },
                    style   = if (there) NxButtonStyle.Tertiary else NxButtonStyle.Secondary,
                    compact = true,
                    enabled = row.looked && !row.busy,
                )
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** What the row says under the name, null until the disk was looked at. */
internal fun JavaRow.line(s: Strings, kit: Strings): String? = when {
    percent != null -> s.text("settingsJavaComing", percent)
    leaving -> s.text("settingsJavaLeaving")
    failed -> s.text("settingsJavaFailed")
    here != null -> "${here.version}, ${humanSize(here.bytes, kit)}"
    looked -> s.text("settingsJavaMissing")
    else -> null
}

private const val FIRST_WIDTH = 1280
private const val FIRST_HEIGHT = 720

/** The same bounds the page of a pack takes a side in. */
private val SIDES = 1..10000
