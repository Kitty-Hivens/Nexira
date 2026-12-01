package hivens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import hivens.config.Branding
import hivens.i18n.api.I18nKeys
import hivens.i18n.api.Translator
import hivens.launcher.platform.AppRelauncher
import hivens.look.manager.api.LookProvision
import hivens.ui.diag.UiRecoverySignal
import hivens.ui.i18n.NexiraStrings
import hivens.ui.theme.NxColor
import hivens.ui.theme.Status
import hivens.ui.threshold.BootHead
import hivens.ui.threshold.HEAD_HEIGHT
import hivens.ui.threshold.HEAD_TOP
import hivens.ui.threshold.RecoveryDesktop
import hivens.ui.threshold.RecoveryWords
import hivens.widget.api.BootValues
import java.nio.file.Path
import java.util.Locale

/**
 * Boot recovery, shown instead of the shell when the entry point resolves a recovery request (see
 * hivens.ui.diag.UiRecoverySignal + Main.runShellWithRecovery): a person asked for it (env / --recovery / marker /
 * hold-key), or the interface crashed until the crash loop latched it, [crash] being the last crash.
 *
 * The same desktop a failed boot draws ([RecoveryDesktop]): the system modules to switch off, the resets, the log,
 * the crash where there is one, and the dialog that continues to a normal start by starting the launcher again, since
 * settings cached at boot only take effect in a fresh process. It works on the files alone and touches no service,
 * which is what recovery distrusts.
 *
 * Drawn in the look the modules answered before the boot where the person asked for recovery, and in the base look of
 * every axis after a crash loop, which the look itself may have caused. Worded in [words].
 */
@Composable
fun RecoveryWindow(
    dataDir: Path,
    logsDir: Path,
    reason: UiRecoverySignal.RecoveryReason,
    crash: Throwable?,
    onExit: () -> Unit,
    /**
     * The words the surface is drawn in, see [recoveryWords]. A parameter rather than a lookup so the surface still
     * renders with no settings at all, which is the case a user-requested recovery boot is.
     */
    words: Translator,
    /** What the modules answered before the boot, whose look a requested recovery is drawn in. */
    boot: BootValues,
) {
    val strings = remember(words) { words.strings(NexiraStrings.NAMESPACE) }
    val crashed = reason == UiRecoverySignal.RecoveryReason.CrashLoop
    val look = remember(boot, crashed) { if (crashed) LookProvision.NONE else ShellLookValues.Look.atBoot(boot) }
    val windowState = rememberWindowState(position = WindowPosition(Alignment.Center), size = DpSize(1200.dp, 820.dp))

    Window(onCloseRequest = onExit, state = windowState, title = Branding.TITLE) {
        look.Provide {
            BoxWithConstraints(Modifier.fillMaxSize().background(NxColor.page), contentAlignment = Alignment.TopCenter) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = maxHeight * HEAD_TOP)) {
                    BootHead()
                }
                RecoveryDesktop(
                    strings = strings,
                    words = RecoveryWords(
                        notice = strings.text(if (crashed) "recoverySafeModeTitle" else "recoveryTitle"),
                        noticeAccent = if (crashed) NxColor.status(Status.Error) else NxColor.lead(),
                        dialog = strings.text(if (crashed) "thresholdWindowError" else "thresholdWindowRecovery"),
                        proceed = strings.text("recoveryContinue"),
                    ),
                    dataDir = dataDir,
                    logsDir = logsDir,
                    error = crash,
                    onProceed = { AppRelauncher.relaunch().also { if (it) onExit() } },
                    onQuit = onExit,
                    top = maxHeight * HEAD_TOP + HEAD_HEIGHT,
                )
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
