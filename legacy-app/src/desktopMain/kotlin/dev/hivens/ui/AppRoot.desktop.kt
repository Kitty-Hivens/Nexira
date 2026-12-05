package dev.hivens.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import coil3.ComponentRegistry
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.ui.background.CustomBackground
import dev.hivens.ui.host.CompositionWindows
import dev.hivens.ui.host.OwnedCompositionWindows
import dev.hivens.ui.layers.WindowLayers
import dev.hivens.ui.render.SvgImageDecoder
import dev.hivens.themes.api.WallpaperTone
import dev.hivens.services.HostApi
import dev.hivens.widget.api.InputEvent
import dev.hivens.widget.api.WindowInputs
import dev.hivens.widget.model.Document

/**
 * The pointer's thumb buttons, told to the window's [input].
 *
 * Ordinary Compose pointer events now. They used to be read at the AWT level, because Compose Desktop's pointer layer
 * surfaced only the primary, secondary and tertiary buttons and the toolkit numbered the rest differently per
 * platform: on X11 the server spent buttons 4 to 7 on the wheel, so reading 4 and 5 as back and forward turned a
 * sideways swipe into a jump through history. The pump names buttons by what they MEAN, so the numbering, the
 * per-window filtering and the sideways wheel re-sent as a wheel are all gone with it.
 *
 * The back button is back, as Escape and a phone's gesture are: what the window's dismiss stack has open closes
 * first, an editor step included, and only a press that closed nothing is told.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.thumbButtons(layers: WindowLayers, input: WindowInputs): Modifier = composed {
    val latest by rememberUpdatedState(layers)
    pointerInput(input) {
        awaitPointerEventScope {
            while (true) {
                // Before anything drawn under the pointer: the thumb buttons are the window's, not a button's.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Press) continue
                when (event.button) {
                    PointerButton.Back -> thumbBack(latest, input)
                    PointerButton.Forward -> thumbForward(latest, input)
                    else -> continue
                }
                event.changes.forEach { it.consume() }
            }
        }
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
