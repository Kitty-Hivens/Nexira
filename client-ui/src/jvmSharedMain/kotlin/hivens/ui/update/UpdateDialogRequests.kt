package hivens.ui.update

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Asks for the launcher update's dialog from anywhere: a line on the home screen, the About page's panel, a
 * notification. The update's resident draws the one dialog and listens here, so there is one dialog and one way to act
 * on the update, whoever asked.
 */
class UpdateDialogRequests {
    private val requested = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Each ask for the dialog. */
    val requests: SharedFlow<Unit> = requested

    fun request() {
        val _ = requested.tryEmit(Unit)
    }
}
