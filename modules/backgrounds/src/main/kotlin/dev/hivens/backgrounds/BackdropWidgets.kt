package dev.hivens.backgrounds

import dev.hivens.window.input.api.WindowInputKeys
import dev.hivens.window.api.WindowState
import dev.hivens.system.api.HostSystemKeys
import androidx.compose.runtime.collectAsState
import dev.hivens.background.api.BackgroundKeys
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import dev.hivens.themes.api.ThemesKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.BackgroundFrame
import dev.hivens.background.api.BackgroundSource
import androidx.compose.runtime.remember
import dev.hivens.themes.api.WallpaperTone
import dev.hivens.ui.theme.Motion
import androidx.compose.runtime.LaunchedEffect
import dev.hivens.background.api.hasUsableImage
import dev.hivens.ui.theme.NxColor
import dev.hivens.scope.PublishSource
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget

/**
 * What stands behind everything the composition draws, set by the background settings: the person's own picture or
 * video while it is on, moved with the pointer over the window, and otherwise the background source chosen, or the
 * launcher's default source where none is chosen or the chosen one is gone, over the page's own colour while either is
 * being made ready or where there is neither. What it shows it tells the themes module, which decides the dark scheme
 * and the wallpaper theme from a picture, and the composition, whose planes are glass over it. A source holds still
 * while the look holds ambient movement still and while nobody is looking at the window. Placed first on the
 * composition's first plane, so everything else stands over it.
 */
@Widget(id = "backdrop.wallpaper", displayName = "widget.backdrop.wallpaper", enter = "none")
@Composable
fun WallpaperBackdropWidget() {
    val settings = rememberScopedSource(BackgroundKeys.Settings).valueOrNull() ?: BackgroundSettings()
    val update = rememberScopedCommand(BackgroundKeys.Update)
    val pointer by rememberUpdatedState(rememberScopedSource(WindowInputKeys.Pointer).valueOrNull())
    val window by rememberUpdatedState(rememberScopedSource(HostSystemKeys.Window).valueOrNull()?.state?.collectAsState()?.value)
    val tell = rememberScopedCommand(ThemesKeys.TellWallpaper)
    val picture = settings.hasUsableImage()
    val source = if (picture) null else rememberBackgroundSource(settings)
    PublishSource(BackgroundKeys.Behind, picture || source != null)
    val parts = rememberScopedSource(WallpaperPartsKey).valueOrNull()
    // The page's colour under it: while a picture decodes, or its first video frame arrives, the wallpaper paints nothing.
    Box(Modifier.fillMaxSize().background(NxColor.page)) {
        if (source != null) {
            source.Draw(rememberBackgroundFrame(), Modifier.fillMaxSize())
            LaunchedEffect(source.id) { tell?.invoke(WallpaperTone.NONE) }
            return@Box
        }
        if (parts == null) return@Box
        WallpaperPicture(
            settings = settings,
            parts = parts,
            seen = window.lookedAt(),
            pointer = { normalized(pointer, window) },
            tell = { tone -> tell?.invoke(tone) },
            keepVolume = { volume -> update?.invoke { it.copy(audioVolume = volume) } },
        )
    }
}

/**
 * What the background source draws in front of everything else the composition draws, the falling snow and the snow
 * lying on the ledges of what stands in front of the background: nothing where the background is the person's picture,
 * no source is there, or the source draws nothing in front. Stood as a resident, after what it falls in front of.
 */
@Widget(id = "backdrop.front", displayName = "widget.backdrop.front", enter = "none")
@Composable
fun FrontBackdropWidget() {
    val settings = rememberScopedSource(BackgroundKeys.Settings).valueOrNull() ?: BackgroundSettings()
    if (settings.hasUsableImage()) return
    val source = rememberBackgroundSource(settings) ?: return
    source.DrawOver(rememberBackgroundFrame(), Modifier.fillMaxSize())
}

/** The background source chosen in [settings], or the launcher's default where none is chosen or the chosen one is gone. */
@Composable
private fun rememberBackgroundSource(settings: BackgroundSettings): BackgroundSource? {
    val sources = rememberScopedSource(BackgroundKeys.Sources).valueOrNull().orEmpty()
    return sources.firstOrNull { it.id == settings.source } ?: sources.firstOrNull()
}

/**
 * What a background source is told of the window: where the pointer is, the composition's ledges, and whether to hold
 * still, which it does while the look holds ambient movement still and while nobody is looking at the window.
 */
@Composable
private fun rememberBackgroundFrame(): BackgroundFrame {
    val pointer by rememberUpdatedState(rememberScopedSource(WindowInputKeys.Pointer).valueOrNull())
    val window by rememberUpdatedState(rememberScopedSource(HostSystemKeys.Window).valueOrNull()?.state?.collectAsState()?.value)
    val board = rememberScopedSource(BackgroundKeys.Ledges).valueOrNull()
    val still = Motion.drift == null || !window.lookedAt()
    return remember(board, still) { BackgroundFrame(pointer = { normalized(pointer, window) }, ledges = { board?.ledges().orEmpty() }, still = still) }
}

/**
 * Whether anybody is looking at this window, which is what decides whether what is drawn in it moves.
 *
 * Not whether it holds the keyboard. The wallpaper used to stop the moment the window lost focus, so a window plainly
 * visible beside another one, or on a second screen, was frozen while being looked at, while the parallax beside it
 * asked nothing at all and followed the pointer either way. Two things drawn one behind the other disagreed about what
 * being in use means, which is the fault rather than either answer on its own.
 *
 * What a widget can read of the window says minimised and says nothing about a window hidden to the tray, so that
 * second case is not answered here. It is the smaller one by far, since a hidden window draws nothing anyway, and
 * naming it needs a field on the state a widget sees. See #777 and #836.
 */
internal fun WindowState?.lookedAt(): Boolean = this != null && !minimized

/** [pointer] over [window] as a fraction of its size, the centre where there is no pointer or no size to measure by. */
internal fun normalized(pointer: Offset?, window: WindowState?): Offset {
    if (pointer == null || window == null || window.width <= 0 || window.height <= 0) return CENTRE
    // The pointer is told in dp and the window's size in pixels.
    val scale = window.scale.takeIf { it > 0f } ?: 1f
    val width = window.width / scale
    val height = window.height / scale
    return Offset((pointer.x / width).coerceIn(0f, 1f), (pointer.y / height).coerceIn(0f, 1f))
}

private val CENTRE = Offset(0.5f, 0.5f)
