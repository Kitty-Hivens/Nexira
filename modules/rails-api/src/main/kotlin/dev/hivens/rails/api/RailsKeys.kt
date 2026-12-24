package dev.hivens.rails.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/** What is drawn behind or beside the active entry of a rail. */
enum class RailMark { Pill, Square, Circle, LeftBar, Dot, None }

/** How a rail marks its active entry. [accent] is a hex colour, empty for the theme's lead. */
data class RailSelection(
    val mark: RailMark = RailMark.Pill,
    val accent: String = "",
    /** The idle icons are outlines of the ones an active entry fills. */
    val outlineIcons: Boolean = true,
    /** The entries answer the pointer over them. */
    val hoverHighlight: Boolean = true,
)

/** The right rail: whether it is out, and whether the window is too narrow to hold it beside the content, so it lies [over] it. */
data class RightRail(val open: Boolean, val over: Boolean)

/** An entry that opens the page [page], by the id of whoever draws it. A null [page] takes the entry away. */
data class RailEntry(val id: String, val page: String?)

/** The rails' keys, at the composition's level. */
object RailsKeys {
    /** How the rail a widget stands in marks its active entry. Absent outside a rail. */
    val Selection: SourceKey<RailSelection> = SourceKey("rails.selection", ScopeLevel.Composition)

    /** Tells of an entry, see [rememberRailSection]. */
    val Entry: CommandKey<RailEntry> = CommandKey("rails.entry", ScopeLevel.Composition)

    /**
     * The page of the entry the person is in: the last page of the way they went that an entry opens. A project opened
     * from the catalogue is in the catalogue, and the same project opened from a pack at home is at home. Null where no
     * entry opens any of them.
     */
    val Section: SourceKey<String?> = SourceKey("rails.section", ScopeLevel.Composition)

    /**
     * Where the content between the rails stands, for what draws over the composition and keeps to it. Absent where nothing
     * says, and then the whole window is the content's.
     */
    val Content: SourceKey<ContentPane> = SourceKey("composition.content.pane", ScopeLevel.Composition)

    /** The right rail as it stands. Absent where the composition has none. */
    val Right: SourceKey<RightRail> = SourceKey("rails.right", ScopeLevel.Composition)

    /** Folds the right rail away, or opens it. */
    val ToggleRight: CommandKey<Unit> = CommandKey("appshell.rail.right.toggle", ScopeLevel.Composition)
}
