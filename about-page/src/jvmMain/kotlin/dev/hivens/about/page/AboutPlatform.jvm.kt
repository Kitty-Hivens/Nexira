package dev.hivens.about.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hivens.widget.api.SystemKeys
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull

@Composable
internal actual fun rememberDisplayInfo(): String = remember {
    runCatching {
        val tk   = java.awt.Toolkit.getDefaultToolkit()
        val size = tk.screenSize
        val dpi  = tk.screenResolution
        val scale = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
            .defaultScreenDevice.defaultConfiguration.defaultTransform.scaleX
        val scaleStr = if (scale % 1.0 == 0.0) "${scale.toInt()}x" else "%.2fx".format(scale)
        "${size.width}x${size.height} · $dpi dpi · $scaleStr"
    }.getOrDefault("Unknown")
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
