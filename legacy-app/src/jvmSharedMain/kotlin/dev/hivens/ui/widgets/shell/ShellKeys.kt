package dev.hivens.ui.widgets.shell

import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel

/** What the shell's regions answer while they are drawn, for whatever in the composition fires or reads it. */
object ShellKeys {
    /** Folds the right rail away, or opens it, or where it lies over the content shows and hides it. */
    val ToggleRightRail = CommandKey<Unit>("appshell.rail.right.toggle", ScopeLevel.Composition)
}
