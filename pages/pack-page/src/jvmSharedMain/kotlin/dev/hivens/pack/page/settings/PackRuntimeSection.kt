package dev.hivens.pack.page.settings

import dev.hivens.pack.page.packPageEngine
import dev.hivens.pack.page.PackPageModule
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.launch.filledFrom
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.packs.api.PackInstance
import dev.hivens.jvm.AutomaticHeap
import dev.hivens.machine.SystemMemory
import dev.hivens.launch.EarlyLoadingScreen
import dev.hivens.launch.JvmHeapArgs
import dev.hivens.pack.page.settings.JvmArgsBuilderDialog
import dev.hivens.pack.page.settings.RamSelector
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxReveal
import dev.hivens.ui.nx.NxSettingBlock
import dev.hivens.ui.nx.NxSettingGroup
import dev.hivens.ui.nx.NxSettingRow
import dev.hivens.ui.nx.NxSwitch
import dev.hivens.ui.theme.NxInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Path

/**
 * Launch preferences: heap (via the shared [RamSelector]), the Java executable
 * override + the JVM arguments, typed or composed in the builder, the optional game-window geometry, and the
 * loader's own loading screen where the pack's loader has one. Every knob
 * writes onto [InstanceRuntime]; the launch path already honours javaPath and
 * jvmArgs, and window geometry is wired behind [InstanceRuntime.windowSizeOverride].
 *
 * Java is shown as what it is by default, a runtime the launcher picks and
 * provisions for this Minecraft version. The path field appears only once somebody
 * asks for their own: an empty field with a sample path in it read as a setting
 * left blank by mistake.
 *
 * What is shown is what the next launch will use, so a knob the pack leaves alone
 * shows the launcher's default. Where there is a default, the way back to it is
 * offered beside the pack's own value.
 */
