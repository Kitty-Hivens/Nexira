package dev.hivens.filedialog.sdl

import dev.hivens.filedialog.api.FileDialog
import org.junit.jupiter.api.Tag
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLHints.SDL_HINT_FILE_DIALOG_DRIVER
import org.lwjgl.sdl.SDLHints.SDL_SetHint
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.platform.sdl.SdlPlatform
import dev.hivens.window.api.WindowSpec
import dev.hivens.window.sdl.SdlWindows
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A real dialog, drawn by the desktop, answered by a person or closed from outside.
 *
 * The thing this exists to measure, and the reason it is worth the trouble: whether the ANSWER needs SDL's pump to be
 * running. A dialog belongs to the desktop, so it opens either way, but SDL hands the answer back through a callback,
 * and if that callback only arrives while something is pumping then this provider cannot serve a launcher that has no
 * SDL loop. That decides whether the old launcher can drop its own file dialog library before it moves onto the host,
 * or only after.
 *
 * Opt-in, and the window it opens has to be closed by hand or from outside, so it is not something CI runs:
 *
 * ```
 * XDG_RUNTIME_DIR=/run/user/1000/nxhypr WAYLAND_DISPLAY=wayland-1 NEXIRA_SDL_PROBE=1 \
 *   ./gradlew :file-dialog-sdl:test --tests '*LiveFileDialogProbe' -i
 * ```
 *
 * `NEXIRA_SDL_PROBE_PUMP=0` runs the same thing with the pump stopped once the dialog is up, which is the
 * measurement: an answer that still arrives means the callback is not the loop's to deliver.
 */
@Tag("integration")
class LiveFileDialogProbe {

    @Test
    fun `a desktop file dialog opens and its answer comes back`() {
        if (System.getenv("NEXIRA_SDL_PROBE") == null) return
        refuseSomebodyElsesDesktop()
        val pumping = System.getenv("NEXIRA_SDL_PROBE_PUMP") != "0"
        val hold = System.getenv("NEXIRA_SDL_PROBE_HOLD")?.toLongOrNull()?.coerceIn(2_000L, 120_000L) ?: 12_000L

        val platform = SdlPlatform.start()
        val windows = SdlWindows(platform)
        val answered = AtomicReference<String?>(null)
        val failure = AtomicReference<Throwable?>(null)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        // When each thing happened, so an answer that arrived BEFORE the pump stopped is told apart from one that
        // arrived after. Without this, a dialog that never opened and a cancel that really came back read the same.
        val started = System.nanoTime()
        val asked = AtomicReference(0L)
        val stopped = AtomicReference(0L)
        val came = AtomicReference(0L)
        val said = AtomicReference("")
        fun since() = (System.nanoTime() - started) / 1_000_000

        val outside = Executors.newSingleThreadScheduledExecutor()
        outside.schedule({
            platform.main.dispatch(EmptyCoroutineContext) {
                runCatching {
                    val window = windows.open(
                        WindowSpec(title = "nexira-dialog-probe", width = 640, height = 420, visibility = WindowVisibility.Normal),
                    )
                    scope.launch {
                        runCatching {
                            asked.set(since())
                            // No parent unless asked for: the probe's window carries no graphics surface and so is never
                            // mapped, and a parent the compositor cannot export is a parent a portal may refuse.
                            // Which backend SDL reaches for. Left alone it chooses, and what it chose is not
                            // reported anywhere, so a dialog that never appears gives no clue which half failed.
                            System.getenv("NEXIRA_SDL_PROBE_DRIVER")?.let {
                                println("forcing SDL file dialog driver: $it -> ${SDL_SetHint(SDL_HINT_FILE_DIALOG_DRIVER, it)}")
                            }
                            val parent = if (System.getenv("NEXIRA_SDL_PROBE_PARENT") == "1") window.handle else null
                            val picked = SdlFileDialogs(platform).openFolder(FileDialog(window = parent, title = "Pick any folder"))
                            came.set(since())
                            // Read even on a cancel. A cancel is not an error by the contract, so the provider does
                            // not look; but when a dialog never opened, what the system said is the only clue there
                            // is, and it was being thrown away.
                            said.set(SDL_GetError().orEmpty())
                            answered.set(picked?.address ?: "cancelled")
                        }.onFailure(failure::set)
                    }
                }.onFailure(failure::set)
            }
        }, 200, TimeUnit.MILLISECONDS)

        // With the pump stopped the loop returns, and whether the callback still lands is the whole question.
        if (!pumping) outside.schedule({ stopped.set(since()); platform.stop() }, 2_000, TimeUnit.MILLISECONDS)
        outside.schedule({ platform.stop() }, hold, TimeUnit.MILLISECONDS)

        platform.run()
        // The loop has returned, and with the pump stopped early this is where the whole measurement happens: the
        // dialog is still up, somebody closes it, and whether the answer lands with nothing pumping is the question.
        // So the wait after the loop is as long as the hold, not a token moment.
        val until = System.nanoTime() + hold * 1_000_000L
        while (answered.get() == null && System.nanoTime() < until) Thread.onSpinWait()
        outside.shutdownNow()

        failure.get()?.let { throw AssertionError("opening a desktop file dialog threw", it) }
        println("pump running while waiting: $pumping")
        println("answer: ${answered.get() ?: "none arrived"}")
        println("SDL said: '${said.get()}'")
        println("milliseconds: asked at ${asked.get()}, pump stopped at ${stopped.get()}, answer at ${came.get()}")
        if (!pumping && came.get() in 1..stopped.get()) {
            println("INCONCLUSIVE: the answer beat the pump stopping, so this says nothing about needing one")
        }
        assertTrue(answered.get() != null, "the dialog never answered, so nothing here can tell a cancel from a hang")
    }
}

/**
 * Refuses to run while the session bus is the one the person is actually logged into.
 *
 * A file dialog does NOT travel the way a window does. The window goes to whatever compositor WAYLAND_DISPLAY names,
 * so pointing that at a nested one is enough for everything else here. The dialog goes over D-Bus to a desktop
 * portal, which is a second channel with its own address, and leaving DBUS_SESSION_BUS_ADDRESS alone sends the
 * request to the portal of the real session. That is not a theory: it put a file chooser on the owner's own screen,
 * in the middle of his work, with the wrong theme, which is how it was found.
 *
 * So a probe that opens a dialog has to be told BOTH. Run it with the nested session's bus, which can be read out of
 * any process inside that session:
 *
 * ```
 * DBUS_SESSION_BUS_ADDRESS=$(tr '\0' '\n' < /proc/<a nested process>/environ | grep ^DBUS_SESSION_BUS_ADDRESS= | cut -d= -f2-)
 * ```
 */
private fun refuseSomebodyElsesDesktop() {
    val bus = System.getenv("DBUS_SESSION_BUS_ADDRESS").orEmpty()
    check(bus.isNotBlank()) {
        "no DBUS_SESSION_BUS_ADDRESS is set, so a dialog would reach whatever portal a default address finds"
    }
    // A login session's bus is always /run/user/<uid>/bus. A nested session started with dbus-run-session gets a
    // socket of its own somewhere else, which is exactly what tells the two apart.
    val loginSession = Regex("""unix:path=/run/user/\d+/bus""").containsMatchIn(bus)
    check(!loginSession) {
        "DBUS_SESSION_BUS_ADDRESS is $bus, the bus of the desktop somebody is logged into. A dialog opened now would " +
            "appear on their screen rather than in the nested session. Pass the nested session's own bus, see above."
    }
}
