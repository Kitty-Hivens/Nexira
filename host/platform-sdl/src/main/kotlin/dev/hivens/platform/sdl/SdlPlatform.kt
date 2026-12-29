package dev.hivens.platform.sdl

import dev.hivens.platform.api.FrameListener
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.PlatformListener
import dev.hivens.platform.api.PlatformSubscription
import dev.hivens.platform.api.WindowHandle
import dev.hivens.platform.api.Display
import dev.hivens.platform.api.ScreenRect
import dev.hivens.app.information.api.AppInformation
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.sdl.keys.scanKey
import kotlinx.coroutines.CoroutineDispatcher
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_DISPLAY_FIRST
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_DISPLAY_LAST
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_KEY_DOWN
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_KEY_UP
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_MOUSE_MOTION
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_MOUSE_WHEEL
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_QUIT
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_TEXT_EDITING
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_TEXT_INPUT
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_CLOSE_REQUESTED
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_DISPLAY_CHANGED
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_DISPLAY_SCALE_CHANGED
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_ENTER_FULLSCREEN
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_FOCUS_GAINED
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_HIDDEN
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_FOCUS_LOST
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_LEAVE_FULLSCREEN
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_MAXIMIZED
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_MINIMIZED
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_MOUSE_ENTER
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_MOUSE_LEAVE
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_MOVED
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_PIXEL_SIZE_CHANGED
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_RESTORED
import org.lwjgl.sdl.SDLEvents.SDL_EVENT_WINDOW_SHOWN
import org.lwjgl.sdl.SDLEvents.SDL_PollEvent
import org.lwjgl.sdl.SDLEvents.SDL_PushEvent
import org.lwjgl.sdl.SDLEvents.SDL_RegisterEvents
import org.lwjgl.sdl.SDLEvents.SDL_WaitEventTimeout
import org.lwjgl.sdl.SDLHints.SDL_HINT_MOUSE_FOCUS_CLICKTHROUGH
import org.lwjgl.sdl.SDLHints.SDL_HINT_QUIT_ON_LAST_WINDOW_CLOSE
import org.lwjgl.sdl.SDLHints.SDL_SetHint
import org.lwjgl.sdl.SDLMouse.SDL_MOUSEWHEEL_FLIPPED
import org.lwjgl.sdl.SDLInit.SDL_PROP_APP_METADATA_IDENTIFIER_STRING
import org.lwjgl.sdl.SDLInit.SDL_PROP_APP_METADATA_NAME_STRING
import org.lwjgl.sdl.SDLInit.SDL_SetAppMetadataProperty
import org.lwjgl.sdl.SDLInit.SDL_INIT_VIDEO
import org.lwjgl.sdl.SDLInit.SDL_Init
import org.lwjgl.sdl.SDLInit.SDL_Quit
import org.lwjgl.sdl.SDLVideo.SDL_GetCurrentDisplayMode
import org.lwjgl.sdl.SDLVideo.SDL_GetCurrentVideoDriver
import org.lwjgl.sdl.SDLVideo.SDL_GetDisplayBounds
import org.lwjgl.sdl.SDLVideo.SDL_GetDisplayContentScale
import org.lwjgl.sdl.SDLVideo.SDL_GetDisplayName
import org.lwjgl.sdl.SDLVideo.SDL_GetDisplayUsableBounds
import org.lwjgl.sdl.SDLVideo.SDL_GetDisplays
import org.lwjgl.sdl.SDLVideo.SDL_GetPrimaryDisplay
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowDisplayScale
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowFlags
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowFromID
import org.lwjgl.sdl.SDLVideo.SDL_GetWindowPixelDensity
import org.lwjgl.sdl.SDLKeyboard.SDL_GetModState
import org.lwjgl.sdl.SDL_Rect
import org.lwjgl.system.MemoryStack
import org.lwjgl.sdl.SDL_Event
import org.slf4j.LoggerFactory
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext

/**
 * SDL3 answering [Platform]: one pump, one thread, and a frame loop that sleeps.
 *
 * SDL's event queue is one per process and `SDL_PollEvent` takes an event OFF it, so a second reader would quietly
 * steal half of everything. That is why this owns the pump and hands events out rather than letting each provider
 * ask SDL for its own.
 *
 * [run] must be called on the thread the process started on. macOS refuses window calls anywhere else, and SDL
 * refuses them off the thread that initialised video.
 */
