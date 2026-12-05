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
     * How the interface is drawn, as the HOST found it, `unknown` until it has: the windowing system it talks to and
     * the graphics backend it draws through, for a report or a readout of why everything went slow, since a driver
     * that refuses the device drops the interface onto the processor.
     *
     * Both halves come from here because only the host knows either. A reader that worked the windowing system out
     * for itself from the environment was wrong the day the launcher stopped going through the compatibility layer:
     * the variable that named it is set on any session that merely HAS one, so the page went on reporting it long
     * after the launcher had left.
     */
    val RenderBackend = SourceKey<String>("system.render.backend")
}
