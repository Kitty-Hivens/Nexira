package hivens.ui.widgets.backdrop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import hivens.themes.api.ThemeInputs
import hivens.ui.WallpaperLayer
import hivens.ui.background.BackgroundSettings
import hivens.ui.background.hasUsableImage
import hivens.ui.host.launcherServices
import hivens.ui.theme.Backdrop
import hivens.ui.theme.NxColor
import hivens.ui.widgets.Commands
import hivens.ui.widgets.Sources
import hivens.widget.api.LocalScope
import hivens.widget.api.PublishSource
import hivens.widget.api.WindowKeys
import hivens.widget.api.WindowState
import hivens.widget.api.rememberScopedCommand
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey
import hivens.widget.model.Widget

/** What the composition shows behind everything, for the planes over it to know whether they are glass over a picture. */
object BackdropKeys {
    /** What is behind the composition: a picture, or the page. Published by the backdrop drawn, the page where none is. */
    val Behind = SourceKey<Backdrop>("composition.backdrop", ScopeLevel.Composition)
}

/**
 * The person's wallpaper behind everything the composition draws, set by the background settings: a picture or a video,
 * moved with the pointer over the window, over the page's own colour while it decodes or where there is none. What it
 * shows it tells the themes module, which decides the dark scheme and the wallpaper theme from it, and the composition,
 * whose planes are glass over it. Placed first on the composition's first plane, so everything else stands over it.
 */
@Widget(id = "backdrop.wallpaper", displayName = "widget.backdrop.wallpaper", enter = "none")
@Composable
fun WallpaperBackdropWidget() {
    val settings = rememberScopedSource(Sources.Background).valueOrNull() ?: BackgroundSettings()
    val update = rememberScopedCommand(Commands.UpdateBackground)
    val pointer by rememberUpdatedState(rememberScopedSource(WindowKeys.Pointer).valueOrNull())
    val window by rememberUpdatedState(rememberScopedSource(WindowKeys.State).valueOrNull())
    val level = LocalScope.current
    val inputs = remember(level) { level?.launcherServices?.find(ThemeInputs::class) }
    PublishSource(BackdropKeys.Behind, if (settings.hasUsableImage()) Backdrop.Wallpaper else Backdrop.Page)
    // The page's colour under it: while a picture decodes, or its first video frame arrives, the wallpaper paints nothing.
    Box(Modifier.fillMaxSize().background(NxColor.page)) {
        WallpaperLayer(
            settings         = settings,
            mousePosProvider = { normalized(pointer, window) },
            // Passed on as reported and not from an initial state, which would clear the stored colours on every start
            // before the picture decoded.
            onTone           = { tone -> inputs?.wallpaper(tone) },
            // The one setting a player widget can move while the wallpaper is what its transport is pointed at, through
            // the settings, so the two sliders are one value.
            onAudioVolume    = { volume -> update?.invoke { copy(audioVolume = volume) } },
        )
    }
}

/** [pointer] over [window] as a fraction of its size, the centre where there is no pointer or no size to measure by. */
internal fun normalized(pointer: Offset?, window: WindowState?): Offset {
    val width = window?.width ?: 0
    val height = window?.height ?: 0
    if (pointer == null || width <= 0 || height <= 0) return CENTRE
    return Offset((pointer.x / width).coerceIn(0f, 1f), (pointer.y / height).coerceIn(0f, 1f))
}

private val CENTRE = Offset(0.5f, 0.5f)
