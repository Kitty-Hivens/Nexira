package dev.hivens.launch

import dev.hivens.launch.IJavaManager
import dev.hivens.launch.LauncherLogType
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchHandle
import dev.hivens.launch.GameLaunch
import dev.hivens.launch.ProcessLogHandler
import dev.hivens.launch.JavaBinary
import dev.hivens.launch.LaunchEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Runs the game as a child process of a Java found on the machine, or downloaded
 * for the major the pack declares.
 */
class ProcessGameHost(
    private val javaManager: IJavaManager,
    private val logHandler: ProcessLogHandler,
) : GameHost {

    private val log = LoggerFactory.getLogger(ProcessGameHost::class.java)

    /**
     * Path precedence: the instance's pin, then the managed Java for the declared major. A managed JDK that would be discarded is
     * not provisioned: when the instance pins its own Java, nothing is downloaded.
     */
    override suspend fun prepare(request: RuntimeRequest, onLog: (String, LauncherLogType) -> Unit): PreparedRuntime {
        // Windows copies a path with quotes around it, and they are no part of it.
        val pinned = request.pinnedJava?.trim()?.removeSurrounding("\"")
        val javaExec: String = if (!pinned.isNullOrEmpty()) {
            pinned
        } else {
            val defaultJava = javaManager.getJavaPathForMajor(request.javaMajor) { msg ->
                onLog(msg, LauncherLogType.INFO)
            }
            existingOrPlain(defaultJava)
        }

        // Null for what is no path at all, which the start then says of itself.
        val program = runCatching { Path.of(javaExec) }.getOrNull()
        // A launch that will carry a token runs the interpreter it was given, and
        // that interpreter decides everything the command line just decided. A
        // wrapper script in its place makes all of it someone else's choice.
        if (request.boundLaunch && (program == null || !JavaBinary.isNativeExecutable(program))) {
            log.error("Refusing a bound launch: {} is not a native executable", javaExec)
            onLog("The Java runtime at $javaExec is not a program -- refusing to launch", LauncherLogType.ERROR)
            throw PackPrepBlocked(LaunchError.Internal("java-not-executable"))
        }
        val major = program?.let(JavaBinary::majorOf) ?: request.javaMajor.takeIf { pinned.isNullOrEmpty() }
        return ProcessRuntime(javaExec, major, logHandler)
    }

    override fun find(process: GameProcess): LaunchHandle? {
        val handle = ProcessHandle.of(process.pid).orElse(null)?.takeIf { it.isAlive } ?: return null
        val started = handle.gameProcess()?.startedAtMillis ?: return null
        return if (abs(started - process.startedAtMillis) <= START_DRIFT_MS) FoundGame(handle, process) else null
    }

    internal companion object {
        /**
         * The resolved Java when it is there, else `java` on the path. The managed-Java
         * step has already been taken by now, against the pack's declared major.
         */
        internal fun existingOrPlain(defaultPath: Path): String =
            if (Files.exists(defaultPath)) defaultPath.toString() else "java"
    }
}

/** How long a Java has to answer what it was asked. A cold one on a plain disk takes about two. */
private const val ANSWER_SECONDS = 10L

internal class ProcessRuntime(
    private val javaExec: String,
    override val javaMajor: Int?,
    private val logHandler: ProcessLogHandler,
) : PreparedRuntime {

    override val description: String get() = javaExec

    /** Started with nothing to run, it prints its version, or refuses an option it does not have. */
    override suspend fun accepts(args: List<String>): Boolean = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder(listOf(javaExec) + args + "-version")
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            if (process.waitFor(ANSWER_SECONDS, TimeUnit.SECONDS)) {
                process.exitValue() == 0
            } else {
                val _ = process.destroyForcibly()
                false
            }
        } catch (_: IOException) {
            // The start of the game meets the same and says it.
            false
        }
    }

    /**
     * Builds, starts, and log-attaches the game process. The launch runs on the
     * caller's IO dispatcher, so the blocking ProcessBuilder.start happens on IO
     * without an extra context switch.
     */
    override fun start(
        launch: GameLaunch,
        workDir: Path,
        boundLaunch: Boolean,
        onLog: (String, LauncherLogType) -> Unit,
        onDrained: () -> Unit,
        afterExit: () -> Unit,
    ): LaunchHandle {
        val command = launch.commandLine(javaExec)
        val pb = ProcessBuilder(command)
        pb.directory(workDir.toFile())
        pb.redirectErrorStream(false)
        // The game inherits this process's environment, which inherited the
        // session's, so a value in a shell profile reaches every launch. Named in
        // the log rather than dropped quietly: a user who set one deliberately is
        // owed the reason their tool stopped attaching.
        LaunchEnvironment.seal(pb.environment(), boundLaunch).forEach {
            onLog("Sealed $it out of the game environment", LauncherLogType.INFO)
        }
        onLog("CMD: ${command.joinToString(" ")}", LauncherLogType.INFO)
        val process = pb.start()
        logHandler.attach(process, onLog, onDrained)
        return ProcessLaunchHandle(process, afterExit)
    }
}

