package dev.hivens.ui.bootstrap

import dev.hivens.launcher.CrashReporter
import dev.hivens.launcher.bootstrap.LauncherBootstrap
import dev.hivens.ui.diag.CrashDialog
import dev.hivens.ui.diag.ShellRecovery
import dev.hivens.widget.api.BootValues
import dev.hivens.widget.model.Document
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.services.Declarations
import org.slf4j.LoggerFactory
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

/**
 * The GUI's pre-Compose pipeline, composed from [LauncherBootstrap]'s
 * AWT-free pieces plus the toolkit-touching steps that stay out of the
 * engine module: the Skiko cap, the X11 WM_CLASS override,
 * the display diagnostics line, and a crash handler that surfaces the Swing
 * dialog.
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

    /**
     * Values the window host needs before the services exist. [crashReporter] is a
     * mutable ref: it starts wired to the initial (pre-move) paths so a
     * crash during boot still produces a report, and [completeBoot] swaps in
     * the post-move instance.
     */
    class PreBoot(
        val core: LauncherBootstrap.PreWindow,
        val crashReporter: AtomicReference<CrashReporter>,
    ) {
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

        // Present on the display's vsync. This is Skiko's default; stated
        // explicitly so the pacing intent is visible and survives a default
        // change. (The `skiko.fps.limit` property set here before was a no-op
        // -- not a property Skiko reads -- so nothing was ever capped to 60.)
        System.setProperty("skiko.vsync.enabled", "true")

        // A window that grows shows its new part before Skia has drawn a frame
        // that large. Windows fills that part first, and AWT answers the fill
        // with the frame's background, white unless told otherwise, so a resize
        // flashed white squares. Without the fill the gap keeps what was there,
        // and the frame's background is the theme's page (see AppShell) for
        // whatever does show through. Read once when the toolkit starts.
        System.setProperty("sun.awt.noerasebackground", "true")

        // X11 WM_CLASS override. See XToolkitOverride doc for the
        // cross-vendor reflection rationale; the JVM must have been
        // launched with `--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED`.
        // Must run before the AWT toolkit initializes -- i.e. before any
        // window -- which is why it lives here and not in the boot thread.
        XToolkitOverride.applyLinuxAppClassName()

        // One INFO line per launch summarising toolkit + Wayland/X11 env --
        // gives every user-attached launcher.log enough context for triage.
        DisplayDiagnostics.logEnvironment()

        // Pre-move reporter: good enough for a crash during boot. Swapped
        // for the post-move instance by completeBoot.
        val reporter = AtomicReference(CrashReporter(core.initialPaths))
        installGuiCrashHandler(reporter)

        // A launcher that has never run has no settings file, and the two things
        // the very first window shows, its language and whether it is dark, would
        // otherwise come from field defaults that know nothing about this machine.
        // Seeded before the modules are asked so the boot threshold itself opens
        // in the user's language, not just the shell behind it.
        FirstRunDefaults.seed(core.initialPaths.dataDir)

        return PreBoot(core, reporter)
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
        pre.crashReporter.set(core.crashReporter)
        return LauncherBootstrap.finishBoot(core, extra, onPhase)
    }

    /**
     * GUI crash handler: persists the report AND surfaces the Swing dialog.
     * This is the single edge that would otherwise drag AWT/Swing into the
     * headless engine module. Reads the reporter through the ref so a crash
     * after a data-dir move reports against the live paths.
     */
    private fun installGuiCrashHandler(crashReporter: AtomicReference<CrashReporter>) {
        // Touched while the process is healthy. The dialog is loaded lazily
        // otherwise, and the one moment it is wanted is the one where loading a
        // class may no longer work -- a replaced image, a rebuild over a live
        // process. The log this was found in shows exactly that: the crash was
        // reported to disk and then the dialog meant to surface it failed too.
        val _ = runCatching { CrashDialog::class.java.name }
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
                val reporter   = crashReporter.get()
                val report     = reporter.generate(throwable, thread)
                val reportFile = reporter.saveToDisk(report)
                // invokeLater dispatches AFTER this runCatching returns, so the
                // dialog runs unguarded on the EDT. Any throw there -- a missing
                // dialog class in a stale/packaged build, no display, a Swing
                // error -- would land back in THIS handler and loop forever,
                // flooding the log. Guard it so a failed dialog degrades to the
                // saved report plus one log line.
                SwingUtilities.invokeLater {
                    runCatching { CrashDialog.show(report, reportFile) }
                        .onFailure { handlerLog.error("Could not surface the crash dialog; report saved to {}", reportFile, it) }
                }
            }.onFailure { handlerLog.error("Crash reporting itself failed", it) }
        }
    }
}
