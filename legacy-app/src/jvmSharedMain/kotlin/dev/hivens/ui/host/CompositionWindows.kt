package dev.hivens.ui.host

import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.Frame
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("dev.hivens.ui.host.CompositionWindows")

/**
 * The compositions of the document shown in a window of their own, the windows of the launcher itself beside the main
 * one or those a composition owns: what the window keys answer and change. [document] is the document drawn as it is
 * when a window is asked for, and which compositions open in one is [opensApart], the same rule for every opener.
 * The launcher's own is one for the process, so a window stays open while the interface starts over.
 *
 * The host draws a window for each composition [open] names and takes it down when it leaves. Safe to call from any
 * thread.
 */
class CompositionWindows(private val document: () -> Document) {
    private val _open = MutableStateFlow<Set<CompositionName>>(emptySet())

    val open: StateFlow<Set<CompositionName>> = _open.asStateFlow()

    private val _raises = MutableSharedFlow<CompositionName>(extraBufferCapacity = RAISES)

    /** A composition already open that was asked for again, so its window comes to the front. */
    val raises: SharedFlow<CompositionName> = _raises

    /** Opens a window for [name], or raises the one it has. False for a composition that does not open apart. */
    fun show(name: CompositionName): Boolean {
        if (!opensApart(document(), name)) {
            log.warn("No window for '{}': the document has no such composition apart from the one it starts in", name.value)
            return false
        }
        var added = false
        _open.update { if (name in it) it else (it + name).also { added = true } }
        if (!added) {
            val _ = _raises.tryEmit(name)
        }
        return true
    }

    fun close(name: CompositionName) {
        _open.update { it - name }
    }

    /**
     * Closes every window, after the interface crashed: a window stays open across the restart that follows, so one
     * that crashed it would open again by itself and crash every restart until the crash guard gave up on the
     * interface. Asked for again, it opens as before.
     */
    fun closeAfterCrash() {
        _open.value = emptySet()
    }

    private companion object {
        const val RAISES = 8
    }
}

/** Whether [name] is shown in a window of its own: [document] has it, and it is not the one the main window shows. */
fun opensApart(document: Document, name: CompositionName): Boolean = name in document.compositions && name != document.start

/** The config a window showing [name] is made with in [document], the plain one where the document has no such composition. */
fun frameOf(document: Document, name: CompositionName): Frame = document.compositions[name]?.frame ?: Frame()
