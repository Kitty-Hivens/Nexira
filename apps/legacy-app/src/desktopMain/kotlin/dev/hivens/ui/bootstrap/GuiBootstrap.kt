package dev.hivens.ui.bootstrap

import dev.hivens.diagnostics.api.CrashReports
import dev.hivens.launcher.bootstrap.LauncherBootstrap
import dev.hivens.ui.diag.CrashNotice
import dev.hivens.ui.diag.ShellRecovery
import dev.hivens.scope.BootValues
import dev.hivens.widget.model.Document
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.services.Declarations
import org.slf4j.LoggerFactory
import java.util.concurrent.CompletableFuture
import java.nio.file.Path

/**
 * The GUI's pre-Compose pipeline, composed from [LauncherBootstrap]'s
 * AWT-free pieces plus the toolkit-touching steps that stay out of the
 * engine module: the Skiko cap, the X11 WM_CLASS override,
 * the display diagnostics line, and a crash handler that tells the desktop.
 *
 * Split to put a window up before the heavy boot work runs:
 *
 *   - [preWindow] is synchronous and cheap: everything that MUST precede
 *     AWT/toolkit init (WM_CLASS reflection, skiko cap, single-instance
 *     gate, log dir), and it starts asking the modules compiled in for what
 *     the boot window is drawn and worded in (see [PreBoot.boot]). What the
 *     window is made with before the services exist is the document's
 *     ([PreBoot.document]).
 *   - [completeBoot] is the slow remainder (data move, migration, the services),
 *     run by dev.hivens.ui.runLauncher on a background thread behind the live
 *     boot-threshold window.
 */
object GuiBootstrap {

    /** Values the window host needs before the services exist. */
    class PreBoot(val core: LauncherBootstrap.PreWindow) {
        /**
         * The document a window is made from before the store exists, as the store would draw it: the person's own
         * where they have one this build reads, the standard one otherwise. Read as it is on disk each time it is
         * asked, nothing written, since a window's frame is fixed when it is made.
         */
        fun document(): Document = documentOnDisk(core.initialPaths.dataDir)

        /**
         * What the modules compiled in answer of their app sources before the host is up, the
         * theme, the scheme and the words the boot window is drawn in among them (see
         * [bootValues]). Worked out on a background thread from the moment the pre-window steps
         * are done, since reading the words cold takes longer than a frame, so the window that
         * waits for them waits only for what the toolkit coming up has not already covered. Never
         * fails: where nothing could be answered it holds nothing, and the window draws its fallbacks.
         */
        val boot: CompletableFuture<BootValues> = answeredLater { bootValues(core.initialPaths.dataDir) }
    }

    /**
     * Run the synchronous pre-window pipeline. Cheap by construction; a
     * window may be created immediately after this returns.
     */
    fun preWindow(): PreBoot {
        val core = LauncherBootstrap.preWindow(singleInstance = true)

        // One INFO line per launch naming the session the launcher opened in, which is
        // what a log attached to a report has to answer first.
        DisplayDiagnostics.logEnvironment()

        installGuiCrashHandler(core.initialPaths.dataDir)

        // A launcher that has never run has no settings file, and the two things
        // the very first window shows, its language and whether it is dark, would
        // otherwise come from field defaults that know nothing about this machine.
        // Seeded before the modules are asked so the boot threshold itself opens
        // in the user's language, not just the shell behind it.
        FirstRunDefaults.seed(core.initialPaths.dataDir)

        return PreBoot(core)
    }

    /**
     * Run the slow boot remainder. Called from the boot thread in
     * dev.hivens.ui.runLauncher; [extra] declares the interface's services beside the
     * engine's, and [onPhase] feeds the threshold screen's progress bar.
     */
    fun completeBoot(
        pre: PreBoot,
        extra: Declarations.(LauncherGraph) -> Unit,
        onPhase: (LauncherBootstrap.Phase) -> Unit = {},
    ): LauncherBootstrap.Result {
        val core = LauncherBootstrap.completeCore(pre.core, relockOnMove = true, onPhase = onPhase)
        return LauncherBootstrap.finishBoot(core, extra, onPhase)
    }

    /**
     * What is done with a throw nobody caught: the report is written, and the desktop is told.
     */
    private fun installGuiCrashHandler(dataDir: Path) {
        // Touched while the process is healthy. Both are loaded lazily
        // otherwise, and the one moment they are wanted is the one where loading a
        // class may no longer work -- a replaced image, a rebuild over a live
        // process.
        val _ = runCatching { CrashNotice::class.java.name }
        val reports = runCatching { CrashReports.found }.getOrNull()
        // Same reasoning, one layer earlier. ShellRecovery is the enum
        // recordShellCrash returns, and its first executed reference is inside
        // crash handling itself, so a process whose classes have gone out from
        // under it dies deciding how to recover rather than recovering.
        val _ = runCatching { ShellRecovery::class.java.name }
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val handlerLog = LoggerFactory.getLogger("CrashHandler")
            handlerLog.error("Uncaught exception on thread '${thread.name}'", throwable)
            // This handler is for crashes OFF the composition path (background
            // threads, coroutines). Shell-composition crashes unwind
            // `application {}` and are recovered by the restart loop in
            // dev.hivens.ui.runLauncher instead -- they never reach here.
            runCatching {
                val report = reports?.write(throwable, thread) ?: return@runCatching
                runCatching { CrashNotice.show(report, dataDir) }
                    .onFailure { handlerLog.error("Could not tell the desktop about the crash; the report is at {}", report.file, it) }
            }.onFailure { handlerLog.error("Crash reporting itself failed", it) }
        }
    }
}
