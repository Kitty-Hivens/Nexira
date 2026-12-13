package dev.hivens.ui.platform

import dev.hivens.opener.api.Opener
import java.io.File

/**
 * Opening a folder, a file or a page on the desktop, through whichever provider the assembly brought for the
 * opener contract.
 *
 * It used to go through `java.awt.Desktop`, which brought the whole of AWT with it, answered nothing at all where
 * AWT had no display, and needed a daemon thread of its own here because a stalled portal froze the interface.
 * Returning at once is the contract's rule now, so the thread lives with the provider and these are three lines.
 *
 * Silent where the assembly brought no provider, which is the same outcome the AWT road already had whenever the
 * system had no handler: nothing opens, and there is nothing useful to say about it.
 */
internal actual fun hostOpenFolder(path: String) {
    val dir = File(path)
    // Made first, so somebody who has never had a crash report still opens an empty folder rather than nothing.
    val _ = runCatching { dir.mkdirs() }
    Opener.found?.open(dir.toPath())
}

internal actual fun hostOpenFile(file: File) {
    Opener.found?.open(file.toPath())
}

internal actual fun hostOpenUrl(url: String) {
    Opener.found?.open(url)
}
