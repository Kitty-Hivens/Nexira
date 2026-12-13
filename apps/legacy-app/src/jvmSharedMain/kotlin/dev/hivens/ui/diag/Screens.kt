package dev.hivens.ui.diag

import dev.hivens.system.api.ScreenFacts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the screens are, as the host last read them off the windowing system.
 *
 * Here rather than asked where it is wanted, for the reason the render backend above is: only the host can ask, and it
 * may only ask on the one thread the windowing system allows. A reader in the middle of laying out a page is on that
 * thread sometimes and not others, and one that is not would either throw or be told whatever a toolkit guesses. So the
 * host reads it where it is allowed to and publishes, and everything else reads the answer.
 *
 * It replaces what the launcher used to ask AWT's graphics environment for. That answer was in the toolkit's logical
 * points rather than in pixels, and asking for it started AWT's X11 half in a launcher that draws through SDL.
 *
 * A host that never publishes leaves the readout unknown, which is what the phone does.
 */
object Screens {

    private val published = MutableStateFlow(ScreenFacts.unknown)

    /** The main screen as it changes, [ScreenFacts.unknown] before a host has published one. */
    val state: StateFlow<ScreenFacts> = published.asStateFlow()

    /**
     * The tallest screen attached, in its own pixels, 0 before a host has published or where the system reported no
     * screen at all. What a wallpaper is scaled down to: the tallest, because the window may be dragged to any of them
     * and a copy made for the shorter one is a copy the framebuffer stretches back up.
     */
    @Volatile
    var tallestPixelHeight: Int = 0
        private set

    /** Takes what the windowing system says now, both halves at once because they come from the same one read. */
    fun publish(main: ScreenFacts, tallestPixelHeight: Int) {
        published.value = main
        this.tallestPixelHeight = tallestPixelHeight
    }
}
