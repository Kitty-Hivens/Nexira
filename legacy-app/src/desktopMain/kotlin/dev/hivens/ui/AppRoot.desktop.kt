package dev.hivens.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import java.awt.Window
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import coil3.ComponentRegistry
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.ui.background.CustomBackground
import dev.hivens.ui.chrome.ExtraButton
import dev.hivens.ui.chrome.awtOnX11
import dev.hivens.ui.chrome.extraButton
import dev.hivens.ui.chrome.isFrom
import dev.hivens.ui.chrome.resendAsSidewaysWheel
import dev.hivens.ui.host.CompositionWindows
import dev.hivens.ui.host.OwnedCompositionWindows
import dev.hivens.ui.layers.WindowLayers
import dev.hivens.ui.render.SvgImageDecoder
import dev.hivens.themes.api.WallpaperTone
import dev.hivens.services.HostApi
import dev.hivens.widget.api.InputEvent
import dev.hivens.widget.api.WindowInputs
import dev.hivens.widget.model.Document
import java.awt.AWTEvent
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.awt.event.MouseEvent

/**
 * The pointer's thumb buttons in [window], told to the window's [input]. Compose's pointer layer only surfaces the
 * primary, secondary and tertiary buttons on this platform, so they are heard at the AWT level, where the thumb buttons
 * still arrive. The AWT event thread is the Compose UI thread in Compose Desktop.
 *
 * Which number is which depends on the toolkit (see extraButton): on X11 the sideways wheel arrives here too, and goes
 * back to the window as a wheel. A toolkit listener hears every window the process has, so only a press in [window]
 * is told, and the sideways wheel goes back to whichever window it came from.
 *
 * The back button is back, as Escape and a phone's gesture are: what the window's dismiss stack has open closes first,
 * an editor step included, and only a press that closed nothing is told.
 */
@Composable
internal fun ThumbButtons(window: Window, layers: WindowLayers, input: WindowInputs) {
    val latestLayers by rememberUpdatedState(layers)
    DisposableEffect(window, input) {
        val toolkit = Toolkit.getDefaultToolkit()
        val listener = AWTEventListener { ev ->
            if (ev is MouseEvent && ev.id == MouseEvent.MOUSE_PRESSED) {
                when (extraButton(ev.button, awtOnX11)) {
                    ExtraButton.Back        -> if (ev.isFrom(window)) thumbBack(latestLayers, input)
                    ExtraButton.Forward     -> if (ev.isFrom(window)) thumbForward(latestLayers, input)
                    ExtraButton.ScrollLeft  -> resendAsSidewaysWheel(ev, toRight = false)
                    ExtraButton.ScrollRight -> resendAsSidewaysWheel(ev, toRight = true)
                    ExtraButton.None        -> Unit
                }
            }
        }
        toolkit.addAWTEventListener(listener, AWTEvent.MOUSE_EVENT_MASK)
        onDispose { toolkit.removeAWTEventListener(listener) }
    }
}

/** The thumb's back button: closes the top of [layers]' dismiss stack, or tells [input] when nothing is open. */
@OptIn(HostApi::class)
internal fun thumbBack(layers: WindowLayers, input: WindowInputs) {
    val stack = layers.dismiss
    if (stack.handlesBack) stack.dismissTop() else input.deliver(InputEvent.Button("back", modal = layers.modalOpen))
}

/** The thumb's forward button, told to [input]. It has nothing to close. */
@OptIn(HostApi::class)
internal fun thumbForward(layers: WindowLayers, input: WindowInputs) {
    input.deliver(InputEvent.Button("forward", modal = layers.modalOpen))
}

@Composable
internal actual fun WallpaperLayer(
    settings: BackgroundSettings,
    mousePosProvider: () -> Offset,
    onTone: (WallpaperTone) -> Unit,
    onAudioVolume: (Float) -> Unit,
) {
    CustomBackground(
        settings         = settings,
        mousePosProvider = mousePosProvider,
        onTone           = onTone,
        onAudioVolume    = onAudioVolume,
    )
}

@Composable
internal actual fun OwnedWindows(document: Document, windows: CompositionWindows) = OwnedCompositionWindows(document, windows)

internal actual fun ComponentRegistry.Builder.addPlatformDecoders() {
    add(SvgImageDecoder.Factory())
}
