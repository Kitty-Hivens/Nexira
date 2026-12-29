package dev.hivens.pack.page.settings
import dev.hivens.pack.page.PackPageModule
import dev.hivens.ui.nx.NxDivider
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.runtime.mutableIntStateOf
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxDialog
import dev.hivens.ui.nx.NxSectionHeader
import dev.hivens.ui.nx.NxSliderTrack
import dev.hivens.ui.nx.NxSwitch
import dev.hivens.ui.nx.NxChoiceChip
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxRadio
import dev.hivens.ui.nx.NxTabRow
import dev.hivens.ui.nx.NxText

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.jvm.*
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.press.TextButton
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status

/**
 * Visual builder for an instance's own jvmArgs string.
 *
 * Opens as a modal dialog. User picks a preset (Aikar's flags / Heavy
 * modded / ZGC / etc.), then optionally fine-tunes individual knobs in
 * categorized tabs. A live preview at the bottom shows the resulting
 * arg string and what it adds to [stored] and drops from it. [onApply] receives the composed args when the user clicks
 * Apply; [onDismiss] when they Cancel or click outside.
 *
 * The dialog is stateful -- it holds a [JvmConfig] in remember and the
 * widgets mutate it. Apply emits the composed args; nothing is written
 * to the launcher's storage from here.
 */
@Composable
fun JvmArgsBuilderDialog(
    /** The arguments the pack has now, which the builder starts from. Blank starts with nothing chosen. */
    stored: String,
    /**
     * Java major the composed args will run under, when the caller knows it.
     * Some flags exist only on a range of runtimes -- see [JvmConfig.toArgs].
     */
    javaMajor: Int? = null,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit,
) {
    val s = strings(PackPageModule.ID)
    var config by remember { mutableStateOf(JvmConfig.fromArgs(stored)) }
    var selectedPresetId by remember { mutableStateOf<String?>(null) }
    var selectedTabIdx by remember { mutableIntStateOf(0) }

    val tabs = remember(s) {
        listOf(
            s.text("jvmTabGc") to NxIcon.Memory,
            s.text("jvmTabTuning") to NxIcon.Tune,
            s.text("jvmTabCds") to NxIcon.Bolt,
            s.text("jvmTabJit") to NxIcon.Speed,
            s.text("jvmTabPerf") to NxIcon.Whatshot,
            s.text("jvmTabJfr") to NxIcon.Insights,
            s.text("jvmTabCustom") to NxIcon.Code,
        )
    }

    NxDialog(onDismissRequest = onDismiss, defaultWidth = false, paneTitle = s.text("jvmTitle")) {
        NxSurface(
            kind = SurfaceKind.Dialog,
            modifier = Modifier.width(820.dp).heightIn(min = 540.dp, max = 720.dp),
            shape = NxShapes.sheet,
        ) {
            Column(Modifier.fillMaxSize()) {
                // ── Header ───────────────────────────────────────────
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Symbol(NxIcon.Tune,
                        null,
                        tint = NxColor.lead(),
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        NxText(
                            s.text("jvmTitle"),
                            color = NxInk.main,
                            fontWeight = FontWeight.Bold,
                            style = NxType.titleMedium,
                        )
                        NxText(
                            s.text("jvmSubtitle"),
                            color = NxInk.quiet,
                            style = NxType.bodySmall,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Symbol(NxIcon.Close, null, tint = NxInk.quiet)
                    }
                }

                NxDivider(color = NxInk.line)

                // ── Preset picker ──────────────────────────────────────
                PresetPickerRow(
                    selectedId = selectedPresetId,
                    onSelected = { preset ->
                        selectedPresetId = preset.id
                        config = preset.config.copy(custom = config.custom)
                    },
                )

                NxDivider(color = NxInk.line)

                // ── Tab row ────────────────────────────────────────────
                NxTabRow(
                    tabs     = tabs.map { it.first },
                    selected = selectedTabIdx,
                    onSelect = { selectedTabIdx = it },
                    modifier = Modifier.padding(horizontal = 24.dp),
                )

                // ── Tab content (scrollable) ───────────────────────────
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    when (selectedTabIdx) {
                        0 -> GcTabContent(config) { config = it; selectedPresetId = null }
                        1 -> GcTuningTabContent(config) { config = it; selectedPresetId = null }
                        2 -> CdsTabContent(config) { config = it; selectedPresetId = null }
                        3 -> JitTabContent(config) { config = it; selectedPresetId = null }
                        4 -> PerfTabContent(config) { config = it; selectedPresetId = null }
                        5 -> JfrTabContent(config) { config = it; selectedPresetId = null }
                        6 -> CustomTabContent(config) { config = it; selectedPresetId = null }
                    }
                }

                // ── Live preview ───────────────────────────────────────
                ArgsPreviewBox(config, javaMajor, stored)

                // ── Footer ─────────────────────────────────────────────
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        NxText(s.text("jvmCancel"), color = NxInk.quiet)
                    }
                    Spacer(Modifier.width(8.dp))
                    NxButton(
                        label   = s.text("jvmApply"),
                        onClick = { onApply(config.toArgString(javaMajor)) },
                        icon    = NxIcon.Check,
                    )
                }
            }
        }
    }
}

