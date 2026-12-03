package dev.hivens.widget.api

import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.SourceKey

/**
 * What every host does for any widget with the system it runs on, at the app level. A host that cannot do one does not
 * answer it, so a widget that needs it is kept off rather than drawn with a button that does nothing. Each is fire and
 * forget: a resource that does not open has nowhere better to say so than the system not opening it.
 */
object SystemKeys {
    /** Opens an http(s) link in the person's browser. Any other address is refused, since a link may come from anywhere. */
    val OpenUrl = CommandKey<String>("system.open.url")

    /** Opens a folder in the system's file manager, made first where it is missing. */
    val OpenFolder = CommandKey<String>("system.open.folder")

    /** Opens a file with what the system opens its kind with. */
    val OpenFile = CommandKey<String>("system.open.file")

    /** Puts text on the system's clipboard. */
    val CopyText = CommandKey<String>("system.copy.text")

    /**
     * The graphics backend the interface is drawn through as the host found it, `unknown` until it has, for a report or
     * a readout of why everything went slow: a driver that refuses the device drops the interface onto the processor.
     */
    val RenderBackend = SourceKey<String>("system.render.backend")
}