class SdlPlatform @JvmOverloads constructor(
    /**
     * The name the desktop knows this application by: the Wayland `app_id` and the X11 `WM_CLASS`. It is what
     * matches a running window to its desktop entry, so without it the window wears a generic icon and sits apart
     * from its own launcher entry in a dock.
     *
     * Null, which is what the service lookup passes, means the application's own contract is asked
     * ([dev.hivens.app.information.api.AppInformation]). A bench that brings no answer to that contract gets a
     * window with no identity rather than no window, which is what passing null meant before this read it at all.
     */
    appId: String? = null,
    appName: String? = null,
) : Platform {

    init {
        begin(appId ?: identity()?.windowClass, appName ?: identity()?.name)
    }

    private val log = LoggerFactory.getLogger(SdlPlatform::class.java)

    private val listeners = ConcurrentLinkedQueue<PlatformListener>()
    private val frameListeners = ConcurrentLinkedQueue<FrameListener>()

    /**
     * Which windowing system SDL actually took, "wayland" or "x11" on Linux.
     *
     * On this provider and not on the contract, because it is one windowing library's word for its own backends and
     * nothing above a provider may read it. It is here at all because the whole point of this host is to be a native
     * Wayland client, and an SDL that quietly fell back to X11 would still open a window, still draw and still pass
     * every test: the only way to tell is to ask, so asking is possible.
     */
    val windowingSystem: String get() = SDL_GetCurrentVideoDriver() ?: "none"

    /** Work handed over by [main] from another thread, run at the top of the next pass. */
    private val tasks = ConcurrentLinkedQueue<Runnable>()

    private val frameWanted = AtomicBoolean(false)
    private val running = AtomicBoolean(false)

    /** The thread [run] is on, so [onMain] can answer without asking SDL. */
    @Volatile
    private var loopThread: Thread? = null

    /**
     * SDL's number for the event pushed to end a sleep early. Nothing reads it but the pass that drops it.
     *
     * Without one nothing fails and everything is late, since the loop then waits out its own timeout.
     */
    private val wakeEvent: Int = SDL_RegisterEvents(1).also {
        if (it == 0) log.warn("SDL gave no event number to wake with, the loop will wait out its timeout")
    }

    /**
     * How long a frame lasts on the fastest screen attached, which is how often there is any point drawing.
     *
     * The loop decides when to draw, so the loop is what has to be paced. The drawing target deliberately does NOT
     * wait for the display: a swap that blocks holds the one thread every window shares, and on a compositor that
     * stops asking a hidden window for frames it would hold it for good. So the wait happens here, where it is a
     * timed wait on the event queue and an event still cuts it short.
     *
     * Measured before this existed: the launcher's own interface, with the pixel background moving in it, drew as
     * fast as the machine allowed and cost about half a core doing it, on frames the screen never showed. It also
     * starved the boot running beside it, which is why the launcher was visibly slower to start.
     *
     * The fastest screen rather than the one the window is on, because one loop draws every window and the slower
     * screen then sees frames it does not show, which costs a little, where the other way round a fast screen would
     * be held to a slow one, which is visible.
     */
    @Volatile
    private var frameNanos: Long = SECOND_NANOS / DEFAULT_HZ

    override val main: CoroutineDispatcher = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            tasks.add(block)
            wake()
        }

        // A hop that is already home costs a queue entry and a wake, and the caller is usually a Compose effect
        // that runs many times a frame.
        override fun isDispatchNeeded(context: CoroutineContext): Boolean = !onMain()
    }

    override fun displays(): List<Display> {
        check(onMain()) { "the screens are asked on the platform's thread, see Platform.main" }
        val ids = SDL_GetDisplays() ?: return emptyList()
        val primary = SDL_GetPrimaryDisplay()
        return MemoryStack.stackPush().use { stack ->
            val whole = SDL_Rect.calloc(stack)
            val usable = SDL_Rect.calloc(stack)
            (0 until ids.limit()).mapNotNull { at ->
                val id = ids.get(at)
                if (!SDL_GetDisplayBounds(id, whole)) return@mapNotNull null
                // A desktop with no panels reports the same rectangle twice, which is the right answer there and not
                // a failure, so a usable area that cannot be had falls back to the whole screen rather than to zero.
                val work = if (SDL_GetDisplayUsableBounds(id, usable)) usable.rect() else whole.rect()
                // The mode the screen is in now, which carries both how often it draws and how many pixels it holds
                // per unit of the bounds above. Asked once: it is a struct SDL owns and two reads of it are two calls.
                val mode = SDL_GetCurrentDisplayMode(id)
                Display(
                    id = id.toLong(),
                    name = SDL_GetDisplayName(id).orEmpty(),
                    bounds = whole.rect(),
                    workArea = work,
                    scale = SDL_GetDisplayContentScale(id).takeIf { it > 0f } ?: 1f,
                    pixelDensity = mode?.pixel_density()?.takeIf { it > 0f } ?: 1f,
                    refreshHz = mode?.refresh_rate()?.takeIf { it > 0f } ?: 0f,
                    primary = id == primary,
                )
            }
        }
    }

    override fun onMain(): Boolean = Thread.currentThread() === loopThread

    override fun listen(listener: PlatformListener): PlatformSubscription {
        listeners.add(listener)
        return PlatformSubscription { listeners.remove(listener) }
    }

    override fun onFrame(listener: FrameListener): PlatformSubscription {
        frameListeners.add(listener)
        return PlatformSubscription { frameListeners.remove(listener) }
    }

    override fun invalidate() {
        // Already asked for is asked for: the loop draws once however many times this is called before it gets there.
        if (frameWanted.compareAndSet(false, true)) wake()
    }

    override fun stop() {
        running.set(false)
        wake()
    }

    override fun run() {
        check(running.compareAndSet(false, true)) { "the platform is already running" }
        loopThread = Thread.currentThread()
        log.info("SDL video driver: {}", SDL_GetCurrentVideoDriver())
        readFrameRate()
        val event = SDL_Event.malloc()
        var drawnAt = 0L
        try {
            while (running.get()) {
                drainTasks()
                var pumped = false
                while (SDL_PollEvent(event)) {
                    deliver(event)
                    pumped = true
                }
                if (!running.get()) continue
                val wantsFrame = frameWanted.get()
                val now = System.nanoTime()
                val due = drawnAt + frameNanos
                when {
                    // Something changed and the screen is ready for another picture.
                    wantsFrame && now >= due -> {
                        frameWanted.set(false)
                        drawnAt = beatOf(due, now, frameNanos)
                        drawFrame()
                    }
                    // Something changed and the screen is not. Waited out on the queue rather than spun, so an event
                    // that arrives meanwhile is still taken at once and the frame is drawn on the next pass.
                    wantsFrame -> {
                        val waitMs = ((due - now) / MILLI_NANOS).toInt().coerceIn(1, IDLE_MILLIS)
                        if (SDL_WaitEventTimeout(event, waitMs)) deliver(event)
                    }
                    // Nothing to draw and nothing in hand: sleep on the queue rather than spin. The timeout is a
                    // floor, not a frame rate: a wake pushed by [invalidate] or by the dispatcher returns at once,
                    // and an idle launcher costs a timed wait per IDLE_MILLIS instead of a frame per refresh.
                    !pumped -> if (SDL_WaitEventTimeout(event, IDLE_MILLIS)) deliver(event)
                }
            }
        } finally {
            event.free()
            loopThread = null
            running.set(false)
            SDL_Quit()
        }
    }

    /** Takes what a frame costs from the fastest screen attached, on the platform's thread. */
    private fun readFrameRate() {
        val fastest = runCatching { displays().maxOfOrNull { it.refreshHz } }.getOrNull() ?: 0f
        val hz = fastest.takeIf { it > 1f } ?: DEFAULT_HZ.toFloat()
        frameNanos = (SECOND_NANOS / hz).toLong().coerceAtLeast(1L)
        log.info("drawing at most {} times a second", hz.toInt())
    }

    private fun drainTasks() {
        while (true) {
            val task = tasks.poll() ?: return
            runCatching { task.run() }.onFailure { log.error("a task handed to the platform's thread threw", it) }
        }
    }

    private fun drawFrame() {
        if (frameListeners.isEmpty()) return
        val now = System.nanoTime()
        frameListeners.forEach { listener ->
            runCatching { listener.onFrame(now) }.onFailure { log.error("a frame listener threw", it) }
        }
    }

    /**
     * Ends a sleep from any thread by pushing an event of our own onto the queue. The pass that takes it off
     * recognises it as nothing and goes round again, which is the point: it is the going round that was wanted.
     */
    private fun wake() {
        if (wakeEvent == 0 || onMain()) return
        val event = SDL_Event.calloc()
        try {
            event.type(wakeEvent)
            SDL_PushEvent(event)
        } finally {
            event.free()
        }
    }

    private fun deliver(event: SDL_Event) {
        val translated = translate(event) ?: return
        listeners.forEach { listener ->
            runCatching { listener.onEvent(translated) }.onFailure { log.error("an event listener threw", it) }
        }
    }

    /** One SDL event in the contract's words, or null for one nothing above cares about, the wake among them. */
    private fun translate(event: SDL_Event): PlatformEvent? {
        val type = event.type()
        if (type == wakeEvent) return null
        if (type in SDL_EVENT_DISPLAY_FIRST..SDL_EVENT_DISPLAY_LAST) {
            // A screen arrived, left or changed its mode, so what a frame costs may have changed with it.
            readFrameRate()
            return PlatformEvent.DisplaysChanged
        }
        return when (type) {
            SDL_EVENT_QUIT -> PlatformEvent.QuitRequested

            SDL_EVENT_WINDOW_CLOSE_REQUESTED -> PlatformEvent.CloseRequested(event.window().handle())
            // The size in pixels, not the one in the desktop's units: everything above draws in pixels.
            SDL_EVENT_WINDOW_PIXEL_SIZE_CHANGED ->
                PlatformEvent.Resized(event.window().handle(), event.window().data1(), event.window().data2())
            SDL_EVENT_WINDOW_MOVED ->
                PlatformEvent.Moved(event.window().handle(), event.window().data1(), event.window().data2())
            SDL_EVENT_WINDOW_FOCUS_GAINED -> PlatformEvent.FocusChanged(event.window().handle(), focused = true)
            SDL_EVENT_WINDOW_FOCUS_LOST -> PlatformEvent.FocusChanged(event.window().handle(), focused = false)
            // Read off the window rather than out of the event, which names the change alone: a window that leaves the
            // full screen goes back to filling the work area where it did before, and says only that it left.
            SDL_EVENT_WINDOW_MINIMIZED, SDL_EVENT_WINDOW_MAXIMIZED, SDL_EVENT_WINDOW_RESTORED,
            SDL_EVENT_WINDOW_ENTER_FULLSCREEN, SDL_EVENT_WINDOW_LEAVE_FULLSCREEN -> event.window().let {
                PlatformEvent.StateChanged(it.handle(), visibilityOf(SDL_GetWindowFlags(SDL_GetWindowFromID(it.windowID()))))
            }
            SDL_EVENT_WINDOW_SHOWN -> PlatformEvent.VisibleChanged(event.window().handle(), visible = true)
            SDL_EVENT_WINDOW_HIDDEN -> PlatformEvent.VisibleChanged(event.window().handle(), visible = false)
            // SDL names the screen the window moved to in data1, as the id its own display list uses.
            SDL_EVENT_WINDOW_DISPLAY_CHANGED ->
                PlatformEvent.DisplayChanged(event.window().handle(), event.window().data1().toLong())
            SDL_EVENT_WINDOW_MOUSE_ENTER -> PlatformEvent.PointerCrossed(event.window().handle(), inside = true)
            SDL_EVENT_WINDOW_MOUSE_LEAVE -> PlatformEvent.PointerCrossed(event.window().handle(), inside = false)
            // SDL carries NOTHING in this event's data, which its own header says by omission: it documents the data
            // of moved, resized, pixel size changed and display changed, and says nothing for this one. It was read
            // here as a whole number of hundredths, so on every scaled screen the scale arrived as zero and the
            // window's state said it drew no pixels per logical unit at all. Measured at scale 2 before this.
            // The window is asked instead, which is where the answer actually lives.
            SDL_EVENT_WINDOW_DISPLAY_SCALE_CHANGED -> event.window().let {
                PlatformEvent.ScaleChanged(it.handle(), SDL_GetWindowDisplayScale(SDL_GetWindowFromID(it.windowID())))
            }

            SDL_EVENT_MOUSE_MOTION -> event.motion().let {
                val density = pixelDensity(it.windowID())
                PlatformEvent.PointerMoved(WindowHandle(it.windowID().toLong()), it.x() * density, it.y() * density)
            }
            SDL_EVENT_MOUSE_BUTTON_DOWN, SDL_EVENT_MOUSE_BUTTON_UP -> event.button().let {
                val button = pointerButton(it.button().toInt()) ?: return null
                val density = pixelDensity(it.windowID())
                PlatformEvent.PointerButtonChanged(
                    window = WindowHandle(it.windowID().toLong()),
                    button = button,
                    down = it.down(),
                    x = it.x() * density,
                    y = it.y() * density,
                    // What is held down is asked of the keyboard, because a button event carries no modifiers of its
                    // own. Without it a shift-click and a plain click were the same event, so extending a selection
                    // and picking several of anything did nothing anywhere in the launcher.
                    modifiers = modifiersOf(SDL_GetModState().toInt()),
                )
            }
            SDL_EVENT_MOUSE_WHEEL -> event.wheel().let {
                // SDL counts a wheel positive AWAY from the person, and the contract counts it positive when the
                // content goes down, which is the way every toolkit here and the systems under them report it. So
                // the vertical sign is turned over. The horizontal is not: SDL counts it positive to the right and
                // so does the contract, and there is no "away" on that axis to disagree about.
                //
                // A system told to scroll the other way round says so in `direction` rather than in the numbers, and
                // the whole event is then turned over, both axes, which is what SDL's own note says to do.
                val flip = if (it.direction() == SDL_MOUSEWHEEL_FLIPPED) -1f else 1f
                val density = pixelDensity(it.windowID())
                PlatformEvent.Scrolled(
                    window = WindowHandle(it.windowID().toLong()),
                    dx = it.x() * flip,
                    dy = -it.y() * flip,
                    // Where the pointer is, in pixels like every other position. The amounts above are counts of
                    // wheel notches and belong to no coordinate space, so nothing is done to them.
                    x = it.mouse_x() * density,
                    y = it.mouse_y() * density,
                )
            }

            SDL_EVENT_KEY_DOWN, SDL_EVENT_KEY_UP -> event.key().let {
                PlatformEvent.KeyChanged(
                    window = WindowHandle(it.windowID().toLong()),
                    // The scancode, which is where the key SITS, not the keycode, which is what it prints. The
                    // contract says this is the physical key and the keycode made it the layout's: a shortcut on
                    // PlatformKey.A did not fire for anyone typing in Cyrillic. What a key prints arrives as text.
                    key = scanKey(it.scancode()),
                    down = it.down(),
                    repeat = it.repeat(),
                    modifiers = modifiersOf(it.mod().toInt()),
                )
            }
            SDL_EVENT_TEXT_INPUT -> event.text().let {
                PlatformEvent.TextCommitted(WindowHandle(it.windowID().toLong()), it.textString().orEmpty())
            }
            SDL_EVENT_TEXT_EDITING -> event.edit().let {
                PlatformEvent.TextComposing(
                    window = WindowHandle(it.windowID().toLong()),
                    text = it.textString().orEmpty(),
                    // SDL says -1 for a caret it does not place, which the contract reads as the end.
                    caret = it.start().takeIf { start -> start >= 0 } ?: it.textString().orEmpty().length,
                )
            }
            else -> null
        }
    }

    private fun org.lwjgl.sdl.SDL_WindowEvent.handle(): WindowHandle = WindowHandle(windowID().toLong())

    /**
     * How many pixels a window draws for one unit of the desktop's own coordinates.
     *
     * This is the conversion the whole contract rests on. A windowing system reports where a pointer is in the
     * DESKTOP's units, and this contract carries pixels, because everything above draws in pixels and says so. The
     * two are the same number on an ordinary screen and differ by the screen's scale on a dense one, so without this
     * every press on a scaled screen arrived nearer the window's top left corner than the pointer actually was, by
     * exactly that scale, and nothing on an unscaled screen could ever show it. Measured at scale 2 before this.
     *
     * One for the window the event is about rather than one for the process: two screens of different scales each
     * have their own, and a window carries the scale of the screen it is on.
     */
    private fun pixelDensity(windowId: Int): Float {
        val pointer = SDL_GetWindowFromID(windowId)
        if (pointer == 0L) return 1f
        return SDL_GetWindowPixelDensity(pointer).takeIf { it > 0f } ?: 1f
    }

    companion object {
        private val log = LoggerFactory.getLogger(SdlPlatform::class.java)

        /** How long a sleeping pass waits before looking round of its own accord. A wake cuts it short. */
        private const val IDLE_MILLIS = 250

        private const val SECOND_NANOS = 1_000_000_000L
        private const val MILLI_NANOS = 1_000_000L

        /** What a frame costs where the system says nothing about the screen, which is every ordinary one. */
        private const val DEFAULT_HZ = 60

        /**
         * Starts SDL's video subsystem and answers with the platform on it, or throws saying what SDL said.
         *
         * Called once, on the thread the process started on. Prefers Wayland where the session is Wayland, since SDL
         * otherwise takes XWayland when both are offered and XWayland is what the launcher is leaving, but leaves
         * X11 behind it as the fallback rather than making Wayland a condition of starting at all.
         *
         * Overloads are generated for the arguments that have defaults, so something compiled against the version
         * of this without them goes on calling the same method. Kotlin otherwise folds defaults into one method with
         * every parameter, which is a binary break dressed as an addition.
         *
         * [appId] is the name the desktop knows this application by: the Wayland `app_id` and the X11 `WM_CLASS`. It
         * is what matches a running window to its desktop entry, so without it the window wears a generic icon and
         * sits apart from its own launcher entry in a dock. Set before the video subsystem starts, because the
         * backend reads it when it connects.
         */
        @JvmOverloads
        fun start(appId: String? = null, appName: String? = null): SdlPlatform = SdlPlatform(appId, appName)

        /**
         * Who this application is, as the contract answers it, or null where the assembly brought no answer.
         *
         * Caught rather than required: an identity is the application's to state and a bench or a probe states
         * none, and a window with a generic icon is a smaller loss than no window at all.
         */
        private fun identity(): AppInformation? =
            runCatching { AppInformation.found }
                .onFailure { log.info("No answer to the application's own information, the window opens without an identity") }
                .getOrNull()

        private fun begin(appId: String?, appName: String?) {
            // Wayland first where the session is Wayland, with X11 left on the list behind it. The hint takes a list
            // and tries each name in turn until one starts, so naming only Wayland is not a preference but a refusal
            // of everything else: SDL loads the Wayland libraries off the machine at run time, and a desktop missing
            // one of them got no window at all rather than the XWayland one the old toolkit would have given it.
            // A driver named in the environment is the person's own choice and is left alone.
            if (System.getenv("SDL_VIDEO_DRIVER") == null && System.getenv("WAYLAND_DISPLAY") != null) {
                SDL_SetHint("SDL_VIDEO_DRIVER", "wayland,x11")
            }
            // Whether the application is over is the application's answer, never SDL's.
            //
            // SDL asks to quit as soon as no window is on the desktop any more, and it counts a window taken off the
            // desktop as one that is gone: hiding the only window reports the same thing as closing it. An
            // application put away to its tray icon has done neither, and the contract says so in as many words
            // ([dev.hivens.window.api.Window.visible]), so the quit arrived while the launcher was alive and well and
            // took it down. Measured: the launcher's close button hides the window, and the process ended 25 ms later.
            SDL_SetHint(SDL_HINT_QUIT_ON_LAST_WINDOW_CLOSE, "0")
            // The press that brings a window forward also presses what is under it, which is how a window behaves on
            // every desktop but macOS. SDL throws that press away by default, so on a desktop where a window is
            // brought forward by clicking it the first click on any button did nothing.
            if (!System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)) {
                SDL_SetHint(SDL_HINT_MOUSE_FOCUS_CLICKTHROUGH, "1")
            }
            if (appId != null) SDL_SetAppMetadataProperty(SDL_PROP_APP_METADATA_IDENTIFIER_STRING, appId)
            if (appName != null) {
                SDL_SetAppMetadataProperty(SDL_PROP_APP_METADATA_NAME_STRING, appName)
                nameProcess(appName)
            }
            check(SDL_Init(SDL_INIT_VIDEO)) { "SDL did not start: ${SDL_GetError()}" }
        }
    }
}

/**
 * What the frame drawn at [now] counts as drawn at, for the next one to be due a [frame] later: the moment it was [due].
 *
 * The loop waits in whole milliseconds, so it comes to a frame up to one late. Counted from when it came, every frame
 * put off the one after it, and what moves was drawn 57 times a second on a screen of 60. A frame later than a whole
 * one starts the count anew, since there is nothing to catch up with after a rest.
 */
internal fun beatOf(due: Long, now: Long, frame: Long): Long = if (now - due < frame) due else now

/** SDL's rectangle as the contract's, read off the struct before the stack frame it sits in goes. */
private fun SDL_Rect.rect(): ScreenRect = ScreenRect(x(), y(), w(), h())
