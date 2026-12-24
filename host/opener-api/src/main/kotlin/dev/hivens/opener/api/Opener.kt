package dev.hivens.opener.api

import java.nio.file.Path
import java.util.ServiceLoader

/**
 * Hands an address to the system, which opens it with its default handler: a page in the browser, a folder in the file
 * manager, a file in its application.
 *
 * - No result: the system does not report whether the handler opened anything. A caller that needs certainty also
 *   shows the address to the user.
 * - Returns at once: a provider must not wait for the handler, which can take seconds.
 */
interface Opener {

    /** Hands [url] to the system. */
    fun open(url: String)

    /**
     * False where the system opens no file and no folder of this application's, as on a phone, whose other applications
     * cannot see them. A caller then offers neither.
     */
    val opensFiles: Boolean get() = true

    /** Hands a file or folder to the system, as a `file:` address. Only where [opensFiles]. */
    fun open(path: Path): Unit = open(path.toUri().toString())

    companion object {

        /** The provider on the class path, or null where the assembly brings none. Callers handle null. */
        val found: Opener? by lazy {
            ServiceLoader.load(Opener::class.java, Opener::class.java.classLoader).firstOrNull()
        }
    }
}
