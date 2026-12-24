package dev.hivens.system.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey

/**
 * What the system the launcher runs on does for any module, at the app level. One the system cannot do is not answered, so
 * a control that needs it is left out rather than drawn as a button that does nothing. Each is fire and forget: a resource
 * that does not open has nowhere better to say so than the system not opening it.
 */
object SystemKeys {
    /** Opens a web address in the person's browser. Any other is refused, see [isWebAddress]. */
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

/**
 * Whether [url] is http or https, which is all [SystemKeys.OpenUrl] opens. A link may come from text a third party wrote,
 * and the system acts on `file:`, `smb:` and every scheme an installed application has registered for, while the person sees
 * the label and not the address.
 */
fun isWebAddress(url: String): Boolean {
    val scheme = url.substringBefore(':', missingDelimiterValue = "").lowercase()
    return (scheme == "http" || scheme == "https") && url.none { it.isWhitespace() || it.isISOControl() }
}
