package dev.hivens.mottie

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import dev.hivens.app.windows.AppWindow
import dev.hivens.app.windows.AppWindows
import dev.hivens.launcher.platform.SingleInstance
import dev.hivens.platform.api.Platform
import dev.hivens.toolkit.compose.ComposeUi
import dev.hivens.tray.LibTrayController
import dev.hivens.tray.TrayStrings
import dev.hivens.tray.bringBack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.nio.file.Path
import kotlin.concurrent.thread
import kotlin.coroutines.EmptyCoroutineContext

/** Where Mottie stands on the desktop: its window, its place in the tray, and the way out. */
class Desk(private val application: AppWindows<ComposeUi>, private val platform: Platform, private val kept: Kept, private val data: Path) : AutoCloseable {
    private val tray = LibTrayController()
    private lateinit var shown: AppWindow<ComposeUi>

    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Whether there is a tray to be put away in. Without one a window put away could not be got back. It comes and goes with the panel. */
    val hasTray: StateFlow<Boolean> get() = tray.shown

    /** Called once [window] is open. The tray is brought up beside it, which takes a second or so. */
    fun stands(window: AppWindow<ComposeUi>) {
        shown = window
        tray.onShowWindow = ::show
        tray.onExit = application::quit
        work.launch { tray.bringBack(window.window.state.map { !it.visible }, back = ::show) }
        work.launch { SingleInstance.onSecondStart(data, ::show) }
        thread(name = "tray", isDaemon = true) {
            val icon = checkNotNull(Words::class.java.getResourceAsStream("/mottie/icon.png"))
            icon.use { tray.init(it, TrayStrings(Words["tray.idle"], Words["tray.running"], Words["tray.show"], console = null, exit = Words["tray.quit"]), "Mottie") }
        }
    }

    private fun show() = onPlatform { shown.window.visible(true); shown.window.raise() }

    private fun hide() = shown.window.visible(false)

    fun quit() = application.quit()

    /** What the person closing the window means: out of the way where there is a tray, unless they have said gone. */
    fun closed() = if (hasTray.value && kept.hides) hide() else quit()

    override fun close() {
        work.cancel()
        tray.shutdown()
    }

    private fun onPlatform(what: () -> Unit) = platform.main.dispatch(EmptyCoroutineContext) { what() }
}

val LocalDesk = staticCompositionLocalOf<Desk?> { null }

/** Whether there is a tray to put the window away in, as it is now. */
@Composable
fun hasTray(): Boolean = LocalDesk.current?.hasTray?.collectAsState()?.value == true
