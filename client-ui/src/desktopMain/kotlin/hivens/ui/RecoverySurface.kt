package hivens.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import hivens.config.Branding
import hivens.core.data.ModuleId
import hivens.i18n.api.I18nKeys
import hivens.i18n.api.Translator
import hivens.launcher.platform.AppRelauncher
import hivens.ui.bootstrap.RecoveryIo
import hivens.ui.diag.UiRecoverySignal
import hivens.ui.i18n.NexiraStrings
import hivens.ui.press.Button
import hivens.ui.press.OutlinedButton
import hivens.ui.press.TextButton
import hivens.ui.press.pressCursor
import hivens.widget.api.BootValues
import java.nio.file.Path
import java.util.Locale

/**
 * Boot recovery surface, shown instead of the shell when the entry point resolves
 * a recovery request (see hivens.ui.diag.UiRecoverySignal + Main.runShellWithRecovery):
 * either a user asked for it (env / --recovery / marker / hold-key) or the crash
 * loop latched it.
 *
 * Deliberately self-contained: it touches NO launcher services, NxTheme, widget kernel, or
 * settings service -- those are exactly what a recovery boot distrusts (and, on a
 * user-requested recovery, boot is skipped entirely so none of them exist). It
 * reads and writes settings.json through the raw [RecoveryIo], and is worded in
 * what the language module answered before the boot, from the shipped words and
 * the person's translation files, which a file it cannot read costs only that
 * file.
 *
 * It offers what recovers a launcher an environment breaks: toggle a system module
 * off (tray on a DE without SNI, skinema when its natives fail, ...), reset a
 * corrupted layout, appearance, widget content or settings, then continue -- which
 * relaunches the process, since cached-at-boot settings only take effect in a fresh
 * one. Every reset is a delete with no undo, so every one of them asks first and
 * says what it takes.
 */
@Composable
fun RecoveryWindow(
    dataDir: Path,
    reason: UiRecoverySignal.RecoveryReason,
    onExit: () -> Unit,
    /**
     * The words the surface is drawn in, see [recoveryWords].
     *
     * A crash screen in a language the user did not choose is a crash screen
     * they cannot act on, and the boot threshold already takes the same care.
     * It stays a parameter rather than a lookup so the surface still renders with
     * no settings at all, which is the case a user-requested recovery boot is.
     */
    words: Translator,
) {
    val s = remember(words) { words.strings(NexiraStrings.NAMESPACE) }
    var disabled by remember { mutableStateOf(RecoveryIo.readDisabledModules(dataDir)) }
    var relaunchFailed by remember { mutableStateOf(false) }
    val windowState = rememberWindowState(position = WindowPosition(Alignment.Center))

    // A crash-latched entry keeps the failure-framed copy; a user request gets the
    // neutral recovery copy. The controls are identical either way.
    val crash = reason == UiRecoverySignal.RecoveryReason.CrashLoop
    val title = if (crash) s.text("recoverySafeModeTitle") else s.text("recoveryTitle")
    val body = if (crash) s.text("recoverySafeModeBody") else s.text("recoveryBody")

    fun setDisabled(id: String, off: Boolean) {
        disabled = if (off) disabled + id else disabled - id
        RecoveryIo.writeDisabledModules(dataDir, disabled)
    }

    // Each reset deletes a file and none of them can be undone, so each says what
    // it takes before it takes it. Held as data because the three of them used to
    // be three bare buttons labelled with a single word, and the one labelled
    // Customization deleted the user's widget notes.
    val resets = remember(s) {
        listOf(
            Reset(s.text("recoveryResetLayout"), s.text("recoveryResetLayoutBody")) { RecoveryIo.resetLayout(dataDir) },
            Reset(s.text("recoveryResetCustomization"), s.text("recoveryResetCustomizationBody")) { RecoveryIo.resetCustomization(dataDir) },
            Reset(s.text("recoveryResetWidgetState"), s.text("recoveryResetWidgetStateBody")) { RecoveryIo.resetWidgetState(dataDir) },
            Reset(s.text("recoveryResetSettings"), s.text("recoveryResetSettingsBody")) { RecoveryIo.resetSettings(dataDir) },
        )
    }
    var pending by remember { mutableStateOf<Reset?>(null) }

    Window(onCloseRequest = onExit, state = windowState, title = Branding.TITLE) {
        MaterialTheme(colorScheme = darkColorScheme()) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = 560.dp),
                    )

                    Text(s.text("recoveryModulesHeading"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    ModuleId.entries.forEach { module ->
                        val label = when (module) {
                            ModuleId.Tray -> s.text("recoveryModuleTray")
                            ModuleId.Notify -> s.text("recoveryModuleNotify")
                            ModuleId.Skinema -> s.text("recoveryModuleSkinema")
                            ModuleId.Keyring -> s.text("recoveryModuleKeyring")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Switch(checked = module.id in disabled, onCheckedChange = { setDisabled(module.id, it) }, modifier = Modifier.pressCursor())
                            Text(label, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    Text(s.text("recoveryResetsHeading"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    // FlowRow, not Row: the labels name what they clear, which in a
                    // declined language is wider than the window at the default size.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement   = Arrangement.spacedBy(8.dp),
                    ) {
                        resets.forEach { reset ->
                            OutlinedButton(onClick = { pending = reset }) { Text(reset.label) }
                        }
                    }

                    if (relaunchFailed) {
                        Text(s.text("recoveryRelaunchFailed"), color = MaterialTheme.colorScheme.error)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { if (AppRelauncher.relaunch()) onExit() else relaunchFailed = true }) {
                            Text(s.text("recoveryContinue"))
                        }
                        OutlinedButton(onClick = onExit) { Text(s.text("recoverySafeModeQuit")) }
                    }

                    pending?.let { reset ->
                        AlertDialog(
                            onDismissRequest = { pending = null },
                            title = { Text(s.text("recoveryResetConfirmTitle", reset.label)) },
                            text  = { Text(reset.body, style = MaterialTheme.typography.bodyMedium) },
                            confirmButton = {
                                TextButton(onClick = {
                                    reset.run()
                                    // The settings reset keeps disabledModules, so the
                                    // switches above have to be re-read rather than assumed.
                                    disabled = RecoveryIo.readDisabledModules(dataDir)
                                    pending = null
                                }) {
                                    Text(s.text("recoveryResetConfirm"), color = MaterialTheme.colorScheme.error)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { pending = null }) { Text(s.text("editorCancel")) }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The words the recovery surface is drawn in: the boot window's, where the language module answered
 * them before the boot, and the launcher's own shipped words in the system's language where it did not,
 * a document that leaves it out or a module that failed say. Recovery is the floor under every module,
 * so it speaks without one.
 */
internal fun recoveryWords(boot: BootValues): Translator =
    boot[I18nKeys.Words] ?: NexiraStrings.translator(Locale.getDefault().language)

/**
 * One reset the surface offers: what it is called, what it deletes, and the call
 * that does it. The name and the warning travel with the action so a button can
 * neither be labelled with a word that does not describe what it clears, nor be
 * wired up without one.
 */
private class Reset(val label: String, val body: String, val run: () -> Unit)