// ─── Preset picker ────────────────────────────────────────────────────────

@Composable
private fun PresetPickerRow(
    selectedId: String?,
    onSelected: (JvmPreset) -> Unit,
) {
    val s = strings(PackPageModule.ID)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp)
    ) {
        NxText(
            s.text("jvmPresetsHeader"),
            color = NxInk.quiet,
            style = NxType.labelMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JvmArgsPresets.all.forEach { preset ->
                val isSelected = preset.id == selectedId
                NxChoiceChip(
                    label    = preset.displayName.substringBefore(" ("),
                    selected = isSelected,
                    onToggle = { onSelected(preset) },
                )
            }
        }
        // Show description of currently-selected preset (if any)
        val selectedPreset = JvmArgsPresets.all.firstOrNull { it.id == selectedId }
        if (selectedPreset != null) {
            Spacer(Modifier.height(8.dp))
            NxText(
                selectedPreset.description,
                color = NxInk.quiet,
                style = NxType.bodySmall,
            )
        }
    }
}

// ─── Tab: GC algorithm ────────────────────────────────────────────────────

@Composable
private fun GcTabContent(config: JvmConfig, onChange: (JvmConfig) -> Unit) {
    val s = strings(PackPageModule.ID)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxSectionHeader(s.text("jvmGcHeader"))

        GcOption("G1GC", s.text("jvmGcG1Hint"),
            selected = config.gc == GcChoice.G1) {
            onChange(config.copy(gc = GcChoice.G1))
        }
        GcOption("ZGC", s.text("jvmGcZHint"),
            selected = config.gc == GcChoice.Z) {
            onChange(config.copy(gc = GcChoice.Z))
        }
        GcOption("Shenandoah", s.text("jvmGcShenandoahHint"),
            selected = config.gc == GcChoice.Shenandoah) {
            onChange(config.copy(gc = GcChoice.Shenandoah))
        }
        GcOption("ParallelGC", s.text("jvmGcParallelHint"),
            selected = config.gc == GcChoice.Parallel) {
            onChange(config.copy(gc = GcChoice.Parallel))
        }
        GcOption("SerialGC", s.text("jvmGcSerialHint"),
            selected = config.gc == GcChoice.Serial) {
            onChange(config.copy(gc = GcChoice.Serial))
        }
    }
}

@Composable
private fun GcOption(label: String, hint: String, selected: Boolean, onClick: () -> Unit) {
    NxSurface(
        kind = SurfaceKind.Field,
        modifier = Modifier.fillMaxWidth(),
    ) {
        val fill = NxColor.wash(NxColor.lead(), if (selected) 0.12f else 0f)
        OnFill(fill) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClick)
                    .background(fill)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NxRadio(selected = selected)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    NxText(label, color = NxInk.main, fontWeight = FontWeight.Bold)
                    NxText(hint, color = NxInk.quiet,
                        style = NxType.bodySmall)
                }
            }
        }
    }
}

// ─── Tab: per-GC tuning ───────────────────────────────────────────────────

