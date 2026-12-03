package hivens.catalogue.pack.page

import androidx.compose.runtime.Composable

/**
 * What a catalogue pack's page needs of the window it is drawn in and cannot reach through a key: the player a video
 * opens in over the whole window, from a link in the pack's description or a shot of its gallery, which the window's
 * own player draws. Whoever draws the page hands it one.
 */
interface CataloguePackPageHost {
    /** The video [url] over the whole window, with sound and controls and [posterUrl] while it loads, until [onDismiss]. */
    @Composable
    fun FullscreenVideo(url: String, posterUrl: String?, onDismiss: () -> Unit)
}
