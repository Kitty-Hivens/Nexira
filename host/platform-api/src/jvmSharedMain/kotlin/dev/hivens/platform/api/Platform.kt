package dev.hivens.platform.api

import kotlinx.coroutines.CoroutineDispatcher
import java.util.ServiceLoader

/**
 * The windowing system: its thread, its events and its frames.
 *
 * One per process. SDL has a single event queue for windows, pointer, keyboard, gamepad and tray, and two readers would
 * each lose the other's events, so the pump has one owner and everything else uses [listen]. Windows, drawing and input
 * are separate contracts.
 *
 * Every call belongs on [main] unless stated otherwise.
 */
interface Platform {

    /**
     * The only thread the windowing system may be called from. macOS requires the process's first thread, SDL the
     * thread that initialised video.
     */
    val main: CoroutineDispatcher

    /** True when the caller is on [main]. */
    fun onMain(): Boolean

    /**
     * The current displays, in the system's order. Empty in a headless session. A change is reported as
     * [PlatformEvent.DisplaysChanged].
     */
    fun displays(): List<Display>

    /**
     * Adds [listener] to the pump until the returned subscription is cancelled. Listeners run in registration order, on
     * [main], inside the pump: one that blocks holds up every window.
     */
    fun listen(listener: PlatformListener): PlatformSubscription

    /**
     * Adds [listener] to the frame loop until the returned subscription is cancelled. It runs once per drawn frame. The
     * loop draws only after [invalidate].
     */
    fun onFrame(listener: FrameListener): PlatformSubscription

    /**
     * Requests a frame. Safe from any thread. Several calls before the next frame draw one frame. Without a call the
     * loop sleeps.
     */
    fun invalidate()

    /** Pumps events and draws frames on the calling thread until [stop]. Called once, by the owner of the process. */
    fun run()

    /** Asks [run] to return after the pass it is in. Safe from any thread. */
    fun stop()

    companion object {

        /**
         * The provider on the class path, registered as a service of this interface.
         *
         * Created on first access, which starts the windowing system: access it first on the process's main thread,
         * where [run] is called. Throws where no provider is present.
         */
        val found: Platform by lazy {
            ServiceLoader.load(Platform::class.java, Platform::class.java.classLoader).firstOrNull()
                ?: error("Nothing answers nexira.platform on the class path: the assembly brought no windowing system")
        }
    }
}

/** Returned by [Platform.listen] and [Platform.onFrame]. [cancel] removes the listener. */
fun interface PlatformSubscription {
    fun cancel()
}

/** Receives each event, in order. */
fun interface PlatformListener {
    fun onEvent(event: PlatformEvent)
}

/** Receives each drawn frame. [nanos] is the loop's monotonic clock, the same for every listener in one frame. */
fun interface FrameListener {
    fun onFrame(nanos: Long)
}
