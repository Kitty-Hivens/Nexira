package dev.hivens.platform.api

import kotlinx.coroutines.CoroutineDispatcher
import java.util.ServiceLoader

/**
 * The machine's windowing system as one thing: the thread it insists on, the events it reports, and the moments it
 * gives to draw in.
 *
 * There is exactly one of these in a process, because the systems behind it allow exactly one. SDL has a single
 * `SDL_PollEvent` that returns the window's events, the pointer's, the keyboard's, the gamepad's and the tray's
 * together, and polling it from two places loses whichever call did not get there first. So the pump has one owner,
 * and everything else [listen]s. That is the reason this contract exists at all, instead of each provider calling the
 * windowing system when it feels like it.
 *
 * What a provider of this does NOT decide: what a window is, how it is drawn into, how a press reaches a widget. Those
 * are contracts of their own, answered by providers that stand on this one. This answers only who owns the thread, what
 * happened, and when to draw.
 *
 * Every call here belongs on [main] unless it says otherwise.
 */
interface Platform {

    /**
     * The one thread the windowing system may be called from.
     *
     * Not a convention but a rule of the systems underneath: macOS refuses window calls off the thread the process
     * started on, and SDL refuses them off the thread that initialised video. It replaces the AWT event thread for
     * everything that draws, so code that used to hop to AWT hops here.
     */
    val main: CoroutineDispatcher

    /** Whether the caller is already on [main], so a hop can be skipped rather than scheduled. */
    fun onMain(): Boolean

    /**
     * The screens the windowing system knows about now, in the order it lists them.
     *
     * Asked rather than watched, because the answer is only wanted at the moments something is placed: a window
     * opening where it was left, a dialog going near its parent, a person dragging a window to another screen. What
     * CHANGES is already reported as [PlatformEvent.DisplaysChanged], and whoever cares asks again then.
     *
     * Here and not on the window's contract because the platform already owns the word: it is the thing that says a
     * screen arrived or left, and a concept with two owners is a concept the two will disagree about. Empty where the
     * system reports none, which is a headless session rather than an error.
     *
     * On [main], like everything else the windowing system answers.
     */
    fun displays(): List<Display>

    /**
     * Takes [listener] into the pump until the returned handle is closed. Listeners are called in the order they
     * registered, on [main], inside the pump, so one that blocks holds up every window.
     */
    fun listen(listener: PlatformListener): PlatformSubscription

    /**
     * Takes [listener] into the frame loop until the returned handle is closed. A frame listener is called once per
     * frame the loop decides to draw, which is not every pass of the pump: the loop sleeps while nothing has asked
     * for one. Ask with [invalidate].
     */
    fun onFrame(listener: FrameListener): PlatformSubscription

    /**
     * Says that something changed and a frame is wanted. Cheap and safe to call from any thread, and safe to call
     * many times before the next frame: the loop draws once.
     *
     * This is what keeps an idle launcher at no cost. Without it the loop would either spin at the display's rate
     * drawing nothing new, which is what an animated window on AWT cost about a quarter of a core to do, or sleep
     * through a change nobody told it about.
     */
    fun invalidate()

    /**
     * Pumps events and draws frames on the calling thread until [stop]. Called once, by whoever owns the process, and
     * it does not return before then.
     */
    fun run()

    /** Asks [run] to return after the pass it is in. Safe from any thread. */
    fun stop()

    companion object {

        /**
         * The windowing system this build was assembled with, found on the class path.
         *
         * The contract finds its own provider, so whoever runs an application names this contract and nothing else:
         * not a provider class, not a windowing library, and no choice between them. Which system the application
         * talks to is decided by which provider the assembly brings, which is what makes the system replaceable at
         * all. A provider registers itself as a service of this interface and is made the first time anything asks.
         *
         * **Asked first on the thread the process started on.** The provider starts the windowing system as it is
         * made, and that is the one call every system underneath refuses anywhere else, so the first ask belongs
         * where [run] is going to be called. Everything after that reads the same instance, since there is exactly
         * one pump in a process.
         *
         * It throws where no provider is there. An application with no windowing system has nowhere to draw, so its
         * absence is a build put together wrong, and a stand-in would only move the same failure to the first
         * window.
         */
        val found: Platform by lazy {
            ServiceLoader.load(Platform::class.java, Platform::class.java.classLoader).firstOrNull()
                ?: error("Nothing answers nexira.platform on the class path: the assembly brought no windowing system")
        }
    }
}

/** What [Platform.listen] and [Platform.onFrame] hand back: closing it takes the listener out of the loop. */
fun interface PlatformSubscription {
    fun cancel()
}

/** Takes each event the pump reports, in the order it happened. */
fun interface PlatformListener {
    fun onEvent(event: PlatformEvent)
}

/**
 * Takes each frame the loop decides to draw. [nanos] is the loop's own clock, monotonic and shared by every listener
 * in one frame, so two things drawn in the same frame agree on when it is.
 */
fun interface FrameListener {
    fun onFrame(nanos: Long)
}
