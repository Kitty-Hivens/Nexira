package dev.hivens.pack.page

import dev.hivens.activity.api.Selection

/**
 * What a pack's page needs of the window it is drawn in and cannot reach through a key: the place the content tab says
 * what it has selected, which the window's activity surface shows. Whoever draws the page hands it one.
 */
interface PackPageHost {
    /** Says [selection] is what the content tab has selected, or that nothing is where it is null. */
    fun select(selection: Selection?)

    /** Takes [owner] back where it is still the selection said, so a tab on its way out does not wipe the next one's. */
    fun clearSelection(owner: Selection?)
}
