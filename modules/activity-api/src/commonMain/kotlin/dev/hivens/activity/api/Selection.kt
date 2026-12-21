package dev.hivens.activity.api

/** The kind of a bulk action, for the surface's label and colour. */
enum class SelectionActionKind { Enable, Disable, Delete }

/** One selected item. [icon] is anything the image loader accepts: an address or image bytes. */
data class SelectionItem(val key: String, val title: String, val icon: Any? = null)

/** A bulk action. [blockedReason] null means it can run, otherwise it is the text shown on hover. */
data class SelectionAction(
    val kind: SelectionActionKind,
    val blockedReason: String? = null,
    val run: () -> Unit,
)

/**
 * The selection in the current view. Unlike [Activity] it carries handlers: a selection is replaced whole on each
 * change, so lambda identity does not matter.
 */
data class Selection(
    val items: List<SelectionItem>,
    val actions: List<SelectionAction>,
    val clear: () -> Unit,
)
