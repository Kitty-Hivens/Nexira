package dev.hivens.clipboard.api

import java.util.ServiceLoader

/**
 * The system clipboard, text only.
 *
 * Every call belongs on the platform's thread. The provider throws elsewhere.
 */
interface Clipboard {

    /** The clipboard text, or null where the clipboard holds no text. */
    fun text(): String?

    /** Replaces the clipboard content with [text]. */
    fun put(text: String)

    /**
     * True when the clipboard holds text. Cheaper than [text]: reading the text is a round trip to the application that
     * owns the clipboard.
     */
    fun hasText(): Boolean

    companion object {

        /** The provider on the class path, or null where the assembly brings none. Callers handle null. */
        val found: Clipboard? by lazy {
            ServiceLoader.load(Clipboard::class.java, Clipboard::class.java.classLoader).firstOrNull()
        }
    }
}
