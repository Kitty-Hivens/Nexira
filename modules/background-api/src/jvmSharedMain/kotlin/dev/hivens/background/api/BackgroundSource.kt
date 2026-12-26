package dev.hivens.background.api

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import dev.hivens.module.api.ModuleContribution

/**
 * A background a module brings: something drawn behind everything a window shows, a scene say, for the person to choose
 * in the background settings and on the first start. A kind of contribution the backgrounds module takes: a jar carries
 * one as a service under this interface's name and names the background API in its manifest.
 *
 * The person's own picture or video is not a source: the host draws it, and it wins over any source while it is on.
 */
interface BackgroundSource : ModuleContribution {
    /**
     * Draws the background filling [modifier]. It reads what it needs of [frame] where it draws, not in composition,
     * so the pointer moving does not compose it again. While [BackgroundFrame.still] it draws one frame and moves no
     * more, for a look that holds drift still and for a window nobody looks at.
     */
    @Composable
    fun Draw(frame: BackgroundFrame, modifier: Modifier)

    /**
     * Draws what the source shows in front of everything the window shows, filling [modifier]: what falls nearest the
     * eye, what has settled on the [BackgroundFrame.ledges]. Drawn by a host that lays the source over its interface as
     * well as under it, and taking no input. Nothing by default.
     */
    @Composable
    fun DrawOver(frame: BackgroundFrame, modifier: Modifier) = Unit
}

/** What a [BackgroundSource] is drawn with. */
class BackgroundFrame(
    /** Where the pointer is over the window, as shares of its size, the centre where there is no pointer. */
    val pointer: () -> Offset = { Offset(0.5f, 0.5f) },
    /** Whether to hold still: a look that holds drift still, a window minimised or out of focus, or a preview in a list. */
    val still: Boolean = false,
    /** Whether it is drawn small, as a choice among others, where a source may leave out what only a full window shows. */
    val preview: Boolean = false,
    /**
     * The upper edges of what stands in front of the background, in the window's pixels: what the interface marks with
     * [ledge], for a source that lets things settle on them. Read where it draws, as [pointer] is.
     */
    val ledges: () -> List<Ledge> = { emptyList() },
)
