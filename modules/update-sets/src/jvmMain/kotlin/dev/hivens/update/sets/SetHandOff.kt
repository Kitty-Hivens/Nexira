package dev.hivens.update.sets
import dev.hivens.files.resolveWithinRoot
import org.slf4j.LoggerFactory
import sun.misc.Signal
import sun.misc.SignalHandler
import java.io.File
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.exists
import kotlin.io.path.readBytes
import kotlin.io.path.readLines

private val log = LoggerFactory.getLogger("dev.hivens.update.sets.SetHandOff")

/**
 * What the launcher as it was installed does first: run the set an update made, where there is a newer one, or go on
 * itself. The installed launcher is the wrapper, and a set in the data directory is the launcher it hands over to.
 *
 * A set is handed to only where it is newer than what is installed, its index still checks against a trusted key, and
 * it did not fail to start. It is started with the wrapper's own path, so a restart from inside goes through the wrapper
 * again, and the wrapper waits until the set says it is up ([HEALTHY]) or exits. A set that fails before it is up, or is
 * not up within the wait, is given up: the pointer goes back to the set before it, and the wrapper runs itself, so a
 * broken update costs one slow start and nothing more. Why it was given up is kept in the set ([GivenUp]), where
 * the launcher that runs instead reads it.
 *
 * Only a failure is held against a set, and a stop from outside is not one. A set that is ended by a signal before it
 * is up, Ctrl+C, a closed terminal or a session that ends, takes back its own [STARTING] mark as it goes
 * ([noteStopsFromOutside]), so the wrapper reads its exit as a stop and the set stays. Where the wrapper went down with
 * it, nobody was there to judge, and the next start tries the set again. What nothing can tell apart, a set killed
 * outright or one that faults before it can write anything, is counted in the mark: two such starts in a row and the
 * set is given up the way a failure is.
 *
 * The caller holds the single-instance check before it hands over, so a second start of a launcher already running is
 * turned away there and never mistaken for a set that failed.
 */