@Composable
private fun GcTuningTabContent(config: JvmConfig, onChange: (JvmConfig) -> Unit) {
    val s = strings(PackPageModule.ID)
    when (config.gc) {
        GcChoice.G1 -> G1TuningPanel(config.g1) { onChange(config.copy(g1 = it)) }
        GcChoice.Z -> ZgcTuningPanel(config.zgc) { onChange(config.copy(zgc = it)) }
        GcChoice.Shenandoah -> ShenandoahTuningPanel(config.shenandoah) { onChange(config.copy(shenandoah = it)) }
        GcChoice.Parallel, GcChoice.Serial, null -> NxText(
            config.gc?.let { s.text("jvmTuningNotApplicable", "${it.name}GC") } ?: s.text("jvmTuningNoGc"),
            color = NxInk.quiet,
            style = NxType.bodyMedium,
        )
    }
}

@Composable
private fun G1TuningPanel(g1: G1Tuning, onChange: (G1Tuning) -> Unit) {
    val s = strings(PackPageModule.ID)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        NxSectionHeader(s.text("jvmG1Header"))
        SliderField(
            label = "MaxGCPauseMillis", hint = s.text("jvmG1MaxPauseMillisHint"),
            value = g1.maxPauseMs, unset = 200, valueRange = 50f..500f, steps = 8,
            display = { "$it ms" },
        ) { onChange(g1.copy(maxPauseMs = it.toInt())) }
        SliderField(
            label = "G1HeapRegionSize", hint = s.text("jvmG1RegionSizeHint"),
            value = g1.regionSizeMb, unset = 1, valueRange = 1f..32f, steps = 4,
            display = { "$it MB" },
        ) { onChange(g1.copy(regionSizeMb = it.toInt())) }
        SliderField(
            label = "G1NewSizePercent", hint = s.text("jvmG1NewSizePercentHint"),
            value = g1.newSizePercent, unset = 5, valueRange = 5f..80f, steps = 14,
            display = { "$it%" },
        ) { onChange(g1.copy(newSizePercent = it.toInt(), unlockExperimentalVMOptions = true)) }
        SliderField(
            label = "G1MaxNewSizePercent", hint = s.text("jvmG1MaxNewSizePercentHint"),
            value = g1.maxNewSizePercent, unset = 60, valueRange = 5f..90f, steps = 16,
            display = { "$it%" },
        ) { onChange(g1.copy(maxNewSizePercent = it.toInt(), unlockExperimentalVMOptions = true)) }
        SliderField(
            label = "InitiatingHeapOccupancyPercent",
            hint = s.text("jvmG1IhopHint"),
            value = g1.initiatingHeapOccupancyPercent, unset = 45, valueRange = 5f..90f, steps = 16,
            display = { "$it%" },
        ) { onChange(g1.copy(initiatingHeapOccupancyPercent = it.toInt())) }
        ToggleField(
            label = "ParallelRefProcEnabled",
            hint = s.text("jvmG1ParallelRefProcHint"),
            checked = g1.parallelRefProcEnabled,
        ) { onChange(g1.copy(parallelRefProcEnabled = it)) }
        ToggleField(
            label = "PerfDisableSharedMem",
            hint = s.text("jvmG1PerfDisableSharedMemHint"),
            checked = g1.perfDisableSharedMem,
        ) { onChange(g1.copy(perfDisableSharedMem = it)) }
    }
}

@Composable
private fun ZgcTuningPanel(z: ZgcTuning, onChange: (ZgcTuning) -> Unit) {
    val s = strings(PackPageModule.ID)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxSectionHeader(s.text("jvmZHeader"))
        ToggleField(
            label = "Generational ZGC",
            hint = s.text("jvmZGenerationalHint"),
            checked = z.generational,
        ) { onChange(z.copy(generational = it)) }
    }
}

