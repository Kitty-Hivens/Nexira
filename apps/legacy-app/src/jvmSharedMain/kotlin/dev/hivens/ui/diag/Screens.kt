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
 */
object Screens {

    private val published = MutableStateFlow(emptyList<ScreenFacts>())
    private val first = MutableStateFlow(ScreenFacts.unknown)

    /** Every screen as they change, the main one first, none before a host has published them. */
    val all: StateFlow<List<ScreenFacts>> = published.asStateFlow()

    /** The main screen as it changes, [ScreenFacts.unknown] before a host has published one. */
    val main: StateFlow<ScreenFacts> = first.asStateFlow()

    /** Takes what the windowing system says now, the main screen first. */
    fun publish(screens: List<ScreenFacts>) {
        published.value = screens
        first.value = screens.firstOrNull() ?: ScreenFacts.unknown
    }
}
