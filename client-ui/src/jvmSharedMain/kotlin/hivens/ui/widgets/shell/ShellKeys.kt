package hivens.ui.widgets.shell

import hivens.widget.model.CommandKey
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey

/** What the shell's regions answer while they are drawn, for whatever in the composition fires or reads it. */
object ShellKeys {
    /** Folds the right rail away, or opens it, or where it lies over the content shows and hides it. */
    val ToggleRightRail = CommandKey<Unit>("appshell.rail.right.toggle", ScopeLevel.Composition)

    /** Where the content pane between the rails stands, published by the centre region while it is drawn. */
    val ContentPane = SourceKey<ContentPane>("appshell.content.pane", ScopeLevel.Composition)
}