@Composable
private fun ShenandoahTuningPanel(tuning: ShenandoahTuning, onChange: (ShenandoahTuning) -> Unit) {
    val s = strings(PackPageModule.ID)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxSectionHeader(s.text("jvmShenandoahHeader"))
        ShenandoahTuning.Heuristic.entries.forEach { heuristic ->
            val hint = when (heuristic) {
                ShenandoahTuning.Heuristic.Adaptive -> s.text("jvmShenandoahAdaptiveHint")
                ShenandoahTuning.Heuristic.Static -> s.text("jvmShenandoahStaticHint")
                ShenandoahTuning.Heuristic.Compact -> s.text("jvmShenandoahCompactHint")
                ShenandoahTuning.Heuristic.Aggressive -> s.text("jvmShenandoahAggressiveHint")
            }
            GcOption(heuristic.name, hint,
                selected = tuning.mode == heuristic) { onChange(tuning.copy(mode = heuristic)) }
        }
    }
}

// ─── Tab: AppCDS ──────────────────────────────────────────────────────────

@Composable
private fun CdsTabContent(config: JvmConfig, onChange: (JvmConfig) -> Unit) {
    val s = strings(PackPageModule.ID)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxSectionHeader(s.text("jvmCdsHeader"))
        NxText(
            s.text("jvmCdsIntro"),
            color = NxInk.quiet,
            style = NxType.bodySmall,
        )
        Spacer(Modifier.height(4.dp))

        CdsConfig.Mode.entries.forEach { mode ->
            val (label, hint) = when (mode) {
                CdsConfig.Mode.Disabled -> s.text("jvmCdsModeDisabledLabel") to s.text("jvmCdsModeDisabledHint")
                CdsConfig.Mode.ArchiveAtExit -> s.text("jvmCdsModeArchiveLabel") to s.text("jvmCdsModeArchiveHint")
                CdsConfig.Mode.UseArchive -> s.text("jvmCdsModeUseLabel") to s.text("jvmCdsModeUseHint")
            }
            GcOption(label, hint, selected = config.cds.mode == mode) {
                onChange(config.copy(cds = config.cds.copy(mode = mode)))
            }
        }

        if (config.cds.mode in listOf(CdsConfig.Mode.ArchiveAtExit, CdsConfig.Mode.UseArchive)) {
            Spacer(Modifier.height(4.dp))
            LabelledField(
                label = s.text("jvmCdsArchivePathLabel"),
                value = config.cds.archivePath ?: "",
                placeholder = "/path/to/pack.jsa",
            ) { onChange(config.copy(cds = config.cds.copy(archivePath = it.ifBlank { null }))) }
        }
    }
}

// ─── Tab: JIT ─────────────────────────────────────────────────────────────

@Composable
private fun JitTabContent(config: JvmConfig, onChange: (JvmConfig) -> Unit) {
    val s = strings(PackPageModule.ID)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxSectionHeader(s.text("jvmJitHeader"))
        ToggleField(
            label = "Tiered compilation",
            hint = s.text("jvmJitTieredHint"),
            checked = config.jit.tieredCompilation,
        ) { onChange(config.copy(jit = config.jit.copy(tieredCompilation = it))) }

        Spacer(Modifier.height(4.dp))

        IntInput(
            label = "ReservedCodeCacheSize (MB)",
            hint = s.text("jvmJitCodeCacheHint"),
            value = config.jit.codeCacheMb,
            placeholder = "240",
        ) { onChange(config.copy(jit = config.jit.copy(codeCacheMb = it))) }
    }
}

// ─── Tab: Performance / OS ────────────────────────────────────────────────

