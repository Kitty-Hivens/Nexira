package dev.hivens.activity.api

/** The kind of a bulk action, for the surface's label and colour. */
enum class SelectionActionKind { Enable, Disable, Delete }

/** One selected item. [icon] is anything the image loader accepts: an address or image bytes. */
data class SelectionItem(val key: String, val title: String, val icon: Any? = null)

/** A bulk action a view offers. [blockedReason] null means it can run, otherwise it is the text shown on hover. */
data class SelectionAction(val kind: SelectionActionKind, val blockedReason: String? = null)

/**
 * What the view on screen has selected. The view publishes it at [ActivityKeys.Selection] and answers what is done to it
 * at [ActivityKeys.ActOnSelection], both for its window and for as long as it is shown.
 */
data class Selection(val items: List<SelectionItem>, val actions: List<SelectionAction>)

/** What a surface asks of the view whose selection it shows. */
sealed interface SelectionRequest {
    /** Runs the action of [kind] over what is selected. */
    data class Run(val kind: SelectionActionKind) : SelectionRequest

    /** Drops the selection. */
    data object Clear : SelectionRequest
}
