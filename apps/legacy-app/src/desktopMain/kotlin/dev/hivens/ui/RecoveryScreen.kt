package dev.hivens.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import dev.hivens.app.information.api.AppInformation
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Translator
import dev.hivens.launcher.platform.AppRelauncher
import dev.hivens.look.manager.api.LookProvision
import dev.hivens.recovery.api.Recovery
import dev.hivens.recovery.api.RecoveryIdentity
import dev.hivens.recovery.api.RecoveryKeys
import dev.hivens.recovery.api.RecoveryReason
import dev.hivens.ui.diag.UiRecoverySignal
import dev.hivens.ui.generated.resources.Res
import dev.hivens.ui.generated.resources.icon
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.threshold.LauncherRecoveryActions
import dev.hivens.scope.BootValues
import org.jetbrains.compose.resources.painterResource
import java.nio.file.Path
import java.util.Locale

/**
 * Boot recovery, drawn in the launcher's window instead of the shell when the entry point resolves a recovery request (see
 * dev.hivens.ui.diag.UiRecoverySignal + Main.runShellWithRecovery): a person asked for it (env / --recovery / marker /
 * hold-key), or the interface crashed until the crash loop latched it, [crash] being the last crash.
 *
 * What is drawn is a module's, answered before the boot through [RecoveryKeys.Surface], the same way the boot screen
 * is. The launcher holds the window and decides what goes in it, and this is where it says recovery. An assembly
 * that brings no such module draws the bare page, which is what the boot does with no boot screen.
 *
 * What may be switched off and what may be reset are the launcher's to answer, since they are its own files, and
 * they are handed over named in the person's words. Nothing of this touches a service, which is what recovery
 * distrusts.
 *
 * Drawn in the look the modules answered before the boot where the person asked for recovery, and in the base look of
 * every axis after a crash loop, which the look itself may have caused. Worded in [words].
 */
@Composable
fun RecoveryScreen(
    dataDir: Path,
    logsDir: Path,
    reason: UiRecoverySignal.RecoveryReason,
    crash: Throwable?,
    onExit: () -> Unit,
    /**
     * The words this is drawn in, the surface's and the launcher's own part of it, see [recoveryWords]. A parameter
     * rather than a lookup so it still renders with no settings at all, which is the case a user-requested recovery
     * boot is.
     */
    words: Translator,
    /** What the modules answered before the boot: the look it is drawn in, and the surface that draws it. */
    boot: BootValues,
) {
    val strings = remember(words) { words.strings(NexiraStrings.NAMESPACE) }
    val crashed = reason == UiRecoverySignal.RecoveryReason.CrashLoop
    val look = remember(boot, crashed) { if (crashed) LookProvision.NONE else ShellLookValues.Look.atBoot(boot) }
    val surface = remember(boot) { boot[RecoveryKeys.Surface] }
    // No page under it and no frame around it: the surface fills the window and paints its own. What is decided
    // here is which look is in force, which is not a drawing.
    CompositionLocalProvider(LocalTranslator provides words) {
        look.Provide {
            surface?.Draw(
                Recovery(
                    reason = if (crashed) RecoveryReason.CrashLoop else RecoveryReason.Asked,
                    identity = RecoveryIdentity(painterResource(Res.drawable.icon), AppInformation.found.name),
                    crash = crash,
                    dataDir = dataDir,
                    logsDir = logsDir,
                    actions = remember(dataDir, strings) {
                        LauncherRecoveryActions(
                            dataDir = dataDir,
                            strings = strings,
                            onProceed = { AppRelauncher.relaunch().also { if (it) onExit() } },
                            onQuit = onExit,
                        )
                    },
                ),
            )
        }
    }
}

/**
 * The words the launcher's own part of recovery is named in: the boot window's, where the language module answered
 * them before the boot, and the launcher's own shipped words in the system's language where it did not,
 * a build that leaves it out or a module that failed say. Recovery is the floor under every module,
 * so it speaks without one.
 */
internal fun recoveryWords(boot: BootValues): Translator =
    boot[I18nKeys.Words] ?: NexiraStrings.translator(Locale.getDefault().language)