@Composable
private fun PerfTabContent(config: JvmConfig, onChange: (JvmConfig) -> Unit) {
    val s = strings(PackPageModule.ID)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxSectionHeader(s.text("jvmPerfHeader"))
        ToggleField(
            label = "AlwaysPreTouch",
            hint = s.text("jvmPerfAlwaysPreTouchHint"),
            checked = config.perf.alwaysPreTouch,
        ) { onChange(config.copy(perf = config.perf.copy(alwaysPreTouch = it))) }
        ToggleField(
            label = "DisableExplicitGC",
            hint = s.text("jvmPerfDisableExplicitGcHint"),
            checked = config.perf.disableExplicitGc,
        ) { onChange(config.copy(perf = config.perf.copy(disableExplicitGc = it))) }
        ToggleField(
            label = "UseLargePages (Linux)",
            hint = s.text("jvmPerfUseLargePagesHint"),
            checked = config.perf.useLargePages,
        ) { onChange(config.copy(perf = config.perf.copy(useLargePages = it))) }
        ToggleField(
            label = "UseTransparentHugePages (Linux)",
            hint = s.text("jvmPerfTransparentHugePagesHint"),
            checked = config.perf.useTransparentHugePages,
        ) { it -> onChange(config.perf.copy(useTransparentHugePages = it).let { config.copy(perf = it) }) }
        ToggleField(
            label = "UseNUMA",
            hint = s.text("jvmPerfNumaHint"),
            checked = config.perf.numa,
        ) { onChange(config.copy(perf = config.perf.copy(numa = it))) }
        ToggleField(
            label = "HeapDumpOnOutOfMemoryError",
            hint = s.text("jvmPerfHeapDumpHint"),
            checked = config.perf.heapDumpOnOom,
        ) { onChange(config.copy(perf = config.perf.copy(heapDumpOnOom = it))) }
        ToggleField(
            label = "ExitOnOutOfMemoryError",
            hint = s.text("jvmPerfExitOnOomHint"),
            checked = config.perf.exitOnOom,
        ) { onChange(config.copy(perf = config.perf.copy(exitOnOom = it))) }
    }
}

// ─── Tab: JFR ─────────────────────────────────────────────────────────────

@Composable
private fun JfrTabContent(config: JvmConfig, onChange: (JvmConfig) -> Unit) {
    val s = strings(PackPageModule.ID)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxSectionHeader(s.text("jvmJfrHeader"))
        NxText(
            s.text("jvmJfrIntro"),
            color = NxInk.quiet,
            style = NxType.bodySmall,
        )
        Spacer(Modifier.height(4.dp))
        ToggleField(
            label = s.text("jvmJfrEnableLabel"),
            hint = s.text("jvmJfrEnableHint"),
            checked = config.jfr.enabled,
        ) { onChange(config.copy(jfr = config.jfr.copy(enabled = it))) }

        if (config.jfr.enabled) {
            IntInput(
                label = s.text("jvmJfrDurationLabel"),
                hint = "",
                value = config.jfr.durationMinutes,
                placeholder = "60",
            ) {
                onChange(config.copy(jfr = config.jfr.copy(durationMinutes = it ?: 60)))
            }
            NxSectionHeader(s.text("jvmJfrSettingsHeader"))
            JfrConfig.SettingsPreset.entries.forEach { preset ->
                val hint = when (preset) {
                    JfrConfig.SettingsPreset.Default -> s.text("jvmJfrSettingsDefaultHint")
                    JfrConfig.SettingsPreset.Profile -> s.text("jvmJfrSettingsProfileHint")
                }
                GcOption(preset.name, hint, selected = config.jfr.settings == preset) {
                    onChange(config.copy(jfr = config.jfr.copy(settings = preset)))
                }
            }
            LabelledField(
                label = s.text("jvmJfrOutputPathLabel"),
                value = config.jfr.outputPath ?: "",
                placeholder = "/path/to/recording.jfr",
            ) { onChange(config.copy(jfr = config.jfr.copy(outputPath = it.ifBlank { null }))) }
        }
    }
}

// ─── Tab: Custom passthrough ──────────────────────────────────────────────

@Composable
private fun CustomTabContent(config: JvmConfig, onChange: (JvmConfig) -> Unit) {
    val s = strings(PackPageModule.ID)
    var text by remember(config.custom) { mutableStateOf(config.custom.joinToString(" ")) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NxSectionHeader(s.text("jvmCustomHeader"))
        NxText(
            s.text("jvmCustomIntro"),
            color = NxInk.quiet,
            style = NxType.bodySmall,
        )
        LabelledField(
            label = s.text("jvmCustomLabel"),
            value = text,
            placeholder = "-Dsome.flag=42 -XX:+SomeNewThing",
            singleLine = false,
            fieldModifier = Modifier.heightIn(min = 80.dp),
        ) {
            text = it
            onChange(config.copy(custom = it.trim().split(Regex("\\s+")).filter { tok -> tok.isNotBlank() }))
        }
    }
}

// ─── Live preview ─────────────────────────────────────────────────────────

