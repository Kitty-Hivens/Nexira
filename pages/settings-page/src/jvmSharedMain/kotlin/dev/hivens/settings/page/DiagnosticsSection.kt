package dev.hivens.settings.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.app.information.api.AppInformation
import dev.hivens.diagnostics.api.DiagnosticsKeys
import dev.hivens.i18n.api.strings
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxNavRow
import dev.hivens.ui.nx.NxSection
import dev.hivens.ui.icons.NxIcon
import dev.hivens.system.api.SystemKeys
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

/**
 * The folders of the logs and the crash reports, the bundle a person sends with a report and the issue it goes to, the
 * restart into recovery, and the way to the About page.
 */
@Composable
internal fun DiagnosticsSection(
    paths: PlatformPaths,
    onOpenAbout: () -> Unit,
) {
    val s = strings(SettingsPageModule.ID)
    val host = rememberHostActions()
    val openFolder = rememberScopedCommand(SystemKeys.OpenFolder)
    val folders = rememberScopedSource(DiagnosticsKeys.Folders).valueOrNull()
    val bundle = rememberScopedSource(DiagnosticsKeys.Bundle).valueOrNull()
    val makeBundle = rememberScopedAction(DiagnosticsKeys.MakeBundle)
    val reportBundle = rememberScopedAction(DiagnosticsKeys.ReportBundle)

    @Composable
    fun RowScope.Action(word: String, enabled: Boolean, onClick: () -> Unit) = Box(Modifier.weight(1f)) {
        NxButton(
            label    = s.text(word),
            onClick  = onClick,
            modifier = Modifier.fillMaxWidth(),
            style    = NxButtonStyle.Secondary,
            enabled  = enabled,
        )
    }

    NxSection(s.text("settingsSectionDiagnostics")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Action("settingsOpenLogs", enabled = openFolder != null && folders != null) { openFolder?.invoke(folders?.logs.orEmpty()) }
            Action("settingsOpenCrashReports", enabled = openFolder != null && folders != null) { openFolder?.invoke(folders?.crashes.orEmpty()) }
        }

        // The two buttons, with the hint kept tight to them.
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Action("settingsCreateDiagnosticBundle", enabled = makeBundle != null && bundle?.making == false) { makeBundle?.invoke() }
                Action("settingsReportOnGithub", enabled = reportBundle != null && bundle?.file != null) { reportBundle?.invoke() }
            }
            Spacer(Modifier.height(4.dp))
            NxText(
                text     = s.text("settingsDiagnosticBundleHint") + if (bundle?.file == null) " " + s.text("settingsReportNeedsBundle") else "",
                style    = NxType.bodySmall,
                color    = NxInk.quiet,
                modifier = Modifier.padding(start = 8.dp),
            )
            bundle?.failure?.let { reason ->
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
        }
    }

    Spacer(Modifier.height(16.dp))

    NxNavRow(
        icon     = NxIcon.Info,
        title    = AppInformation.found.name,
        subtitle = "v${AppInformation.found.version.removePrefix("v")} — GPLv3",
        onClick  = onOpenAbout,
    )
}