@Composable
internal fun PackRuntimeSection(
    pack: PackInstance,
    instanceDir: Path,
    save: (PackEdit) -> Unit,
) {
    val s = strings(PackPageModule.ID)
    val engine = packPageEngine()
    val profilerStore = engine.profiles
    val settingsService = engine.settings
    val runtimes = engine.runtimes
    val runtime = pack.runtime
    val defaults = rememberScopedSource(LaunchKeys.Defaults).valueOrNull() ?: LaunchDefaults()
    val launched = runtime.filledFrom(defaults)

    // One knob, not the runtime as this frame shows it: the write lands on the
    // record as it is by then.
    fun commit(change: (InstanceRuntime) -> InstanceRuntime) = save { it.copy(runtime = change(it.runtime)) }

    // Emptied where the launcher has arguments for every pack, the pack keeps none on purpose rather than taking those.
    fun commitArgs(args: String) = commit { rt -> rt.copy(jvmArgs = args.ifBlank { "".takeIf { !defaults.jvmArgs.isNullOrBlank() } }) }

    // The window is one answer, so the first change to it takes over the rest as it is shown. With no default to
    // stand apart from, the fields speak for themselves and the record is written as it always was.
    fun commitWindow(change: (InstanceRuntime) -> InstanceRuntime) = commit { rt ->
        val shown = rt.filledFrom(defaults)
        change(
            rt.copy(
                ownWindow = true.takeIf { defaults.setsWindow },
                fullScreen = shown.fullScreen,
                windowSizeOverride = shown.windowSizeOverride,
                windowWidth = shown.windowWidth,
                windowHeight = shown.windowHeight,
            ),
        )
    }

    // What the next launch takes, worked out as it does it: from the sessions where the
    // adaptive heap is on and there were any, else from the machine's memory.
    var resolvedAutoMb by remember { mutableIntStateOf(AutomaticHeap.compute(SystemMemory.heapBudgetMb())) }
    LaunchedEffect(instanceDir) {
        val adaptiveOn = settingsService.getSettings().adaptiveMemoryEnabled
        val baseMb = AutomaticHeap.compute(SystemMemory.heapBudgetMb())
        val derivedMb = if (adaptiveOn) withContext(Dispatchers.IO) { profilerStore.nextProfile(instanceDir, baseMb).derivedHeapMb } else null
        resolvedAutoMb = derivedMb ?: baseMb
    }

    // The launch's own answer: the loader decides it, then the pack's author, then the version of the game.
    val manifest = pack.cachedManifest
    val major by produceState<Int?>(null, runtimes, manifest) {
        value = engine.runsOn(pack)?.let { runtimes?.javaMajor(it.minecraftVersion, it.loaderName, it.loaderVersion, it.declaredJava) }
    }

    var showJvmBuilder by remember(pack.id) { mutableStateOf(false) }
    var widthText by remember(pack.id, runtime.setsWindow) { mutableStateOf(launched.windowWidth.toString()) }
    var heightText by remember(pack.id, runtime.setsWindow) { mutableStateOf(launched.windowHeight.toString()) }
    // Asked for, not yet typed: the field shows before a path has been written.
    var ownJava by remember(pack.id) { mutableStateOf(false) }
    val customJava = !runtime.javaPath.isNullOrBlank()

    NxSettingGroup(s.text("packSettingsMemory")) {
        RamSelector(
            isAuto = !launched.fixedMemory,
            resolvedAutoMb = resolvedAutoMb,
            // Nothing pinned: offer what the next launch would use anyway, so
            // leaving Auto starts from the real number rather than a constant.
            currentMb = launched.memoryMb.takeIf { it > 0 } ?: resolvedAutoMb,
            isDefault = !runtime.setsMemory,
            onDefaultSelected = { commit { rt -> rt.copy(fixedMemory = false, ownMemory = null) } }.takeIf { defaults.setsMemory },
            onAutoSelected = { commit { rt -> rt.copy(fixedMemory = false, ownMemory = true.takeIf { defaults.setsMemory }) } },
            onValueChanged = { commit { rt -> rt.copy(memoryMb = it, fixedMemory = true, ownMemory = null) } },
        )
        // What is typed by hand wins, so a heap ceiling named in the arguments is the
        // one the game gets and this setting is left on screen saying it does not
        // apply. A typed minimum alone leaves the ceiling to this setting.
        val typedHeap = remember(launched.jvmArgs) { JvmHeapArgs.maxIn(launched.jvmArgs) }
        if (typedHeap.isNotEmpty()) {
            NxSettingBlock {
                NxText(
                    s.text("packSettingsMemoryFromArgs", typedHeap.joinToString(" ")),
                    style = NxType.bodySmall,
                    color = NxInk.quiet,
                )
            }
        }
    }

    NxSettingGroup(s.text("packSettingsEnvironment")) {
        NxSettingRow(
            title  = s.text("packSettingsJava"),
            detail = if (customJava || manifest == null || runtimes == null) s.text("packSettingsJavaCustom") else major?.let { s.text("packSettingsJavaManaged", it) },
        ) {
            if (customJava || ownJava) {
                NxButton(
                    s.text("packSettingsJavaReset"),
                    onClick = { ownJava = false; commit { rt -> rt.copy(javaPath = null) } },
                    style = NxButtonStyle.Secondary,
                    compact = true,
                )
            } else {
                NxButton(
                    s.text("packSettingsJavaPickOwn"),
                    onClick = { ownJava = true },
                    style = NxButtonStyle.Secondary,
                    compact = true,
                )
            }
        }
        NxReveal(visible = customJava || ownJava) {
            NxSettingBlock {
                NxField(
                    value = runtime.javaPath ?: "",
                    onValueChange = { commit { rt -> rt.copy(javaPath = it.ifBlank { null }) } },
                    placeholder = s.text("packSettingsJavaPathPlaceholder"),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        NxSettingRow(s.text("packSettingsJvmArgs")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (runtime.jvmArgs != null && !defaults.jvmArgs.isNullOrBlank()) {
                    NxButton(
                        s.text("packSettingsFromLauncher"),
                        onClick = { commit { rt -> rt.copy(jvmArgs = null) } },
                        style = NxButtonStyle.Tertiary,
                        compact = true,
                    )
                }
                NxButton(
                    s.text("packSettingsJvmArgsEdit"),
                    onClick = { showJvmBuilder = true },
                    style = NxButtonStyle.Secondary,
                    compact = true,
                )
            }
        }
        NxSettingBlock {
            NxField(
                value = launched.jvmArgs.orEmpty(),
                onValueChange = { commitArgs(it) },
                placeholder = s.text("packSettingsJvmArgsDefault"),
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    NxSettingGroup(s.text("packSettingsWindow")) {
        if (defaults.setsWindow) {
            NxSettingRow(s.text("packSettingsFromLauncher")) {
                NxSwitch(!runtime.setsWindow, { on ->
                    if (on) commit { rt -> rt.copy(ownWindow = null, fullScreen = false, windowSizeOverride = false) } else commitWindow { it }
                })
            }
        }
        NxSettingRow(s.text("packSettingsWindowOverride"), detail = s.text("packSettingsWindowOverrideDesc")) {
            NxSwitch(launched.windowSizeOverride, { on -> commitWindow { rt -> rt.copy(windowSizeOverride = on) } })
        }

        NxReveal(visible = launched.windowSizeOverride) {
            NxSettingBlock {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NxText(s.text("packSettingsWidth"), style = NxType.bodySmall, color = NxInk.quiet)
                        NxField(
                            value = widthText,
                            onValueChange = { raw ->
                                widthText = raw.filter { it.isDigit() }.take(5)
                                widthText.toIntOrNull()?.takeIf { it in 1..10000 }?.let { commitWindow { rt -> rt.copy(windowWidth = it) } }
                            },
                            placeholder = s.text("packSettingsWidth"),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NxText(s.text("packSettingsHeight"), style = NxType.bodySmall, color = NxInk.quiet)
                        NxField(
                            value = heightText,
                            onValueChange = { raw ->
                                heightText = raw.filter { it.isDigit() }.take(5)
                                heightText.toIntOrNull()?.takeIf { it in 1..10000 }?.let { commitWindow { rt -> rt.copy(windowHeight = it) } }
                            },
                            placeholder = s.text("packSettingsHeight"),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        NxSettingRow(s.text("packSettingsFullscreen")) {
            NxSwitch(launched.fullScreen, { on -> commitWindow { rt -> rt.copy(fullScreen = on) } })
        }

        val screen = engine.runtimes?.loadingScreen(manifest?.loaderName, manifest?.minecraftVersion.orEmpty())
        if (screen != null) {
            val choice = runtime.earlyLoadingScreen
            // Read again whenever the choice changes: a launch in between may have rewritten it.
            var packValue by remember(instanceDir) { mutableStateOf<Boolean?>(null) }
            var read by remember(instanceDir) { mutableStateOf(false) }
            LaunchedEffect(instanceDir, choice, screen) {
                packValue = withContext(Dispatchers.IO) { runCatching { EarlyLoadingScreen.readConfig(instanceDir, screen) }.getOrNull() }
                read = true
            }
            val launcherDecides = choice == null && EarlyLoadingScreen.waylandSession
            // Where the pack's own file is the answer, nothing is shown until it has
            // been read: a first frame drawn from the default flipped visibly for a
            // pack that ships the screen off.
            if (read || choice != null || launcherDecides) {
                NxSettingRow(
                    title  = s.text("packSettingsEarlyScreen"),
                    detail = if (launcherDecides) s.text("packSettingsEarlyScreenWayland") else s.text("packSettingsEarlyScreenDesc"),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (choice != null) {
                            NxButton(
                                s.text("packSettingsEarlyScreenReset"),
                                onClick = { commit { rt -> rt.copy(earlyLoadingScreen = null) } },
                                style = NxButtonStyle.Tertiary,
                                compact = true,
                            )
                        }
                        NxSwitch(
                            EarlyLoadingScreen.effective(choice, packValue),
                            { on -> commit { rt -> rt.copy(earlyLoadingScreen = on) } },
                        )
                    }
                }
            }
        }
    }

    if (showJvmBuilder) {
        JvmArgsBuilderDialog(
            stored = launched.jvmArgs.orEmpty(),
            // The runtime the args will be handed to, so the builder does not
            // compose a flag this pack's JDK no longer recognises.
            javaMajor = major,
            onDismiss = { showJvmBuilder = false },
            onApply = { newArgs ->
                commitArgs(newArgs)
                showJvmBuilder = false
            },
        )
    }
}
