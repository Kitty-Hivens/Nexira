package dev.hivens.widget.api

/**
 * The widgets' own state ([rememberWidgetState]) as a module that arranges the interface keeps it whole across what
 * it does to the document. The host offers it beside [InterfaceDocument], under the same API, to the same modules.
 *
 * The host lets go of the state of a widget the document no longer holds. A module that can bring one back, by an undo
 * or a saved arrangement, says which it can ([hold]), and the host keeps their state too.
 */
interface WidgetStates {
    /** Gives the widget named [to] the state the widget named [from] has now: a copy of it made under a new name. */
    fun copy(from: String, to: String)

    /**
     * Keeps the state of the widgets [held] names, asked each time the host lets go of what is gone, until the handle
     * is closed. [held] may read files or wait for the module's own work, and is asked off the event thread.
     */
    fun hold(held: suspend () -> Set<String>): AutoCloseable
}
