package dev.hivens.draw.gl

import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * Asks whether this machine can be drawn on through its GPU in a PROCESS OF ITS OWN, so that an answer which kills
 * the asker is still an answer.
 *
 * Why there is a second process here at all. Handing a graphics context to Skia can fault rather than fail, and a
 * fault is not something a catch can see: the launcher is simply gone, which is the one outcome the fallback to
 * drawing with the processor exists to prevent. Measured on Fedora under a virtual X server and reproduced here, on
 * a context that answers every question soundly. Asked over there, the same fault is an exit code, and the launcher
 * reads it and draws with the processor.
 *
 * The child is this same runtime on this same classpath running [GlProbeMain], which asks the question in the
 * ordinary way and says yes or no by its exit code. It is given a short life: a driver that hangs rather than
 * crashing must not hold the start, and the launcher that handed this one over is counting.
 *
 * The runtime is found by its home and never by the executable this process runs as. In the packaged application
 * that executable is the launcher itself, which takes no JVM options and no main class: the probe started a second
 * launcher, which met the single instance lock and left with 0, and 0 was the answer yes.
 */
object GlProbe {

    private val log = LoggerFactory.getLogger(GlProbe::class.java)

    /** How long the question may take over there before the answer is taken as no. */
    private const val SECONDS = 20L

    /** Set in the child, so a probe cannot start a probe of its own. */
    const val IN_CHILD = "nexira.gl.probe"

    /**
     * How the child says yes and no. Neither is a code a program leaves with on its own: 0 is what anything that
     * never heard the question ends with, and 1 is a runtime that could not start.
     */
    internal const val YES = 71
    internal const val NO = 72

    /**
     * Whether the GPU can be drawn on, asked in a child, or null where no child could be started and the caller
     * has to ask for itself.
     */
    fun askElsewhere(): Boolean? {
        if (System.getProperty(IN_CHILD) != null) return null
        val java = runtimeIn(Path.of(System.getProperty("java.home"))) ?: return null
        val classpath = System.getProperty("java.class.path").orEmpty().ifEmpty { return null }
        val child = runCatching { question(java, classpath).start() }.onFailure { log.warn("The GPU could not be asked about in a process of its own, asking here instead", it) }
            .getOrNull() ?: return null
        if (!child.waitFor(SECONDS, TimeUnit.SECONDS)) {
            child.destroyForcibly()
            log.warn("no GPU drawing: asking this machine's OpenGL did not come back within {} s", SECONDS)
            return false
        }
        return when (val code = child.exitValue()) {
            YES -> true
            NO -> false
            0, 1 -> {
                log.warn("The process started to ask about the GPU left with {} and never asked, asking here instead", code)
                null
            }
            else -> {
                log.warn("no GPU drawing: asking this machine's OpenGL ended it with {}", code)
                false
            }
        }
    }

    /** The `java` of the runtime at [home], or null in a runtime packaged without one. */
    internal fun runtimeIn(home: Path): Path? =
        listOf("java.exe", "java").map { home.resolve("bin").resolve(it) }.firstOrNull { Files.isRegularFile(it) }

    /** The child that asks, not yet started. */
    internal fun question(java: Path, classpath: String): ProcessBuilder {
        // macOS makes a window on the first thread of a process and nowhere else, and java gives main a thread of
        // its own there unless it is told not to.
        val firstThread = if (System.getProperty("os.name").startsWith("Mac")) listOf("-XstartOnFirstThread") else emptyList()
        val command = listOf(
            java.toString(),
            "-D$IN_CHILD=1",
            "--enable-native-access=ALL-UNNAMED",
            // Nothing here runs long enough to be worth compiling well or collecting cleverly for.
            "-XX:TieredStopAtLevel=1",
            "-XX:+UseSerialGC",
        ) + firstThread + listOf("-cp", classpath, GlProbeMain::class.java.name)
        return ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD)
    }
}

/** The child of [GlProbe]: asks, and leaves with [GlProbe.YES] or [GlProbe.NO]. */
internal object GlProbeMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val usable = runCatching { GlDrawTargets.usable() }.getOrDefault(false)
        Runtime.getRuntime().halt(if (usable) GlProbe.YES else GlProbe.NO)
    }
}
