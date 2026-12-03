package dev.hivens.widget.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.WidgetSizing

/**
 * What a gallery of widgets has for one widget, an editor's palette say.
 *
 * [Pending] is the state before anybody asked, [Drawn] a picture, and [Refused] a widget that could not be composed
 * outside the place it belongs to. Refused is an ordinary outcome rather than an error: a widget is free to need a
 * context a gallery cannot hand it, and the tile falls back to its letter.
 */
sealed interface WidgetPreview {
    data object Pending : WidgetPreview

    /**
     * The widget, trimmed to what it drew, so a tile can take the widget's own proportions and the picture holds what
     * the widget covers rather than the whole frame it was drawn in.
     */
    data class Drawn(val image: ImageBitmap) : WidgetPreview

    data object Refused : WidgetPreview
}

/**
 * Where a gallery gets its pictures from, and keeps them for as long as it is open. What draws them is the host's
 * business: a desktop composes the widget into an off-screen scene, and a host that cannot answers [WidgetPreview.Refused]
 * for every kind.
 */
interface WidgetPreviewHost {
    /** What is known about [kind] right now, without asking for it to be drawn. */
    fun peek(kind: WidgetKind): WidgetPreview

    /** Draws [kind] unless it is already drawn, and records the outcome. */
    suspend fun draw(kind: WidgetKind, descriptor: WidgetDescriptor)

    /** Releases whatever the host holds. Called when the gallery leaves the composition. */
    fun close()
}

/** How the host draws a gallery's pictures, which the host provides. */
fun interface WidgetPreviewer {
    /**
     * One [WidgetPreviewHost] for the gallery that asks, holding its pictures for as long as the gallery is in the
     * composition. Ask it above whatever the gallery branches on, so a branch left does not throw the pictures away.
     */
    @Composable
    fun rememberHost(): WidgetPreviewHost
}

/** The host's previewer. The kernel's own draws nothing, so every tile shows its letter. */
val LocalWidgetPreviewer: ProvidableCompositionLocal<WidgetPreviewer> = staticCompositionLocalOf { WidgetPreviewer { remember { NoPreviews } } }

private object NoPreviews : WidgetPreviewHost {
    override fun peek(kind: WidgetKind): WidgetPreview = WidgetPreview.Refused
    override suspend fun draw(kind: WidgetKind, descriptor: WidgetDescriptor) = Unit
    override fun close() = Unit
}

/**
 * How large a frame to draw a widget into for its picture: its declared preferred size where it has one, because that
 * is the size it says it looks correct at, and where it has none a frame wide enough for the flow widgets, which are
 * the ones that declare nothing and stand at whatever height their content comes to.
 */
fun previewFrameOf(sizing: WidgetSizing): Size {
    val w = sizing.prefWidth.takeIf { it > 0 } ?: DEFAULT_FRAME_W
    val h = sizing.prefHeight.takeIf { it > 0 } ?: DEFAULT_FRAME_H
    return Size(w.toFloat(), h.toFloat())
}

private const val DEFAULT_FRAME_W = 320
private const val DEFAULT_FRAME_H = 200
