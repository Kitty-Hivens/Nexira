package dev.hivens.settings.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.actions.ActionRing
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxAlertDialog
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxChoiceChip
import dev.hivens.ui.nx.NxField
import dev.hivens.ui.nx.NxSection
import dev.hivens.ui.nx.NxToggle
import dev.hivens.ui.press.OutlinedButton
import dev.hivens.widget.api.FileRequest
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.pickFiles
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.SettingsChange
import dev.hivens.news.api.NewsKeys
import dev.hivens.news.api.NewsRequest
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackUpdateSettings
import dev.hivens.packs.api.RuntimeChangePolicy
import dev.hivens.update.api.LauncherUpdateMode
import dev.hivens.update.api.LauncherUpdateSettings
import dev.hivens.update.api.ReleaseChannel
import dev.hivens.update.api.UpdateKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.system.exitProcess
import kotlin.time.Duration.Companion.milliseconds
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status

private val log = LoggerFactory.getLogger("AdvancedSection")

/**
 * Everything a user reaches for once the defaults stop fitting, on three planes per
 * the island model: what updates itself (the launcher and the packs it installed),
 * what a launch is handed (heap, JVM args, the version string the protocol sees),
 * and where the data lives.
 *
 * These knobs used to sit behind a master switch labelled "experimental", which
 * defaulted on and therefore said nothing about any of them, while gating, among
 * others, the heap every instance launches with. Each one now stands on its own
 * default. What is genuinely experimental is the SmartyCraft client auto-sync, and
 * it lives beside the rest of the SmartyCraft controls.
 *
 * The data-directory move is scheduled on restart through the host's actions (the copy runs
 * on next start, before [PlatformPaths] is consulted), so this screen only persists
 * the intent and prompts to restart.
 */
