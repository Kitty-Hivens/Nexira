package dev.hivens.clipboard.api

import java.util.ServiceLoader
/**
 * What the person last copied, and putting something there for them to paste.
 *
 * Text alone, deliberately. Every system carries far more than text on a clipboard, pictures, files, rich markup, and
 * each of them spells those differently; a contract that tried to carry all of it would be a contract shaped by
 * whichever system was looked at first. The launcher copies and pastes text, and the day it copies a picture is the
 * day to say what a picture is here.
 *
 * Every call belongs on the platform's thread, like everything else the windowing system answers.
 */
interface Clipboard {

    /** What is on the clipboard, or null where there is nothing on it that is text. */
    fun text(): String?

    /** Puts [text] on the clipboard, in place of whatever was there. */
    fun put(text: String)

    /**
     * Whether there is text to be had, asked without fetching it.
     *
     * Worth its own question because fetching can be expensive: on a desktop the clipboard belongs to whichever
     * application put something there, so reading it is a round trip to that application, and a paste button that
     * only wants to know whether to look enabled should not make one.
     */
    fun hasText(): Boolean

    companion object {

        /**
         * What holds what the person copied in this build, found on the class path, or null where the assembly brought nothing that does.
         *
         * The contract finds its own provider, the way the platform's and the window's do, so an application names
         * this contract and no provider of it. Null rather than a throw, because this is not something an
         * application cannot run without: an assembly that leaves it out simply does without, which is what every
         * caller of this already has to handle.
         */
        val found: Clipboard? by lazy {
            ServiceLoader.load(Clipboard::class.java, Clipboard::class.java.classLoader).firstOrNull()
        }
    }
}
