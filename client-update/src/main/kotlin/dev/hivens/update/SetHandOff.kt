package dev.hivens.update

import dev.hivens.files.resolveWithinRoot
import dev.hivens.core.update.release.InstalledSet
import dev.hivens.core.update.release.LauncherVersions
import dev.hivens.core.update.release.SetStore
import dev.hivens.core.update.release.SignedIndex
import dev.hivens.core.update.release.TrustedKey
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.io.path.exists
import kotlin.io.path.readBytes
import kotlin.io.path.readLines

private val log = LoggerFactory.getLogger("dev.hivens.update.SetHandOff")

/**
 * What the launcher as it was installed does first: run the set an update made, where there is a newer one, or go on
 * itself. The installed launcher is the wrapper, and a set in the data directory is the launcher it hands over to.
 *
 * A set is handed to only where it is newer than what is installed, its index still checks against a trusted key, and
 * it did not fail to start the last time it was tried. It is started with the wrapper's own path, so a restart from
 * inside goes through the wrapper again, and the wrapper waits until the set says it is up ([HEALTHY]) or exits. A set
 * that fails before it is up, or is not up within the wait, is given up: the pointer goes back to the set before it,
 * and the wrapper runs itself, so a broken update costs one slow start and nothing more.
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
            log.warn("The update {} is not run: {}", set.name, refused)
            if (!store.rollback()) return Decision.RunHere
        }
        return Decision.RunHere
    }

    /** Why [set] may not run, or null where it may. */
    private fun refusal(set: InstalledSet): String? {
        val index = set.dir.resolve(INDEX)
        val signature = set.dir.resolve(SIGNATURE)
        if (!index.exists() || !signature.exists()) return "its index or the index's signature is missing"
        when (val opened = SignedIndex.open(index.readBytes(), signature.readBytes(), trusted, platform)) {
            is SignedIndex.Opened.Refused -> return opened.reason
            is SignedIndex.Opened.Valid -> Unit
        }
        val starting = set.dir.resolve(STARTING)
        if (starting.exists() && !set.dir.resolve(HEALTHY).exists()) return "it did not start the last time it was tried"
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
        Files.deleteIfExists(healthy)
        Files.writeString(set.dir.resolve(STARTING), clock().toString())
        val output = set.dir.resolve(OUTPUT)
        val process = runCatching { command(set, args, wrapper, healthy, output).start() }.getOrElse { e ->
            log.error("The update {} could not be started", set.name, e)
            giveUp(set)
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
                log.error("The update {} exited with {} before it was up{}", set.name, code, said(output))
                giveUp(set)
                return false
            }
            Thread.sleep(POLL_MS)
        }
        log.error("The update {} was not up within {} s{}", set.name, wait, said(output))
        process.destroy()
        giveUp(set)
        return false
    }

    private fun giveUp(set: InstalledSet) {
        if (store.current()?.name == set.name) {
            val _ = store.rollback()
        }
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
            addAll(aotDecided(jvmArgs.map { it.replace(SET_DIR_TOKEN, files.toString()) }))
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
     * The set's AOT cache, asked for the way the run can have it: used where it is there, written where it is not.
     *
     * The decision belongs out here because the JVM cannot make it. Naming the cache and the file to write it to in one
     * launch line is refused before the VM starts, and there is no auto-create for an AOT cache the way
     * `-XX:+AutoCreateSharedArchive` is one for the class-data archive it replaced. So the set's `launch.args` names the
     * cache it wants to run on, and the one run that finds none asks for it to be written at its exit instead. A cache
     * that no longer fits the jars is a different matter and needs nothing from us: `AOTMode` is left at its default,
     * which reports the mismatch and runs without the cache, where `AOTMode=on` would refuse to start at all.
     */
    private fun aotDecided(args: List<String>): List<String> = args.map { arg ->
        val path = arg.removePrefix(AOT_CACHE).takeIf { it != arg } ?: return@map arg
        if (Path.of(path).exists()) arg else AOT_CACHE_OUTPUT + path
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
        private const val STARTING = ".starting"

        /** Where a set's own output is kept while it starts, beside the set. Truncated by each start. */
        const val OUTPUT = "start.out"

        /** How many of its last lines a failed start puts in the log. Enough for a stack trace's head. */
        private const val OUTPUT_LINES = 40

        /** The file a set writes once it is up, the path of which it is handed in [HEALTH_PROPERTY]. */
        const val HEALTHY = ".healthy"

        /** The system property a set reads the path of its [HEALTHY] file from. */
        const val HEALTH_PROPERTY = "nexira.set.health"

        /** The system property a set reads the installed launcher's path from, for a restart that has to go through it. */
        const val WRAPPER_PROPERTY = "nexira.wrapper"

        /** Set in a set's environment to the set's name, so the launcher started there does not hand over again. */
        const val IN_SET_ENV = "NEXIRA_SET"

        /** In a line of `launch.args`, stands for the directory of the set's files. */
        const val SET_DIR_TOKEN = "\$SETDIR"

        /** How `launch.args` names the AOT cache the set runs on, turned into the flag that writes it where there is none yet. */
        private const val AOT_CACHE = "-XX:AOTCache="

        /** What that becomes on the run that has to write the cache first. */
        private const val AOT_CACHE_OUTPUT = "-XX:AOTCacheOutput="

        private const val RUNTIME_JAVA = "runtime/bin/java"
        private const val LAUNCH_ARGS = "launch.args"
        private const val CLASSPATH = "classpath"
        private const val MAIN_CLASS = "dev.hivens.ui.MainKt"
        private const val WAIT_SECONDS = 90L
        private const val POLL_MS = 200L

        /** Tells the wrapper that started this launcher that it is up, where one did. Called once the launcher's services are up. */
        fun reportUp() {
            val file = System.getProperty(HEALTH_PROPERTY)?.takeIf { it.isNotBlank() } ?: return
            runCatching { Files.writeString(Path.of(file), Instant.now().toString()) }
                .onFailure { log.warn("Could not tell the wrapper this launcher is up", it) }
        }
    }
}
