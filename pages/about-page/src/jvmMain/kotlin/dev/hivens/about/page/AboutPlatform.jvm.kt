package dev.hivens.about.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.ScreenFacts
import dev.hivens.widget.api.SystemKeys
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * What the screen is, as the host reports it and not as this page works out for itself.
 *
 * It used to ask the toolkit's graphics environment, which answered in that toolkit's logical points rather than in
 * pixels, and asking it at all started a windowing half the launcher no longer draws through. The host knows what it
 * opened the window on, so the host is asked, the same way the backend below is.
 *
 * The pixels it says, so a dense screen reads as what it really holds, then what the desktop says it scales contents
 * by, then how often the screen draws. There is no dots per inch here and there is not going to be: the windowing
 * system this host talks to dropped the question as unanswerable, since nothing tells a client how large the panel
 * physically is, and the figure the toolkit used to hand over was a constant dressed as a measurement.
 */
@Composable
internal actual fun rememberDisplayInfo(): String {
    val screen = rememberScopedSource(HostSystemKeys.Screen).valueOrNull() ?: ScreenFacts.unknown
    return remember(screen) { screen.line() }
}

private fun ScreenFacts.line(): String {
    if (widthPx <= 0 || heightPx <= 0) return "Unknown"
    val scaleText = if (scale % 1.0f == 0f) "${scale.toInt()}x" else "%.2fx".format(scale)
    val refreshText = if (refreshHz > 1f) " · ${refreshHz.toInt()} Hz" else ""
    return "${widthPx}x$heightPx · $scaleText$refreshText"
}

/**
 * How the interface is drawn, as the host reports it and not as this page works out for itself.
 *
 * It used to name the windowing system from the environment, and that answer was right only while the launcher
 * always went through the compatibility layer. It stopped being right the day the launcher talked to the session
 * directly, and nothing noticed, because the variable it read is set on any session that merely HAS a compatibility
 * layer: the page went on reporting one the launcher was no longer using. The host knows what it took, so the host
 * is asked. The same goes for the backend, which a request-shaped property reported as "default" on every machine.
 */
@Composable
internal actual fun rememberRendererInfo(): String =
    rememberScopedSource(SystemKeys.RenderBackend).valueOrNull() ?: "unknown"
