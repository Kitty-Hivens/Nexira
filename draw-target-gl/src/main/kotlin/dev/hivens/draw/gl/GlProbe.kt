package dev.hivens.draw.gl

import org.slf4j.LoggerFactory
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
 */
object GlProbe {

    private val log = LoggerFactory.getLogger(GlProbe::class.java)

    /** How long the question may take over there before the answer is taken as no. */
    private const val SECONDS = 20L

    /** Set in the child, so a probe cannot start a probe of its own. */
    const val IN_CHILD = "nexira.gl.probe"

    /**
     * Whether the GPU can be drawn on, asked in a child, or null where no child could be started and the caller
     * has to ask for itself.
     */
    fun askElsewhere(): Boolean? {
        if (System.getProperty(IN_CHILD) != null) return null
        val java = ProcessHandle.current().info().command().orElse(null) ?: return null
        val classpath = System.getProperty("java.class.path").orEmpty().ifEmpty { return null }
        val child = runCatching {
            ProcessBuilder(
                java,
                "-D$IN_CHILD=1",
                "--enable-native-access=ALL-UNNAMED",
                // Nothing here runs long enough to be worth compiling well or collecting cleverly for.
                "-XX:TieredStopAtLevel=1",
                "-XX:+UseSerialGC",
                "-cp", classpath,
                GlProbeMain::class.java.name,
            ).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        }.onFailure { log.warn("The GPU could not be asked about in a process of its own, asking here instead", it) }
            .getOrNull() ?: return null
        if (!child.waitFor(SECONDS, TimeUnit.SECONDS)) {
            child.destroyForcibly()
            log.warn("no GPU drawing: asking this machine's OpenGL did not come back within {} s", SECONDS)
            return false
        }
        val code = child.exitValue()
        if (code != 0 && code != 1) log.warn("no GPU drawing: asking this machine's OpenGL ended it with {}", code)
        return code == 0
    }
}

/** The child of [GlProbe]: asks, and says so by leaving with nothing or with one. */
internal object GlProbeMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val usable = runCatching { GlDrawTargets.usable() }.getOrDefault(false)
        Runtime.getRuntime().halt(if (usable) 0 else 1)
    }
}