/**
 * Wraps the spawned [Process] so the core SPI hands back a [LaunchHandle]
 * instead of the JVM type. [awaitExit] blocks the calling dispatcher (the
 * launcher's IO launch coroutine), mirroring the prior in-coroutine
 * `process.waitFor()` -- cancelling the launch job does not interrupt it, so
 * the orchestrator sends [terminate] first to let the wait return.
 */
internal class ProcessLaunchHandle(
    private val running: Process,
    /** Runs once the game has exited, for what the launch changed only for its own duration. */
    private val afterExit: () -> Unit = {},
) : LaunchHandle {
    // On IO by its own doing rather than by the caller's promise: the wait is
    // unbounded, and a blocking wait that borrows whatever thread it was called on
    // is one refactor away from parking a dispatcher that had other work.
    override suspend fun awaitExit(): Int = withContext(Dispatchers.IO) {
        val code = running.waitFor()
        afterExit()
        code
    }

    override fun terminate() = endTree(running.toHandle(), ask = running::destroy, force = { val _ = running.destroyForcibly() })

    override val stdin: OutputStream get() = running.outputStream

    override val process: GameProcess? = running.toHandle().gameProcess()
}

/**
 * A game an earlier launcher started and left running. Its output and its input ended with that launcher, and how it exits
 * is told to the process that started it alone.
 */
private class FoundGame(private val handle: ProcessHandle, override val process: GameProcess) : LaunchHandle {
    override suspend fun awaitExit(): Int = withContext(Dispatchers.IO) {
        val _ = handle.onExit().get()
        0
    }

    override fun terminate() = endTree(handle, ask = { val _ = handle.destroy() }, force = { val _ = handle.destroyForcibly() })

    override val stdin: OutputStream = OutputStream.nullOutputStream()
}

/** Null where the system does not say when it started, and it is not told from a later process of its id then. */
private fun ProcessHandle.gameProcess(): GameProcess? =
    info().startInstant().orElse(null)?.let { GameProcess(pid(), it.toEpochMilli()) }

/**
 * SIGTERM to [game] by [ask], then SIGKILL by [force] if it did not take the hint.
 *
 * SIGTERM is handled by a JVM shutdown hook, so a healthy game runs it, saves
 * and exits -- which is why the polite signal goes first. A wedged JVM never
 * reaches the hook, and re-sending the signal changes nothing there: it is
 * already pending, and the kernel does not make a delivered signal more
 * insistent by repetition. Only a forced end reaches that, because
 * nothing in user space gets a say in it.
 *
 * The escalation runs on its own thread. A stop is called from
 * `LauncherController.abort`, which is a plain function invoked from a Compose
 * click handler -- blocking there would freeze the window on exactly the
 * process that is refusing to die.
 *
 * Descendants are listed first, before any signal: killing the parent orphans
 * them, an orphan is no longer among its descendants, and on Windows
 * `destroyForcibly` does not reach them at all. They were listed only on the
 * escalation, after the parent was gone, so a game that took the polite signal
 * left whatever it had started running, and a launch through a wrapper script
 * that does not exec left the game itself. What outlives the parent is given
 * the same polite signal and the same grace, then the forced one.
 */
private fun endTree(game: ProcessHandle, ask: () -> Unit, force: () -> Unit) {
    val children = runCatching { game.descendants().toList() }.getOrDefault(emptyList())
    val _ = runCatching { ask() }
    Thread {
        if (!game.goneWithin(TimeUnit.SECONDS.toNanos(TERMINATE_GRACE_SECONDS))) {
            val _ = runCatching { force() }
        }
        val left = children.filter { it.isAlive }
        left.forEach { val _ = runCatching { it.destroy() } }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TERMINATE_GRACE_SECONDS)
        left.forEach { child ->
            if (!child.goneWithin((deadline - System.nanoTime()).coerceAtLeast(0L))) {
                val _ = runCatching { child.destroyForcibly() }
            }
        }
    }.apply {
        isDaemon = true
        name = "game-terminate-escalation"
    }.start()
}

private fun ProcessHandle.goneWithin(nanos: Long): Boolean =
    runCatching { onExit().get(nanos, TimeUnit.NANOSECONDS); true }.getOrDefault(false)

/** Long enough for a modded client to run its shutdown hook and save. */
private const val TERMINATE_GRACE_SECONDS = 8L

/** Linux tells when a process started by the boot time, which moves by as much as the clock is corrected. */
private const val START_DRIFT_MS = 2_000L
