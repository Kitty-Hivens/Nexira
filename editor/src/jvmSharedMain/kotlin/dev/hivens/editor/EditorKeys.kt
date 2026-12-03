package dev.hivens.editor

import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel

/** What the editor of a composition answers while it is drawn, for whatever in the composition fires it, an input widget say. */
object EditorKeys {
    /** Opens the editor, or closes it where it is open. */
    val Toggle = CommandKey<Unit>("editor.toggle", ScopeLevel.Composition)

    /** Takes back the last edit. Answered only while the editor is open. */
    val Undo = CommandKey<Unit>("editor.undo", ScopeLevel.Composition)

    /** Puts back what an undo took. Answered only while the editor is open. */
    val Redo = CommandKey<Unit>("editor.redo", ScopeLevel.Composition)
}
