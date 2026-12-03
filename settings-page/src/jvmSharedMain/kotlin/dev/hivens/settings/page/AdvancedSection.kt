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
import dev.hivens.config.ExperimentalProtocolOverride
import dev.hivens.config.Protocol
import dev.hivens.core.data.AmberUpdatePolicy
import dev.hivens.core.data.LauncherUpdateMode
import dev.hivens.core.diag.ActionRing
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
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.ui.puppet.PuppetField
import dev.hivens.ui.puppet.PuppetToggle
import dev.hivens.widget.api.FileRequest
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.pickFiles
import dev.hivens.widget.api.rememberScopedCommand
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
 * The data-directory move is scheduled on restart via [DataDirMover] (the copy runs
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
    // What each debounced field below last saved, so its effect saves a change and
    // nothing else. Compared with the settings as the screen opened, a field cleared
    // after a save matched them again and the clear was never written.
    var savedMimic    by remember { mutableStateOf(form.mimicVersionText) }
    var savedNewsFeed by remember { mutableStateOf(form.altNewsFeedUrl) }
    // Leaving the category, or Settings, cancels those two effects with whatever
    // they had not written yet, and coming back found nothing to save because the
    // field already held the text. Written on the way out instead, as the pack
    // settings sheet does with its own settling edit.
    val currentSave by rememberUpdatedState(save)
    DisposableEffect(Unit) {
        onDispose {
            if (form.mimicVersionText != savedMimic || form.altNewsFeedUrl != savedNewsFeed) currentSave()
        }
    }

    NxSection(s.text("settingsSectionUpdates")) {
        NxToggle(s.text("settingsPreReleases"), form.preReleasesEnabled, description = s.text("settingsPreReleasesDesc")) {
            form.preReleasesEnabled = it; save()
        }

        PickerBlock(s.text("settingsLauncherUpdates"), s.text("settingsLauncherUpdatesDesc")) {
            NxChoiceChip(s.text("settingsLauncherUpdatesAsk"), form.launcherUpdates == LauncherUpdateMode.Ask) {
                form.launcherUpdates = LauncherUpdateMode.Ask; save()
            }
            NxChoiceChip(s.text("settingsLauncherUpdatesBackground"), form.launcherUpdates == LauncherUpdateMode.Background) {
                form.launcherUpdates = LauncherUpdateMode.Background; save()
            }
            NxChoiceChip(s.text("settingsLauncherUpdatesAtStart"), form.launcherUpdates == LauncherUpdateMode.AtStart) {
                form.launcherUpdates = LauncherUpdateMode.AtStart; save()
            }
        }
        LauncherUpdateMode.entries.forEach { mode ->
            PuppetClick("settings.launcherUpdates.${mode.name}") { form.launcherUpdates = mode; save() }
        }

        NxToggle(s.text("settingsMandatoryUpdates"), form.mandatoryUpdates, description = s.text("settingsMandatoryUpdatesDesc"), icon = NxIcon.Update) {
            form.mandatoryUpdates = it; save()
        }
        PuppetToggle("settings.mandatoryUpdates", form.mandatoryUpdates) { form.mandatoryUpdates = it; save() }

        NxToggle(s.text("settingsAutoUpdatePacks"), form.autoUpdatePacks, description = s.text("settingsAutoUpdatePacksDesc"), icon = NxIcon.CloudDownload) {
            form.autoUpdatePacks = it; save()
        }
        PuppetToggle("settings.autoUpdatePacks", form.autoUpdatePacks) { form.autoUpdatePacks = it; save() }

        // Only shown while the unattended pass can run: with auto-update off nothing
        // classifies a build, so the policy governs nothing. Sits flush with the rest
        // of the plane, like every other PickerBlock.
        if (form.autoUpdatePacks) {
            PickerBlock(s.text("settingsAmberPolicy"), s.text("settingsAmberPolicyDesc")) {
                NxChoiceChip(s.text("settingsAmberPolicyAsk"), form.amberUpdatePolicy == AmberUpdatePolicy.Ask) {
                    form.amberUpdatePolicy = AmberUpdatePolicy.Ask; save()
                }
                NxChoiceChip(s.text("settingsAmberPolicyApply"), form.amberUpdatePolicy == AmberUpdatePolicy.SnapshotThenApply) {
                    form.amberUpdatePolicy = AmberUpdatePolicy.SnapshotThenApply; save()
                }
                NxChoiceChip(s.text("settingsAmberPolicyHold"), form.amberUpdatePolicy == AmberUpdatePolicy.Hold) {
                    form.amberUpdatePolicy = AmberUpdatePolicy.Hold; save()
                }
            }
            AmberUpdatePolicy.entries.forEach { policy ->
                PuppetClick("settings.amberPolicy.${policy.name}") { form.amberUpdatePolicy = policy; save() }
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

    NxSection(s.text("settingsSectionLaunch")) {
        NxToggle(s.text("settingsAdaptiveMemory"), form.adaptiveMemoryEnabled, description = s.text("settingsAdaptiveMemoryDesc"), icon = NxIcon.Memory) {
            form.adaptiveMemoryEnabled = it; save()
        }
        PuppetToggle("settings.adaptiveMemory", form.adaptiveMemoryEnabled) { form.adaptiveMemoryEnabled = it; save() }

        NxToggle(s.text("settingsJvmBuilder"), form.jvmBuilderEnabled, description = s.text("settingsJvmBuilderDesc"), icon = NxIcon.Tune) {
            form.jvmBuilderEnabled = it; save()
        }
        PuppetToggle("settings.jvmBuilder", form.jvmBuilderEnabled) { form.jvmBuilderEnabled = it; save() }

        NxToggle(s.text("settingsMimicVersion"), form.mimicOverrideEnabled, description = s.text("settingsMimicVersionDesc"), icon = NxIcon.Tag) {
            form.mimicOverrideEnabled = it; save()
        }
        PuppetToggle("settings.mimicVersion", form.mimicOverrideEnabled) { form.mimicOverrideEnabled = it; save() }

        // The revealed field is debounced (400 ms after the last keystroke) because
        // save() writes the file and applies the value to live protocol traffic, and
        // per-keystroke saves would write the disk once per key and push partial
        // values. The toggle flip persists immediately via its own callback.
        if (form.mimicOverrideEnabled) {
            // Filter at every keystroke: the value flows into a User-Agent header, a
            // JVM system property, and the spawned game's -Dminecraft.launcher.version
            // argv, all of which reject non-ASCII.
            NxField(
                value         = form.mimicVersionText,
                onValueChange = { newValue ->
                    form.mimicVersionText = newValue.filter {
                        @OptIn(ExperimentalProtocolOverride::class)
                        it in Protocol.MIMIC_VERSION_ALLOWED_CHARS
                    }
                },
                placeholder   = s.text("settingsMimicVersionPlaceholder", Protocol.DEFAULT_MIMIC_LAUNCHER_VERSION),
                modifier      = Modifier.fillMaxWidth(),
            )
            PuppetField("settings.mimicVersion.text", form.mimicVersionText) { newValue ->
                form.mimicVersionText = newValue.filter {
                    @OptIn(ExperimentalProtocolOverride::class)
                    it in Protocol.MIMIC_VERSION_ALLOWED_CHARS
                }
            }
            LaunchedEffect(form.mimicVersionText) {
                if (form.mimicVersionText == savedMimic) return@LaunchedEffect
                delay(400.milliseconds)
                save()
                savedMimic = form.mimicVersionText
            }
        }
    }

    Spacer(Modifier.height(16.dp))

    // The news widget's second channel. There is no toggle beside it because the
    // field IS the switch: blank means the channel is not configured and nothing is
    // fetched for it. Debounced like the mimic field, so the file is not written
    // once per keystroke.
    NxSection(s.text("settingsSectionNews")) {
        NxText(s.text("settingsAltNewsFeed"), color = NxInk.main, fontWeight = FontWeight.Medium)
        NxText(
            text  = s.text("settingsAltNewsFeedDesc"),
            style = NxType.bodySmall,
            color = NxInk.quiet,
        )
        NxField(
            value         = form.altNewsFeedUrl,
            onValueChange = { form.altNewsFeedUrl = it },
            placeholder   = ALT_NEWS_FEED_PLACEHOLDER,
            modifier      = Modifier.fillMaxWidth(),
        )
        PuppetField("settings.altNewsFeed", form.altNewsFeedUrl) { form.altNewsFeedUrl = it }
        LaunchedEffect(form.altNewsFeedUrl) {
            if (form.altNewsFeedUrl == savedNewsFeed) return@LaunchedEffect
            delay(400.milliseconds)
            save()
            savedNewsFeed = form.altNewsFeedUrl
        }
    }

    Spacer(Modifier.height(16.dp))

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
                        NxText(s.text("sslWarningCancel"))
                    }
                },
                containerColor    = container,
                titleContentColor = NxInk.main,
                textContentColor  = NxInk.quiet,
            )
        }
    }
}

/** What the alternate-feed field shows while empty. A URL needs no translation. */
private const val ALT_NEWS_FEED_PLACEHOLDER = "https://example.com/rss.xml"
