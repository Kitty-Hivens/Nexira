package dev.hivens.window

import dev.hivens.platform.api.Display
import dev.hivens.platform.api.Platform
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.slf4j.LoggerFactory

/**
 * What the launcher asks of a window beyond what the contract already answers.
 *
 * There is deliberately little here. The window contract reports what the window IS as one piece of state, which is
 * the job an object of this module's own used to do by folding the toolkit's events, the window manager's properties
 * and the frame's extended state into one answer. None of that is needed when the thing that owns the window says it
 * outright, so what is left is the few questions the launcher asks in its own words.
 */

/** Whether the window is filling the screen, as the system last said. */
val WindowState.maximized: Boolean get() = visibility == WindowVisibility.Maximized

/** Whether the window is out of the way in the desktop's bar, as the system last said. */
val WindowState.minimized: Boolean get() = visibility == WindowVisibility.Minimized

/**
 * Fills the screen, or stops.
 *
 * Decided by what the system has SAID, so a second press before it answers the first repeats that request rather
 * than sending the opposite one, which is what made a caption button flip-flop against a slow window manager.
 */
fun Window.toggleMaximize() {
    show(if (state.value.maximized) WindowVisibility.Normal else WindowVisibility.Maximized)
}

/** Brings the window back out of the desktop's bar, and does nothing to one that is not in it. */
fun Window.unminimize() {
    if (state.value.minimized) show(WindowVisibility.Normal)
}

/**
 * Keeps the window's smallest size at [design], cut to a safe fraction of the screen the window is actually on, and
 * works it out again when the window crosses to another screen.
 *
 * A minimum bigger than a small screen leaves a window that cannot be made to fit it, which is why the screen is
 * asked at all. Suspends for the window's life: it is a standing promise, not a setting applied once.
 *
 * On the platform's thread, because it asks the windowing system about the screens.
 */
suspend fun Window.keepMinimumSize(design: WindowSize, platform: Platform) {
    check(platform.onMain()) { "the screens are asked on the platform's thread, see Platform.main" }
    state.map { it.display }.distinctUntilChanged().collect { on ->
        val screens = runCatching { platform.displays() }
            .onFailure { log.warn("Could not ask the system about its screens, the smallest size stays as asked", it) }
            .getOrDefault(emptyList())
        minimumSizeFor(design, screens.firstOrNull { it.id == on } ?: screens.firstOrNull { it.primary } ?: screens.firstOrNull())
    }
}

private fun Window.minimumSizeFor(design: WindowSize, screen: Display?) {
    val safe = if (screen == null) design else {
        computeSafeWindowMinSize(design.width, design.height, WindowSize(screen.bounds.width, screen.bounds.height))
    }
    minimumSize(safe.width, safe.height)
}

private val log = LoggerFactory.getLogger("ShellWindow")
