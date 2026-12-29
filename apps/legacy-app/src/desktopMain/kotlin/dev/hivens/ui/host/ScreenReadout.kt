package dev.hivens.ui.host

import dev.hivens.platform.api.Display
import dev.hivens.system.api.ScreenFacts
import dev.hivens.ui.diag.Screens

/**
 * Hands what the windowing system said about its screens to the readout everything else reads.
 *
 * On the platform's thread, since that is where the screens may be asked for at all, and called again whenever the
 * system says they changed. The main screen is the one the desktop calls main, or the first it listed where it names
 * none: a window with nowhere else to go opens there, which is what makes it the one to report.
 */
internal fun screensSeen(displays: List<Display>) {
    val main = displays.firstOrNull { it.primary }
    Screens.publish((listOfNotNull(main) + (displays - setOfNotNull(main))).map { it.facts() })
}

/**
 * One screen in the system API's words.
 *
 * The bounds are in the desktop's own units and the readout is in pixels, so each side is multiplied by what the screen
 * holds per unit. The desktop's content scale is carried as it is and nothing is worked out from it: it answers a
 * different question, and on a system where a scale belongs to a surface it is 1 however dense the screen.
 */
private fun Display.facts(): ScreenFacts = ScreenFacts(
    widthPx = (bounds.width * pixelDensity).toInt(),
    heightPx = (bounds.height * pixelDensity).toInt(),
    scale = scale,
    refreshHz = refreshHz,
)
