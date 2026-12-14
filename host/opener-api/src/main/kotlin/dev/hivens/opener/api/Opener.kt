package dev.hivens.opener.api

import java.nio.file.Path
import java.util.ServiceLoader

/**
 * Handing something to the system to open with whatever it opens such things with: a page in the person's browser,
 * a folder in their file manager, a file in whatever they read that kind of file in.
 *
 * An address and nothing else, because that is the one thing every system agrees about. A file and a folder are an
 * address too, which is why [open] takes a path by turning it into one rather than by growing a second way of
 * saying it.
 *
 * **Handed on, not opened.** Nothing here answers whether the person saw anything. Every system takes an address
 * and goes away with it, and the handler it picks can be missing, misconfigured or slow without telling anybody,
 * so a true answer here would be a lie on three systems out of three. A caller that needs the person to be sure
 * has to show them the address as well.
 *
 * **Returns at once.** The system's handler can take seconds to come back, which on a desktop is a frozen interface,
 * so a provider must not make its caller wait for one. That is this contract's rule and not a provider's choice.
 */
interface Opener {

    /** Hands [url] to the system and returns, leaving it to open whatever opens that kind of address. */
    fun open(url: String)

    /** The same for a file or a folder, which is an address of its own kind. */
    fun open(path: Path): Unit = open(path.toUri().toString())

    companion object {

        /**
         * What opens addresses in this build, found on the class path, or null where the assembly brought nothing
         * that does.
         *
         * The contract finds its own provider, the way the clipboard's and the window's do, so an application names
         * this contract and no provider of it. Null rather than a throw: an assembly without one simply opens
         * nothing, which every caller of this already allows for, since opening has never been something a caller
         * could be sure of.
         */
        val found: Opener? by lazy {
            ServiceLoader.load(Opener::class.java, Opener::class.java.classLoader).firstOrNull()
        }
    }
}