class SetHandOff(
    private val store: SetStore,
    private val installed: String,
    private val trusted: List<TrustedKey>,
    private val platform: String,
    private val clock: () -> Instant = Instant::now,
) {
    /** What the wrapper does. */
    sealed interface Decision {
        /** Go on as the installed launcher. */
        data object RunHere : Decision

        /** Hand over to [set]. */
        data class Run(val set: InstalledSet) : Decision
    }

    /** Which launcher runs: the newest set that may, or the installed one. Gives up a set that failed to start, falling back once. */
    fun decide(): Decision {
        repeat(2) {
            val set = store.current() ?: return Decision.RunHere
            if (LauncherVersions.compare(set.index.version, installed) <= 0) return Decision.RunHere
            val refused = refusal(set)
            if (refused == null) return Decision.Run(set)
            log.warn("The update {} is not run: {}", set.name, refused.detail ?: "it did not start when it was tried")
            if (set.givenUp() == null) keep(set, refused)
            if (!store.rollback()) return Decision.RunHere
        }
        return Decision.RunHere
    }

    /** Why [set] may not run, or null where it may. */
    private fun refusal(set: InstalledSet): GivenUp? {
        val index = set.dir.resolve(INDEX)
        val signature = set.dir.resolve(SIGNATURE)
        if (!index.exists() || !signature.exists()) return GivenUp(GivenUp.Cause.Refused, "its index or the index's signature is missing")
        when (val opened = SignedIndex.open(index.readBytes(), signature.readBytes(), trusted, platform)) {
            is SignedIndex.Opened.Refused -> return GivenUp(GivenUp.Cause.Refused, opened.reason)
            is SignedIndex.Opened.Valid -> Unit
        }
        val starting = set.dir.resolve(STARTING)
        if (starting.exists() && !set.dir.resolve(HEALTHY).exists() && tries(starting) >= MAX_TRIES) return GivenUp(GivenUp.Cause.Unknown)
        return null
    }

    /**
     * Starts [set] with [args], the JVM options its `launch.args` names and [wrapper], the path to this launcher as it is
     * installed, and waits up to [wait] for it to say it is up. Returns true where it did, and the caller exits leaving
     * it running. Returns false where it exited first or kept silent, after pointing back to the set before it, and the
     * caller goes on as the installed launcher.
     */
    fun start(set: InstalledSet, args: Array<String>, wrapper: Path?, wait: Long = WAIT_SECONDS): Boolean {
        val healthy = set.dir.resolve(HEALTHY)
        val starting = set.dir.resolve(STARTING)
        // A mark left with no answer behind it is a start nobody saw end, counted towards giving the set up. One that
        // came up starts the count again.
        val tried = if (healthy.exists() || !starting.exists()) 1 else tries(starting) + 1
        Files.deleteIfExists(healthy)
        set.forgetGivenUp()
        Files.writeString(starting, tried.toString())
        val output = set.dir.resolve(OUTPUT)
        val process = runCatching { command(set, args, wrapper, healthy, output).start() }.getOrElse { e ->
            log.error("The update {} could not be started", set.name, e)
            giveUp(set, GivenUp(GivenUp.Cause.Unstarted, e.message))
            return false
        }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(wait)
        while (System.nanoTime() < deadline) {
            if (healthy.exists()) {
                log.info("Handed over to the update {}", set.name)
                return true
            }
            if (!process.isAlive) {
                val code = process.exitValue()
                // A clean exit before it was up is a quit at the threshold, not a broken set.
                if (code == 0) return true
                // The set took its mark back as a signal ended it: a stop from outside, and the wrapper goes too.
                if (!starting.exists()) {
                    log.info("The update {} was stopped from outside before it was up ({}), and is kept", set.name, code)
                    return true
                }
                log.error("The update {} exited with {} before it was up{}", set.name, code, said(output))
                giveUp(set, GivenUp(GivenUp.Cause.Exited, code.toString()))
                return false
            }
            Thread.sleep(POLL_MS)
        }
        log.error("The update {} was not up within {} s{}", set.name, wait, said(output))
        process.destroy()
        // Waited for, since the set takes its mark back on the way out of a stop and the mark given up below must stay.
        val _ = process.waitFor(GONE_SECONDS, TimeUnit.SECONDS)
        giveUp(set, GivenUp(GivenUp.Cause.Silent, wait.toString()))
        return false
    }

    private fun giveUp(set: InstalledSet, why: GivenUp) {
        // Marked as failed outright, so the set is refused from here on even where there is nothing to go back to.
        runCatching { Files.writeString(set.dir.resolve(STARTING), MAX_TRIES.toString()) }
            .onFailure { log.warn("Could not mark the update {} as failed", set.name, it) }
        keep(set, why)
        if (store.current()?.name == set.name) {
            val _ = store.rollback()
        }
    }

    private fun keep(set: InstalledSet, why: GivenUp) {
        runCatching { set.keepGivenUp(why) }.onFailure { log.warn("Could not keep why the update {} was given up", set.name, it) }
    }

    /**
     * The last lines the set wrote, ready to go on the end of a log line, or nothing where it wrote none.
     *
     * This is the whole point of keeping its output. A set that will not start used to leave the launcher with a
     * number and nothing else: a nightly died with 141 before it was up, its reason went to a stream nobody was
     * reading, and the only way to learn anything was to run the set by hand afterwards.
     */
    private fun said(output: Path): String {
        val lines = runCatching { output.readLines().filter { it.isNotBlank() } }.getOrDefault(emptyList())
        if (lines.isEmpty()) return ", and said nothing"
        val tail = lines.takeLast(OUTPUT_LINES)
        val cut = if (lines.size > OUTPUT_LINES) " (last $OUTPUT_LINES of ${lines.size} lines)" else ""
        return ", saying$cut:\n" + tail.joinToString("\n")
    }

    private fun command(set: InstalledSet, args: Array<String>, wrapper: Path?, healthy: Path, output: Path): ProcessBuilder {
        val files = set.files
        val java = files.resolve(RUNTIME_JAVA).takeIf { Files.isExecutable(it) } ?: files.resolve("$RUNTIME_JAVA.exe")
        val jvmArgs = files.resolve(LAUNCH_ARGS).takeIf { it.exists() }?.readLines()?.map { it.trim() }?.filter { it.isNotEmpty() && !it.startsWith("#") }.orEmpty()
        val command = buildList {
            add(java.toString())
            addAll(jvmArgs.map { it.replace(SET_DIR_TOKEN, files.toString()) })
            add("-D$HEALTH_PROPERTY=$healthy")
            wrapper?.let { add("-D$WRAPPER_PROPERTY=$it") }
            add("-cp")
            add(classpath(files))
            add(MAIN_CLASS)
            addAll(args)
        }
        // The set's own output goes to a file beside it rather than into whatever stream this process was given.
        // Inheriting looked tidy and threw the one thing away that a failed start leaves behind: by the time the
        // wrapper notices the set is gone, whatever it printed has gone wherever the wrapper's own stream went, which
        // for a launcher started from a desktop icon is nowhere at all. Truncated per start, so the file is always
        // the start it describes, and the two streams are merged because the order between them is the story.
        return ProcessBuilder(command)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.to(output.toFile()))
            .apply { environment()[IN_SET_ENV] = set.name }
    }

    /**
     * The set's classpath: the jars its `classpath` file names, in that order, or every jar of `lib` where it has none.
     * The order is the one the release was built with, so where two jars hold one class the same one wins.
     */
    private fun classpath(files: Path): String {
        val listed = files.resolve(CLASSPATH).takeIf { it.exists() }?.readLines()?.map { it.trim() }?.filter { it.isNotEmpty() && !it.startsWith("#") }
        if (listed.isNullOrEmpty()) return files.resolve("lib").resolve("*").toString()
        return listed.joinToString(File.pathSeparator) { resolveWithinRoot(files, it).toString() }
    }

    companion object {
        private const val INDEX = "index.json"
        private const val SIGNATURE = "index.sig"

        /** How long a set stopped after the wait is given to go. */
        private const val GONE_SECONDS = 5L

        /** The signals a stop from outside sends: Ctrl+C, a closed terminal, the end of a session. */
        private val OUTSIDE_STOPS = listOf("INT", "TERM", "HUP")

        /** The count in [starting], 1 for a mark an older build wrote as a time. */
        internal fun tries(starting: Path): Int =
            runCatching { Files.readString(starting).trim().toInt() }.getOrDefault(1)

        /** Where a set's own output is kept while it starts, beside the set. Truncated by each start. */
        const val OUTPUT = "start.out"

        /** How many of its last lines a failed start puts in the log. Enough for a stack trace's head. */
        private const val OUTPUT_LINES = 40

        /** The system property a set reads the path of its [HEALTHY] file from, the same path as in [HEALTH_ENV]. */
        const val HEALTH_PROPERTY = "nexira.set.health"

        /**
         * The same path in the environment, for a launcher that cannot be handed a system property.
         *
         * A set is started by this class, which passes the property, so this exists for everything else that wants
         * to know whether a launcher got as far as drawing: a packaged launcher started by a person or by a job.
         * Measured: a jpackage launcher builds its JVM itself and ignores `JDK_JAVA_OPTIONS`, so on Windows and
         * macOS there is no way at all to reach the property from outside the process. The property wins where
         * both are set, since it is the one a wrapper handed over.
         */
        const val HEALTH_ENV = "NEXIRA_SET_HEALTH"

        /** The system property a set reads the installed launcher's path from, for a restart that has to go through it. */
        const val WRAPPER_PROPERTY = "nexira.wrapper"

        /** Set in a set's environment to the set's name, so the launcher started there does not hand over again. */
        const val IN_SET_ENV = "NEXIRA_SET"

        /**
         * Set by whatever decided before the launcher's JVM started that the launcher it was installed with runs, the
         * native starter, so the launcher does not decide the same thing a second time.
         */
        const val DECIDED_ENV = "NEXIRA_START_DECIDED"

        /**
         * What a start decided about which launcher runs, as the environment carries it to the launcher it started. A
         * launcher that starts itself again leaves these out of the new start's environment, so the installed launcher
         * decides afresh: kept, a restart from inside a set reads as a start inside a set and runs the installed launcher
         * instead of the set an update has just made.
         */
        val START_DECISIONS: List<String> = listOf(IN_SET_ENV, DECIDED_ENV)

        /** In a line of `launch.args`, stands for the directory of the set's files. */
        const val SET_DIR_TOKEN = "\$SETDIR"

        private const val RUNTIME_JAVA = "runtime/bin/java"
        private const val LAUNCH_ARGS = "launch.args"
        private const val CLASSPATH = "classpath"
        private const val MAIN_CLASS = "dev.hivens.ui.MainKt"
        /** Long enough for a slow disk and an antivirus that reads every new file: a set that breaks exits, and only one that hangs costs this. */
        private const val WAIT_SECONDS = 180L
        private const val POLL_MS = 200L

        /**
         * In a set that was handed a start, takes its [STARTING] mark back when a signal ends it before it is up, so
         * the wrapper reads a stop from outside rather than a set that cannot run. Called as the launcher starts.
         *
         * A signal and not a shutdown hook, since a launcher that fails also leaves through the hooks, by an exit of its
         * own, and that one has to keep its mark. The signal's own handling goes on after it: the launcher still ends.
         */
        fun noteStopsFromOutside() {
            val healthy = healthFile() ?: return
            for (name in OUTSIDE_STOPS) {
                // A system without the signal, HUP on Windows, refuses its name.
                val _ = runCatching {
                    lateinit var before: SignalHandler
                    before = Signal.handle(Signal(name)) { signal ->
                        takeBackStart(healthy)
                        before.handle(signal)
                    }
                }
            }
        }

        /** Removes the mark beside [healthy] where the set was not up yet. */
        internal fun takeBackStart(healthy: Path) {
            if (healthy.exists()) return
            val _ = runCatching { Files.deleteIfExists(healthy.resolveSibling(STARTING)) }
        }

        /**
         * In a set that was handed a start, answers for a start that is slow and still moving, so the wrapper does not
         * end it. The first frame is the answer everywhere else ([reportUp]).
         *
         * A wrapper up to 2.5.2 waits 90 seconds, cannot be changed any more, and never tries a set again it once gave
         * up. A cold start of Windows with an antivirus that reads every jar takes longer. So from [ANSWER_SECONDS] of
         * the process on the set says it is up where the JVM loaded a class within the last [STILL_SECONDS], which a
         * start does all along. A start that stands still says nothing and is given up as before.
         */
        fun answerWhileMoving() {
            if (healthFile() == null) return
            val begun = ProcessHandle.current().info().startInstant().orElseGet(Instant::now)
            thread(name = "nexira-slow-start", isDaemon = true) {
                val classes = ManagementFactory.getClassLoadingMXBean()
                var loaded = classes.totalLoadedClassCount
                var movedAt = System.nanoTime()
                while (!answered) {
                    val now = classes.totalLoadedClassCount
                    if (now != loaded) {
                        loaded = now
                        movedAt = System.nanoTime()
                    }
                    val still = Duration.ofNanos(System.nanoTime() - movedAt)
                    if (answersNow(Duration.between(begun, Instant.now()), still)) reportUp() else Thread.sleep(ANSWER_POLL_MS)
                }
            }
        }

        internal fun answersNow(age: Duration, still: Duration): Boolean =
            age.seconds >= ANSWER_SECONDS && still.seconds < STILL_SECONDS

        @Volatile
        private var answered = false

        /** Fifteen seconds short of the 90 the oldest wrapper waits. */
        private const val ANSWER_SECONDS = 75L
        private const val STILL_SECONDS = 20L
        private const val ANSWER_POLL_MS = 500L

        /** The file whoever started this launcher waits for, or null where nobody does. */
        private fun healthFile(): Path? =
            (System.getProperty(HEALTH_PROPERTY) ?: System.getenv(HEALTH_ENV))?.takeIf { it.isNotBlank() }?.let { Path.of(it) }

        /** Tells whoever started this launcher that it drew, where they asked to be told. Called on the first frame. */
        fun reportUp() {
            answered = true
            val file = healthFile() ?: return
            runCatching { Files.writeString(file, Instant.now().toString()) }
                .onFailure { log.warn("Could not tell the wrapper this launcher is up", it) }
        }
    }
}
