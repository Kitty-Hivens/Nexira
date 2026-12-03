package dev.hivens.editor

import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.widget.model.Document
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The kernel's document as a host keeps it, held in memory: the standard one, [standardOf], until the person takes it
 * as their own, and theirs from then on, until they give it up. What the editor is tested against, the way the
 * launcher's store behaves without its file.
 */
class DocumentStore(private val standardOf: () -> Document) : InterfaceDocument {
    private val state = MutableStateFlow(standardOf())
    private val ownState = MutableStateFlow(false)

    override val document: StateFlow<Document> = state.asStateFlow()
    override val own: StateFlow<Boolean> = ownState.asStateFlow()
    override val writable: Boolean get() = true
    override val standard: Document get() = standardOf()

    @Synchronized
    override fun takeOwn(): Boolean {
        ownState.value = true
        return true
    }

    @Synchronized
    override fun update(transform: (Document) -> Document): Boolean {
        if (!ownState.value) return false
        state.value = transform(state.value)
        return true
    }

    @Synchronized
    override fun dropOwn(): Boolean {
        ownState.value = false
        state.value = standardOf()
        return true
    }
}
