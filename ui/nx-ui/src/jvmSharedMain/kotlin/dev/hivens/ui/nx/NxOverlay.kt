package dev.hivens.ui.nx

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.layers.layerBody
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType

/**
 * Something opened over what is open, as a page of its own laid over it: a title, a way out, and [content] under them,
 * sized by the window it opens in. On a phone's width it takes the whole window, with nothing of what is under it in
 * sight, and on a wider one it is a panel over a scrim, a smaller share of the window the wider the window is, so a
 * settings page does not sprawl across a large screen.
 *
 * It stands on the window's modal layer, as [NxDialog] does. Escape, back and a press beside the panel ask [back]
 * where it is given, a step back inside what it shows, and [onDismissRequest] otherwise. The close button in its title,
 * which [closeDescription] names for a screen reader, asks [onDismissRequest] from anywhere.
 */
@Composable
fun NxOverlay(
    title: String,
    onDismissRequest: () -> Unit,
    closeDescription: String,
    /** A way back inside what the overlay shows, drawn before the title where there is one: a list's item back to the list. */
    back: (() -> Unit)? = null,
    backDescription: String? = null,
    content: @Composable () -> Unit,
) {
    // Escape, back and a press beside the panel take a step back where there is one, the way back in the title does,
    // and close it otherwise. The close button closes it from anywhere.
    // The layer keeps nothing clear of the system here: the overlay frames those edges itself, see below.
    ModalLayer(
        onDismissRequest      = back ?: onDismissRequest,
        dismissOnOutsidePress = true,
        defaultWidth          = false,
        scrim                 = DIALOG_SCRIM,
        enter                 = dialogEnter(),
        paneTitle             = title,
        returnFocus           = null,
        insets                = WindowInsets(0),
        ownBody               = true,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val size = overlaySize(maxWidth, maxHeight)
            val whole = size == null
            // Taking the whole window, the plane runs under the bars and the camera's cutout and only what it holds
            // keeps clear of the bars and the keyboard, as the shell does. Clear of the cutout as well, it left a
            // band of scrim the height of a phone on its side. A panel stands clear of all of it.
            val room = if (whole) Modifier.fillMaxSize() else Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            Box(room, contentAlignment = Alignment.Center) {
            NxSurface(
                kind     = if (whole) SurfaceKind.Page else SurfaceKind.Dialog,
                modifier = if (size == null) {
                    Modifier.fillMaxSize().layerBody()
                } else {
                    Modifier.fillMaxWidth(size.width).widthIn(max = OVERLAY_MAX_WIDTH).fillMaxHeight(size.height).layerBody()
                },
                shape    = if (whole) RectangleShape else NxShapes.sheet,
            ) {
                val held = if (whole) Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime)) else Modifier
                Column(Modifier.fillMaxSize().then(held)) {
                    Row(Modifier.fillMaxWidth().padding(start = if (back == null) 20.dp else 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (back != null) {
                            NxIconButton(NxIcon.ArrowBack, backDescription, back, iconSize = 20.dp)
                            Spacer(Modifier.width(4.dp))
                        }
                        NxText(
                            text       = title,
                            style      = NxType.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color      = NxInk.main,
                            maxLines   = 1,
                            overflow   = TextOverflow.Ellipsis,
                            modifier   = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        NxIconButton(NxIcon.Close, closeDescription, onDismissRequest, iconSize = 20.dp)
                    }
                    NxDivider()
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        CompositionLocalProvider(LocalInOverlay provides true) { content() }
                    }
                }
            }
            }
        }
    }
}

/**
 * Whether what is drawn stands in an [NxOverlay], which already frames it with a plane, a title and a way out: a page
 * that frames itself where it stands in the window leaves its frame out here, or it would stand in two.
 */
val LocalInOverlay: ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { false }

/** The share of the window an overlay takes, across and down. */
internal data class OverlaySize(val width: Float, val height: Float)

/**
 * The share of a window [width] wide and [height] high an overlay takes, or null where it takes the whole window. The
 * steps are the window's widths a person meets: a phone, a tablet or a narrow window, a laptop's screen, and a large
 * one. A window too low for a panel with room in it, a phone on its side, takes the whole window whatever its width.
 */
internal fun overlaySize(width: Dp, height: Dp): OverlaySize? = when {
    width < WHOLE_BELOW || height < WHOLE_BELOW -> null
    width < TABLET_BELOW -> OverlaySize(0.9f, 0.9f)
    width < LAPTOP_BELOW -> OverlaySize(0.75f, 0.85f)
    else -> OverlaySize(0.6f, 0.8f)
}

private val WHOLE_BELOW = 600.dp
private val TABLET_BELOW = 1200.dp
private val LAPTOP_BELOW = 1800.dp

/** The widest an overlay grows, so its lines stay readable on the widest screen. */
private val OVERLAY_MAX_WIDTH = 1600.dp