@Composable
internal fun AdvancedSection(
    paths: PlatformPaths,
    form: SettingsFormState,
    save: () -> Unit,
) {
    val s = strings(SettingsPageModule.ID)
    val host = rememberHostActions()

    var pendingTarget by remember { mutableStateOf<Path?>(null) }
    var showError     by remember { mutableStateOf<String?>(null) }
    var desktopDone   by remember { mutableStateOf(false) }
    val moveScope     = rememberCoroutineScope()
    val pick = rememberScopedCommand(WindowKeys.PickFiles)
    // The launcher's own update keeps these in its own settings, and a launcher brought together without it has none.
    val update = rememberScopedSource(UpdateKeys.Settings).valueOrNull()
    val changeUpdate = rememberScopedCommand(UpdateKeys.UpdateSettings)
    // The same for the packs' own update.
    val packs = rememberScopedSource(PackKeys.Settings).valueOrNull()
    val changePacks = rememberScopedCommand(PackKeys.UpdateSettings)
    fun changed(next: (LauncherUpdateSettings) -> LauncherUpdateSettings) {
        changeUpdate?.invoke(SettingsChange { next(it) })
    }

    // Nothing here updates by itself where neither module is brought in, and an empty plane is not drawn for it.
    if (update != null || packs != null || host.menuEntrySupported) {
        NxSection(s.text("settingsSectionUpdates")) {
            if (update != null) {
                // On maps to Beta, previews and betas, off to Release. Nightlies are a line in the file, never offered here.
                NxToggle(s.text("settingsPreReleases"), update.channel != ReleaseChannel.Release, description = s.text("settingsPreReleasesDesc")) { on ->
                    changed { it.copy(channel = if (on) ReleaseChannel.Beta else ReleaseChannel.Release) }
                }

                PickerBlock(s.text("settingsLauncherUpdates"), s.text("settingsLauncherUpdatesDesc")) {
                    NxChoiceChip(s.text("settingsLauncherUpdatesAsk"), update.mode == LauncherUpdateMode.Ask) {
                        changed { it.copy(mode = LauncherUpdateMode.Ask) }
                    }
                    NxChoiceChip(s.text("settingsLauncherUpdatesBackground"), update.mode == LauncherUpdateMode.Background) {
                        changed { it.copy(mode = LauncherUpdateMode.Background) }
                    }
                    NxChoiceChip(s.text("settingsLauncherUpdatesAtStart"), update.mode == LauncherUpdateMode.AtStart) {
                        changed { it.copy(mode = LauncherUpdateMode.AtStart) }
                    }
                }

                NxToggle(s.text("settingsMandatoryUpdates"), update.mandatory, description = s.text("settingsMandatoryUpdatesDesc"), icon = NxIcon.Update) { on ->
                    changed { it.copy(mandatory = on) }
                }
            }

            if (packs != null) {
                fun packsChanged(next: (PackUpdateSettings) -> PackUpdateSettings) {
                    changePacks?.invoke(SettingsChange { next(it) })
                }
                NxToggle(s.text("settingsAutoUpdatePacks"), packs.auto, description = s.text("settingsAutoUpdatePacksDesc"), icon = NxIcon.CloudDownload) { on ->
                    packsChanged { it.copy(auto = on) }
                }

                // The policy governs the pass alone, so it is shown only while the pass can run.
                if (packs.auto) {
                    PickerBlock(s.text("settingsAmberPolicy"), s.text("settingsAmberPolicyDesc")) {
                        NxChoiceChip(s.text("settingsAmberPolicyAsk"), packs.runtimeChange == RuntimeChangePolicy.Ask) {
                            packsChanged { it.copy(runtimeChange = RuntimeChangePolicy.Ask) }
                        }
                        NxChoiceChip(s.text("settingsAmberPolicyApply"), packs.runtimeChange == RuntimeChangePolicy.SnapshotThenApply) {
                            packsChanged { it.copy(runtimeChange = RuntimeChangePolicy.SnapshotThenApply) }
                        }
                        NxChoiceChip(s.text("settingsAmberPolicyHold"), packs.runtimeChange == RuntimeChangePolicy.Hold) {
                            packsChanged { it.copy(runtimeChange = RuntimeChangePolicy.Hold) }
                        }
                    }
                }
            }

            // Carry-over from the removed update-manager window: install a .desktop menu
            // entry (Linux/AppImage). A plain relocated action, NOT a designed OS-
            // integration feature: that redesign is a separate task.
            if (host.menuEntrySupported) {
                NxButton(
                    label   = if (desktopDone) s.text("updateManagerDesktopDone") else s.text("updateManagerInstallDesktop"),
                    style   = NxButtonStyle.Secondary,
                    compact = true,
                    enabled = !desktopDone,
                    onClick = {
                        moveScope.launch {
                            withContext(Dispatchers.IO) { host.installMenuEntry() }
                                .onSuccess { desktopDone = true }
                                .onFailure { log.warn("desktop entry install failed", it) }
                        }
                    },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    NxSection(s.text("settingsSectionLaunch")) {
        NxToggle(s.text("settingsAdaptiveMemory"), form.adaptiveMemoryEnabled, description = s.text("settingsAdaptiveMemoryDesc"), icon = NxIcon.Memory) {
            form.adaptiveMemoryEnabled = it; save()
        }

        NxToggle(s.text("settingsJvmBuilder"), form.jvmBuilderEnabled, description = s.text("settingsJvmBuilderDesc"), icon = NxIcon.Tune) {
            form.jvmBuilderEnabled = it; save()
        }

    }

    Spacer(Modifier.height(16.dp))

    NewsAddresses()

    if (host.dataDirMoveSupported) NxSection(s.text("settingsSectionDataDir")) {
        NxText(s.text("settingsDataDirCurrent"), style = NxType.bodySmall, color = NxInk.quiet)
        NxText(
            text       = paths.dataDir.toAbsolutePath().toString(),
            color      = NxInk.main,
            fontWeight = FontWeight.SemiBold,
            style      = NxType.bodyMedium,
        )
        NxButton(
            label   = s.text("settingsDataDirMove"),
            style   = NxButtonStyle.Secondary,
            compact = true,
            enabled = pick != null,
            onClick = {
                val pick = pick ?: return@NxButton
                showError = null
                moveScope.launch {
                    // The window's dialog is filekit's, which uses xdg-desktop-portal on
                    // Linux (native Hyprland / KDE / GNOME picker), IFileDialog on Windows,
                    // NSOpenPanel on macOS. The ProGuard keep on io.github.vinceglb.filekit.**
                    // is what makes the directory-hint overload survive shrinking. Without it
                    // the button of a shrunk build does nothing at all.
                    val request = FileRequest(
                        title     = s.text("settingsDataDirMove"),
                        directory = true,
                        startIn   = paths.dataDir.toString(),
                    )
                    val pickedFiles = pickFiles(pick, request).getOrElse { ex ->
                        // Surface the failure so a "dead button" stops looking dead.
                        log.warn("directory picker failed", ex)
                        showError = s.text("settingsDataDirErrorPickerFailed", ex.message ?: ex.javaClass.simpleName)
                        return@launch
                    }
                    val pickedPath = pickedFiles.firstOrNull()?.path ?: return@launch

                    val picked = Paths.get(pickedPath)
                    if (picked.toAbsolutePath().normalize() == paths.dataDir.toAbsolutePath().normalize()) {
                        showError = s.text("settingsDataDirErrorSamePath")
                        return@launch
                    }
                    val populated = withContext(Dispatchers.IO) {
                        runCatching {
                            Files.exists(picked) && Files.list(picked).use { it.findAny().isPresent }
                        }.getOrDefault(false)
                    }
                    if (populated) {
                        showError = s.text("settingsDataDirErrorNotEmpty")
                        return@launch
                    }
                    pendingTarget = picked
                }
            },
        )
        if (showError != null) {
            NxText(showError!!, style = NxType.bodySmall, color = NxColor.status(Status.Error))
        }
    }

    if (pendingTarget != null) {
        val target = pendingTarget!!
        val container = NxColor.depth(NxColor.floating)
        OnFill(container) {
            NxAlertDialog(
                onDismissRequest = { pendingTarget = null },
                paneTitle        = s.text("settingsDataDirConfirmTitle"),
                title = { NxText(s.text("settingsDataDirConfirmTitle")) },
                text  = {
                    NxText(s.text("settingsDataDirConfirmBody", 
                        paths.dataDir.toAbsolutePath().toString(),
                        target.toAbsolutePath().toString(),
                    ))
                },
                confirmButton = {
                    NxButton(label = s.text("settingsDataDirQuitNow"), onClick = {
                        val ok = host.scheduleDataDirMove(paths.dataDir.toString(), target.toString())
                        if (ok) {
                            ActionRing.record("Data-dir move scheduled: ${paths.dataDir} -> $target -- quitting for restart")
                            // Hard exit: the user explicitly clicked "Quit now". The pending move
                            // applies only after restart, so a clean process termination is right.
                            exitProcess(0)
                        } else {
                            // Schedule refused (target validation raced); let the user re-pick.
                            pendingTarget = null
                        }
                    })
                },
                dismissButton = {
                    OutlinedButton(onClick = { pendingTarget = null }, shape = NxShapes.control) {
                        NxText(s.text("settingsDataDirCancel"))
                    }
                },
                containerColor    = container,
                titleContentColor = NxInk.main,
                textContentColor  = NxInk.quiet,
            )
        }
    }
}

/** A field for the address of each news channel that takes one, nothing where no channel does. A blank address is a channel switched off. */
@Composable
private fun NewsAddresses() {
    val s = strings(SettingsPageModule.ID)
    val channels = rememberScopedSource(NewsKeys.Channels).valueOrNull().orEmpty().filter { it.address != null }
    val ask = rememberScopedCommand(NewsKeys.Ask)
    if (channels.isEmpty() || ask == null) return
    NxSection(s.text("settingsSectionNews")) {
        channels.forEach { channel ->
            key(channel.id) {
                var typed by remember { mutableStateOf(channel.address.orEmpty()) }
                // Read as the page is left too, with whatever was typed and not settled yet.
                val kept by rememberUpdatedState(channel.address.orEmpty())
                fun save() {
                    if (typed.trim() != kept) ask(NewsRequest.SetAddress(channel.id, typed))
                }
                DisposableEffect(Unit) { onDispose { save() } }
                LaunchedEffect(typed) {
                    delay(400.milliseconds)
                    save()
                }
                NxText(strings(channel.module).text(channel.label), color = NxInk.main, fontWeight = FontWeight.Medium)
                NxText(s.text("settingsNewsAddressDesc"), style = NxType.bodySmall, color = NxInk.quiet)
                NxField(
                    value         = typed,
                    onValueChange = { typed = it },
                    placeholder   = ADDRESS_PLACEHOLDER,
                    modifier      = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** A URL needs no translation. */
private const val ADDRESS_PLACEHOLDER = "https://example.com/rss.xml"
