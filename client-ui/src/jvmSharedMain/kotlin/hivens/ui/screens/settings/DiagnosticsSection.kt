package hivens.ui.screens.settings

import hivens.ui.screens.settingsScreens
import hivens.ui.nx.NxText
import hivens.ui.theme.NxType
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import hivens.config.Branding
import hivens.launcher.diag.DiagnosticBundle
import hivens.launcher.diag.IssueReporter
import hivens.ui.i18n.nexiraStrings
import hivens.ui.platform.rememberHostActions
import hivens.launcher.platform.PlatformPaths
import hivens.ui.diag.reportPrompts
import hivens.ui.nx.NxButton
import hivens.ui.nx.NxButtonStyle
import hivens.ui.nx.NxNavRow
import hivens.ui.nx.NxSection
import hivens.ui.icons.NxIcon
import hivens.ui.puppet.PuppetClick
import hivens.widget.api.SystemKeys
import hivens.widget.api.rememberScopedCommand
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import java.nio.file.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import hivens.ui.theme.NxInk
import hivens.ui.theme.NxColor
import hivens.ui.theme.Status

/**
 * Beacon diagnostic surface + About link.
 *
 * Diagnostics plane: open logs / crash-reports folders, generate a redacted
 * diagnostic bundle ZIP (lazy-busy gated so a double-tap doesn't fire two parallel
 * writes), and after one exists, open the GitHub issue template prefilled with bundle
 * metadata.
 *
 * About link at the bottom: a standalone shortcut to the AboutScreen, self-describing
 * with version + license, so it carries no section header of its own.
 */
