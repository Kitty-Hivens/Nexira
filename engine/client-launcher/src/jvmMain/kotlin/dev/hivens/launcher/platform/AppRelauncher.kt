package dev.hivens.launcher.platform

import dev.hivens.app.instance.SingleInstance
import dev.hivens.update.sets.SetHandOff
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Best-effort self-relaunch: release the single-instance lock, spawn the
 * launcher binary again, and let the caller exit -- the child (already started)
 * survives the parent's exit and acquires the freed lock. Used to apply a
 * recovery change (settings are cached at boot, so only a fresh process picks
 * them up) and to restart into recovery. Returns false when no relaunchable
 * binary exists (a Gradle/dev run, or an unsupported package): the caller then
 * quits and the user reopens by hand.
 */
object AppRelauncher {
    private val log = LoggerFactory.getLogger("AppRelauncher")

    /** What a native image answers as it runs, `runtime`, and a JVM does not answer at all. */
    private const val NATIVE_IMAGE_CODE = "org.graalvm.nativeimage.imagecode"

    fun relaunch(): Boolean {
        val exe = resolveBinary() ?: run {
            log.warn("No relaunchable binary (dev run or unsupported package); caller must quit")
            return false
        }
        return runCatching {
            // Free the lock BEFORE spawning so the child acquires it cleanly
            // instead of racing this process's shutdown-hook release.
            SingleInstance.release()
            ProcessBuilder(exe.toString())
                // The child keeps THIS process's own streams instead of being handed fresh pipes.
                //
                // Without this it is given pipes whose only reader is this JVM, which exits a moment later. The
                // child then writes into a pipe nobody holds open and is killed by SIGPIPE, which is the 141 the
                // update handoff kept reporting: a nightly died 230 ms in, on the very first line its runtime
                // printed, and took the whole layered update with it. Reproduced both ways, a dead pipe killing it
                // and a real file letting it start.
                .inheritIO()
                .apply { freshStart(environment()) }
                .start()
            log.info("Relaunching {}", exe)
            true
        }.getOrElse {
            log.error("Relaunch failed; caller must quit", it)
            false
        }
    }

    /**
     * [environment] as a new start of the launcher is given it: without what this start was told for itself alone. The
     * one-shot recovery request would loop "continue to normal boot" back into recovery, and what this start's starter
     * decided about which launcher runs would make the installed launcher skip its own decision and run itself, so a
     * restart from inside a set never reached the set an update had just made.
     */
    internal fun freshStart(environment: MutableMap<String, String>) {
        environment.remove(RECOVERY_ENV)
        SetHandOff.START_DECISIONS.forEach(environment::remove)
    }

    private const val RECOVERY_ENV = "NEXIRA_RECOVERY"

    /**
     * The on-disk launcher binary. The installed launcher that handed this one over first, then the AppImage ($APPIMAGE is the real .AppImage
     * path; jpackage.app-path / proc-self-exe would resolve into the transient FUSE
     * mount that vanishes on exit). Then the jpackage launcher path (Windows exe,
     * macOS app, non-AppImage Linux). Then /proc/self/exe for a native image, whose executable is the launcher itself.
     * Null on a JVM run with none of those -> the caller quits: there /proc/self/exe is `java`, and starting it bare
     * printed java's usage and nothing came back.
     */
    private fun resolveBinary(): Path? {
        // A launcher handed over to by the installed one restarts through it, which picks the set again.
        System.getProperty("nexira.wrapper")?.takeIf { it.isNotBlank() }?.let { return Paths.get(it) }
        System.getenv("APPIMAGE")?.takeIf { it.isNotBlank() }?.let { return Paths.get(it) }
        System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }?.let { return Paths.get(it) }
        if (System.getProperty(NATIVE_IMAGE_CODE) != "runtime") return null
        return runCatching { Paths.get("/proc/self/exe").toRealPath() }.getOrNull()
    }
}
