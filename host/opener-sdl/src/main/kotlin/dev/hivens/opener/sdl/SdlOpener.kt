package dev.hivens.opener.sdl

import dev.hivens.opener.api.Opener
import org.lwjgl.sdl.SDLMisc.SDL_OpenURL
import org.slf4j.LoggerFactory

/**
 * SDL3 answering the opener contract, which on each system is that system's own way of opening an address: the
 * portal or `xdg-open` on Linux, the shell on Windows, the workspace on macOS.
 *
 * It replaces `java.awt.Desktop`, which answered this before. That one came with the whole of AWT, refused to work
 * at all where AWT had no display, and on Linux reached the same portal through a longer road.
 */
class SdlOpener : Opener {

    private val log = LoggerFactory.getLogger(SdlOpener::class.java)

    /**
     * On a thread of its own, and that is the contract's rule rather than caution.
     *
     * The system's handler is another program, and a stalled portal or a broken `xdg-open` makes the call take
     * seconds. The one thread the windowing system owns is the thread that draws, so waiting for a file manager
     * there is a frozen window for as long as it takes. The thread is a daemon, so a call that never comes back
     * cannot hold a launcher the person has quit.
     */
    override fun open(url: String) {
        val thread = Thread({
            runCatching { SDL_OpenURL(url) }
                .onFailure { log.info("The system was not able to be asked to open an address: {}", it.toString()) }
        }, "nexira-open")
        thread.isDaemon = true
        thread.start()
    }
}
