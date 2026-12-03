package dev.hivens.activity.api

/** What a bulk action does, so the surface can label and tone it without knowing the view. */
enum class SelectionActionKind { Enable, Disable, Delete }

/**
 * One selected thing, as much of it as a surface needs to show. [icon] is
 * anything the image loader accepts -- an address, or the bytes an archive
 * carries inside itself, which is what most content actually has.
 */
data class SelectionItem(val key: String, val title: String, val icon: Any? = null)

/**
 * [blockedReason] null means the action can run. Set, it is the sentence the
 * surface shows on hover -- a control that is merely dead teaches nothing, and
 * the user is left guessing which of the things they picked is the problem.
 */
data class SelectionAction(
    val kind: SelectionActionKind,
    val blockedReason: String? = null,
    val run: () -> Unit,
)

/**
 * What the user has selected in the view they are looking at.
 *
 * Handlers ride along here, unlike on an [Activity], because
 * a selection is replaced wholesale on every change rather than re-reported as a
 * running job advances -- there is no throttle for a lambda's reference equality
 * to defeat.
 */
data class Selection(
    val items: List<SelectionItem>,
    val actions: List<SelectionAction>,
    val clear: () -> Unit,
)
