package dev.hivens.ui.diag

import dev.hivens.platform.api.Platform
import org.slf4j.LoggerFactory
import java.lang.reflect.Method

/**
 * Says where the interface stopped, when it stops while a thread is parked rather than while it is busy.
 *
 * A thread dump answers "what is this thread doing" and that was enough twice: the interface was parked in
 * `ResourceAwaiter.await`, waiting for a resource load that nobody was carrying. It is not enough for the next
 * question, which is where that load suspended, because a suspended coroutine belongs to no thread and a thread dump
 * cannot see one. `DebugProbes` can: it keeps every live coroutine and the line it suspended on.
 *
 * It instruments every coroutine in the process, which is why it is not on the class path of an ordinary build and is
 * reached by reflection here. Build with `-PcoroutineProbe` to put the library there and turn this on.
 *
 * Watching rather than asking, because the thing it diagnoses takes the interface down: a command typed into the
 * launcher's own console cannot be typed when the thread that draws the console is the parked one.
 */
internal object StallProbe {

    private val log = LoggerFactory.getLogger("StallProbe")

    /** How long the interface may draw nothing before this calls it stopped. */
    private const val STALL_MILLIS = 5_000L

    /** How often the watch looks. */
    private const val LOOK_MILLIS = 1_000L

    @Volatile
    private var lastFrame = System.currentTimeMillis()

    @Volatile
    private var reported = false

    /**
     * Starts the watch, or does nothing where the debug library is absent, which is every ordinary build.
     *
     * The frame listener is the heartbeat: the platform calls it on every frame it draws, so a gap in it is the
     * interface not drawing, whatever the reason.
     */
    fun install(platform: Platform) {
        val dump = probe() ?: return
        val _ = platform.onFrame {
            lastFrame = System.currentTimeMillis()
            reported = false
        }
        val watch = Thread({ watch(dump) }, "nexira-stall-probe")
        watch.isDaemon = true
        watch.start()
        log.info("Coroutine stall probe on: a stop longer than {} ms prints every live coroutine", STALL_MILLIS)
    }

    /**
     * `DebugProbes.install()` and the method that prints, or null where the library is not on the class path.
     *
     * Reflection rather than a dependency, so an ordinary build carries neither the library nor the instrumentation
     * it installs over every coroutine in the process.
     */
    private fun probe(): Method? = runCatching {
        val probes = Class.forName("kotlinx.coroutines.debug.DebugProbes")
        val instance = probes.getField("INSTANCE").get(null)
        probes.getMethod("setSanitizeStackTraces", Boolean::class.javaPrimitiveType).invoke(instance, false)
        probes.getMethod("install").invoke(instance)
        probes.getMethod("dumpCoroutines", java.io.PrintStream::class.java)
    }.getOrNull()

    private fun watch(dump: Method) {
        val probes = runCatching { Class.forName("kotlinx.coroutines.debug.DebugProbes").getField("INSTANCE").get(null) }
            .getOrNull() ?: return
        while (true) {
            Thread.sleep(LOOK_MILLIS)
            val since = System.currentTimeMillis() - lastFrame
            if (since < STALL_MILLIS || reported) continue
            reported = true
            log.error("The interface has drawn nothing for {} ms. Every live coroutine follows.", since)
            val out = java.io.ByteArrayOutputStream()
            runCatching { dump.invoke(probes, java.io.PrintStream(out, true, Charsets.UTF_8)) }
                .onFailure { log.error("The coroutines could not be dumped", it) }
            out.toString(Charsets.UTF_8).lineSequence().forEach { log.error(it) }
        }
    }
}