@Composable
private fun ArgsPreviewBox(config: JvmConfig, javaMajor: Int?, stored: String) {
    val s = strings(PackPageModule.ID)
    val args = remember(config, javaMajor) { config.toArgs(javaMajor) }
    val change = remember(args, stored) { argsChange(stored, args) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Symbol(NxIcon.Code, null, tint = NxColor.lead(),
                modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            NxText(s.text("jvmPreviewFlagsCount", args.size),
                color = NxInk.quiet,
                style = NxType.labelMedium,
                fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        NxSurface(
            kind = SurfaceKind.Field,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp, max = 110.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                NxText(
                    args.joinToString(" "),
                    color = NxInk.main,
                    fontFamily = NxType.mono,
                    style = NxType.bodySmall,
                )
            }
        }
        // A line each in a height that does not change, so choosing a flag moves nothing under the pointer.
        Spacer(Modifier.height(4.dp))
        ChangeLine("+", change.added, NxColor.status(Status.Success))
        ChangeLine("-", change.dropped, NxColor.status(Status.Error))
    }
}

/** The flags the pack gets or loses with what is composed, blank where there are none. */
@Composable
private fun ChangeLine(sign: String, flags: List<String>, color: Color) = NxText(
    if (flags.isEmpty()) "" else "$sign ${flags.joinToString(" ")}",
    color = color,
    fontFamily = NxType.mono,
    style = NxType.bodySmall,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

/** What a set of arguments changes in the ones a pack has. */
internal class ArgsChange(val added: List<String>, val dropped: List<String>)

internal fun argsChange(stored: String, composed: List<String>): ArgsChange {
    val before = stored.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return ArgsChange(added = composed - before.toSet(), dropped = before - composed.toSet())
}

// ─── Reusable widgets ─────────────────────────────────────────────────────

@Composable
private fun SliderField(
    label: String,
    hint: String,
    /** Null while the JVM sets it, and the slider stands at [unset]. */
    value: Int?,
    unset: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    display: (Int) -> String,
    onChange: (Float) -> Unit,
) {
    val s = strings(PackPageModule.ID)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NxText(label, color = NxInk.main, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f))
            NxText(value?.let(display) ?: s.text("packSettingsJvmArgsDefault"), color = NxColor.lead(), fontFamily = NxType.mono)
        }
        NxSliderTrack(
            value = (value ?: unset).toFloat(),
            range = valueRange,
            onValueChange = { onChange(snapToSteps(it, valueRange, steps)) },
            modifier = Modifier.fillMaxWidth(),
        )
        NxText(hint, color = NxInk.quiet,
            style = NxType.bodySmall)
    }
}

@Composable
private fun ToggleField(label: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            NxText(label, color = NxInk.main, fontWeight = FontWeight.Bold)
            NxText(hint, color = NxInk.quiet,
                style = NxType.bodySmall)
        }
        NxSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun IntInput(
    label: String,
    hint: String,
    value: Int?,
    placeholder: String,
    onChange: (Int?) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value?.toString() ?: "") }
    Column {
        NxText(label, color = NxInk.main, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        NxField(
            value = text,
            onValueChange = {
                text = it.filter { c -> c.isDigit() }
                onChange(text.toIntOrNull())
            },
            placeholder = placeholder,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        NxText(hint, color = NxInk.quiet,
            style = NxType.bodySmall)
    }
}

/** [x] moved to the nearest of the [steps] marks between the ends of [range], the way a stepped slider reports it. */
private fun snapToSteps(x: Float, range: ClosedFloatingPointRange<Float>, steps: Int): Float {
    if (steps <= 0) return x
    val gap = (range.endInclusive - range.start) / (steps + 1)
    return range.start + Math.round((x - range.start) / gap) * gap
}

/** A field with what it is for above it, in the label role. */
@Composable
private fun LabelledField(
    label: String,
    value: String,
    placeholder: String,
    singleLine: Boolean = true,
    fieldModifier: Modifier = Modifier,
    onValueChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NxText(label, color = NxInk.quiet, style = NxType.labelMedium)
        NxField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            singleLine = singleLine,
            modifier = Modifier.fillMaxWidth().then(fieldModifier),
        )
    }
}
