package dev.hivens.mottie

import androidx.compose.runtime.staticCompositionLocalOf
import dev.hivens.app.windows.AppWindow
import dev.hivens.app.windows.AppWindows
import dev.hivens.platform.api.Platform
import dev.hivens.toolkit.compose.ComposeUi
import dev.hivens.tray.LibTrayController
import dev.hivens.tray.TrayStrings
import kotlin.concurrent.thread
import kotlin.coroutines.EmptyCoroutineContext

/** Where Mottie stands on the desktop: its window, its place in the tray, and the way out. */
class Desk(private val application: AppWindows<ComposeUi>, private val platform: Platform, private val kept: Kept) : AutoCloseable {
    private val tray = LibTrayController()
    private lateinit var shown: AppWindow<ComposeUi>

    /** Whether there is a tray to be put away in. Without one a window put away could not be got back. */
    val hasTray: Boolean get() = tray.isSupported

    /** Called once [window] is open. The tray is brought up beside it, which takes a second or so. */
    fun stands(window: AppWindow<ComposeUi>) {
        shown = window
        tray.onShowWindow = { onPlatform { window.window.visible(true); window.window.raise() } }
        tray.onExit = application::quit
        thread(name = "tray", isDaemon = true) {
            val icon = checkNotNull(Words::class.java.getResourceAsStream("/mottie/icon.png"))
            icon.use { tray.init(it, TrayStrings(Words["tray.idle"], Words["tray.running"], Words["tray.show"], console = null, exit = Words["tray.quit"]), "Mottie") }
        }
    }

    private fun hide() = shown.window.visible(false)

    fun quit() = application.quit()

    /** What the person closing the window means: out of the way where there is a tray, unless they have said gone. */
    fun closed() = if (hasTray && kept.hides) hide() else quit()

    override fun close() = tray.shutdown()

    private fun onPlatform(what: () -> Unit) = platform.main.dispatch(EmptyCoroutineContext) { what() }
}

val LocalDesk = staticCompositionLocalOf<Desk?> { null }
