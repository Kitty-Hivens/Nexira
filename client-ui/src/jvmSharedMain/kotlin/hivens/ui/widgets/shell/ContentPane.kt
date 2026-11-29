package hivens.ui.widgets.shell

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * Where the shell's content pane actually landed, in window pixels, as the centre region publishes it
 * ([ShellKeys.ContentPane]). Whatever draws over the composition and must keep off the rails reads it, the editor's
 * panels say.
 *
 * Measured rather than derived, because the answer is not in the props. A rail animates its width open and shut,
 * folds itself away below a window it cannot lay out in, and sits inside an inset of its own, so reproducing where it
 * ends up would be a second copy of the shell's layout rules kept in step by hand. The editor did once hold two
 * constants for the rails, and a rail folded away, widened or narrowed left its panels a rail off.
 *
 * One holder for as long as the region is drawn, with the rectangle on it, so a reader recomposes when the pane moves
 * and the region does not. Null means "not reported yet", which is the first frame, and a region that has left.
 */
@Stable
class ContentPane {
    /** The centre region's rectangle. */
    var bounds: Rect? by mutableStateOf(null)
}

/**
 * Marks this node as the content pane in [pane].
 *
 * Named rather than written inline at the one call site, because it is one link of a three-link chain, report, publish,
 * read, whose failure mode is silence: with nothing reported the insets are zero, which is also what a first frame
 * looks like, so a broken link leaves the overlays full-screen and says nothing. A name is something a test can hold
 * and a reader can grep for.
 */
fun Modifier.reportsContentPane(pane: ContentPane): Modifier =
    onGloballyPositioned { pane.bounds = it.boundsInWindow() }