@Composable
internal fun DiagnosticsSection(
    paths: PlatformPaths,
    onOpenAbout: () -> Unit,
) {
    val s = nexiraStrings()
    val host = rememberHostActions()
    val openFolder = rememberScopedCommand(SystemKeys.OpenFolder)
    val openFile = rememberScopedCommand(SystemKeys.OpenFile)
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val copyText = rememberScopedCommand(SystemKeys.CopyText)
    val renderBackend by rememberUpdatedState(rememberScopedSource(SystemKeys.RenderBackend).valueOrNull() ?: "unknown")
    // Read at bundle time rather than composition time: recovery can switch a
    // module off mid-session, and the bundle should say what is off now.
    val settingsService = settingsScreens().settings
    val disabledModules = { settingsService.getSettings().disabledModules }

    // Beacon: one-click ZIP for support -- bundles redacted logs, crash reports, action
    // ring and system info. Generation runs off the Compose UI thread (a 200 MB log cap
    // is enough to freeze Settings for a beat); while busy the button is disabled so a
    // double click doesn't fire two parallel writes. The GitHub-Issue button enables
    // only after a bundle exists this session.
    //
    // The three below live as long as the write does, on the process rather than on
    // this section (see [BundleState]).
    var lastBundlePath by BundleState.lastPath
    var bundleBusy     by BundleState.busy
    // Why the bundle could not be made. Swallowing it left a button that visibly
    // did nothing: it re-enabled, no file opened, and the reason -- a full disk,
    // a read-only data dir -- was known and thrown away.
    var bundleError    by BundleState.error
    // The app's scope, not the composition's. Writing the archive does not stop
    // because the reader switched category, and on the composition's scope that
    // switch cancelled it mid-ZIP and left a partial file with the flag raised.
    val bundleScope = settingsScreens().appScope

    // One implementation for the button and the automation hook. They were two,
    // and had already drifted: the hook reported no failure and revealed nothing.
    fun createBundle(reveal: Boolean) {
        if (bundleBusy) return
        bundleBusy = true
        bundleError = null
        bundleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    runCatching { DiagnosticBundle.create(paths, disabledModules(), renderBackend) }
                }.onSuccess { zip ->
                    lastBundlePath = zip
                    if (reveal) openFile?.invoke(zip.parent.toString())
                }.onFailure { bundleError = it.message ?: it::class.simpleName }
            } finally {
                bundleBusy = false
            }
        }
    }

    fun reportOnGithub() {
        val zip = lastBundlePath ?: return
        val open = openUrl ?: return
        val _ = runCatching {
            // Copy the path so the user can drag-attach from the
            // file manager OR paste it into a comment.
            copyText?.invoke(zip.toString())
            open(IssueReporter.bundleIssueUrl(zip, s.reportPrompts()))
        }
    }

    NxSection(s.text("settingsSectionDiagnostics")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                NxButton(
                    label    = s.text("settingsOpenLogs"),
                    onClick  = { openFolder?.invoke(paths.logsDir.toString()) },
                    modifier = Modifier.fillMaxWidth(),
                    style    = NxButtonStyle.Secondary,
                    enabled  = openFolder != null,
                )
            }
            Box(Modifier.weight(1f)) {
                NxButton(
                    label    = s.text("settingsOpenCrashReports"),
                    onClick  = { openFolder?.invoke(paths.crashDir.toString()) },
                    modifier = Modifier.fillMaxWidth(),
                    style    = NxButtonStyle.Secondary,
                    enabled  = openFolder != null,
                )
            }
            PuppetClick("settings.openLogsDir", enabled = openFolder != null)      { openFolder?.invoke(paths.logsDir.toString()) }
            PuppetClick("settings.openCrashReports", enabled = openFolder != null) { openFolder?.invoke(paths.crashDir.toString()) }
        }

        // Bundle + GitHub button row, with the hint kept tight to it.
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) {
                    NxButton(
                        label    = s.text("settingsCreateDiagnosticBundle"),
                        onClick  = { createBundle(reveal = true) },
                        modifier = Modifier.fillMaxWidth(),
                        style    = NxButtonStyle.Secondary,
                        enabled  = !bundleBusy,
                    )
                }
                Box(Modifier.weight(1f)) {
                    NxButton(
                        label    = s.text("settingsReportOnGithub"),
                        onClick  = { reportOnGithub() },
                        modifier = Modifier.fillMaxWidth(),
                        style    = NxButtonStyle.Secondary,
                        enabled  = lastBundlePath != null && openUrl != null,
                    )
                }
                // No reveal under automation: a file manager opening on top of the
                // window is not something a scripted run can dismiss.
                PuppetClick("settings.createDiagBundle", enabled = !bundleBusy) { createBundle(reveal = false) }
                PuppetClick("settings.reportOnGithub", enabled = lastBundlePath != null && openUrl != null) { reportOnGithub() }
            }
            Spacer(Modifier.height(4.dp))
            NxText(
                text     = s.text("settingsDiagnosticBundleHint"),
                style    = NxType.bodySmall,
                color    = NxInk.quiet,
                modifier = Modifier.padding(start = 8.dp),
            )
            bundleError?.let { reason ->
                NxText(
                    text     = reason,
                    style    = NxType.bodySmall,
                    color    = NxColor.status(Status.Error),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }

        // Restart into the boot recovery surface -- disable a broken module or
        // reset corrupted state when the shell starts but misbehaves.
        if (host.restartSupported) {
            NxButton(
                label    = s.text("recoveryRestartInApp"),
                onClick  = { host.restartIntoRecovery(paths.dataDir.toString()) },
                modifier = Modifier.fillMaxWidth(),
                style    = NxButtonStyle.Secondary,
            )
            PuppetClick("settings.restartRecovery") { host.restartIntoRecovery(paths.dataDir.toString()) }
        }
    }

    Spacer(Modifier.height(16.dp))

    PuppetClick("settings.openAbout") { onOpenAbout() }
    NxNavRow(
        icon     = NxIcon.Info,
        title    = Branding.TITLE,
        subtitle = "v${Branding.VERSION.removePrefix("v")} — GPLv3",
        onClick  = onOpenAbout,
    )
}

/**
 * What the bundle button knows, held for the process. The write runs on the app
 * scope so that switching category does not cancel it, and this section's own
 * remembered state was gone by the time it finished: coming back found the button
 * enabled with a write still running, so a second ZIP started beside the first,
 * and the finished one's path landed nowhere, leaving "Report on GitHub" off.
 */
private object BundleState {
    val busy = mutableStateOf(false)
    val lastPath = mutableStateOf<Path?>(null)
    val error = mutableStateOf<String?>(null)
}
