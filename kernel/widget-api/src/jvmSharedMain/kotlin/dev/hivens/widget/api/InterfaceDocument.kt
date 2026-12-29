package dev.hivens.widget.api

import dev.hivens.module.ApiVersion
import dev.hivens.widget.model.Document
import kotlinx.coroutines.flow.StateFlow

/**
 * The document the host draws, as a module that arranges it reads and changes it: an editor, or a module that brings
 * an interface of its own and puts it in place say. The host offers it under [API] to the modules that declare they
 * depend on it, compiled in or a jar alike, and to no other, so a module that arranges nothing cannot rewrite the
 * interface.
 *
 * The standard document is the one the host ships, which every update replaces. The person keeps a document of their
 * own once they take it ([takeOwn]), and from then on an update no longer replaces it. A document the host does not
 * write, one a newer build saved say, stays as it is for the whole session ([writable]).
 */
interface InterfaceDocument {
    /** The document drawn now. */
    val document: StateFlow<Document>

    /** Whether the person keeps a document of their own. */
    val own: StateFlow<Boolean>

    /** False for a document the host leaves as it was, which nothing here writes over for the whole session. */
    val writable: Boolean

    /** The document the host ships, which it draws where the person has none of their own. */
    val standard: Document

    /** Whether the document drawn is [standard] as it stands, the person's own included. */
    val matchesStandard: Boolean get() = document.value == standard

    /**
     * Makes the document the person's own, a copy of the standard one, unless it is already. False where the document
     * is not one the host writes.
     */
    fun takeOwn(): Boolean

    /**
     * Changes the person's own document by [transform], read and written in one step, and saves it. False, with
     * nothing changed, where the document is not their own yet ([takeOwn] first) or not one the host writes.
     */
    fun update(transform: (Document) -> Document): Boolean

    /**
     * Gives up the person's own document: the standard one is drawn again, and each update replaces it again. False
     * where the document is not one the host writes.
     */
    fun dropOwn(): Boolean

    companion object {
        /** The API a module depends on to be handed the document. */
        const val API: String = "kernel.document"

        /**
         * The version of [API] this kernel offers.
         *
         * 2.0: a [Document] carries no list of modules, which the build decides alone.
         */
        val VERSION: ApiVersion = ApiVersion(2, 0)
    }
}
