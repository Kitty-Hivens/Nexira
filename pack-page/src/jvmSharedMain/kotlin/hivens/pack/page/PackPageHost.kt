package hivens.pack.page

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import hivens.activity.api.Selection

/**
 * What a pack's page needs of the window it is drawn in and cannot reach through a key: the video a banner plays and
 * the one opened over the whole window, which the window's own player draws, and the place the content tab says what
 * it has selected, which the window's activity surface shows. Whoever draws the page hands it one.
 */
interface PackPageHost {
    /** A looping, silent video behind the hero, with no controls. Draws nothing where the window plays no video. */
    @Composable
    fun BannerVideo(url: String, modifier: Modifier)

    /** The video [url] over the whole window, with sound and controls, until [onDismiss]. */
    @Composable
    fun FullscreenVideo(url: String, onDismiss: () -> Unit)

    /** Says [selection] is what the content tab has selected, or that nothing is where it is null. */
    fun select(selection: Selection?)

    /** Takes [owner] back where it is still the selection said, so a tab on its way out does not wipe the next one's. */
    fun clearSelection(owner: Selection?)
}
