package dev.hivens.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import coil3.ComponentRegistry
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.ui.background.CustomBackground
import dev.hivens.ui.background.rememberDeviceTilt
import dev.hivens.themes.api.WallpaperTone
import dev.hivens.ui.host.CompositionWindows
import dev.hivens.ui.layers.Layer
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.widget.model.Document

@Composable
internal actual fun WallpaperLayer(
    settings: BackgroundSettings,
    mousePosProvider: () -> Offset,
    onTone: (WallpaperTone) -> Unit,
    onAudioVolume: (Float) -> Unit,
) {
    val tilt = rememberDeviceTilt(enabled = settings.parallaxIntensity > 0f)
    CustomBackground(
        settings         = settings,
        mousePosProvider = {
            val touch = mousePosProvider()
            val shift = tilt()
            Offset((touch.x + shift.x).coerceIn(0f, 1f), (touch.y + shift.y).coerceIn(0f, 1f))
        },
        onTone           = onTone,
        onAudioVolume    = onAudioVolume,
    )
}

/** A phone has one window, so a window a composition owns is shown over it as a modal layer. */
@Composable
internal actual fun OwnedWindows(document: Document, windows: CompositionWindows) {
    val open by windows.open.collectAsState()
    document.compositions.forEach { (name, composition) ->
        key(name) {
            Layer(visible = name in open, modal = true, onDismissRequest = { windows.close(name) }, dismissOnOutsidePress = false) {
                NxSurface(SurfaceKind.Page, Modifier.fillMaxSize()) { CompositionContent(name, composition.start) }
            }
        }
    }
}

internal actual fun ComponentRegistry.Builder.addPlatformDecoders() = Unit
