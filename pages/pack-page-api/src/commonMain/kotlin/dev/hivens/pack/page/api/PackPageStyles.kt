package dev.hivens.pack.page.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind

/**
 * A style of a pack's page a module brings: the header, the names of the sections and what they stand on. The page draws
 * the widget [kind] over itself whole, and that widget reads [PackPageKeys.Page] and places [PackPageWidgets]. [label] is
 * a key into the module's strings. Of two with one [id] the first brought in is taken.
 *
 * An interface, so that a jar brings one of its own class as a service. A module compiled in has [packPageStyle].
 */
interface PackPageStyleContribution : ModuleContribution {
    val kind: WidgetKind
}

fun packPageStyle(id: String, label: String, kind: WidgetKind): PackPageStyleContribution = object : PackPageStyleContribution {
    override val id = id
    override val label = label
    override val kind = kind
}

/** A style on offer. [label] is a key into the strings of [module]. */
data class PackPageStyle(val id: String, val label: String, val module: String, val kind: WidgetKind)

/** The styles brought in, in the order their modules are, and the id of the one the person chose. */
data class PackPageStyles(val offered: List<PackPageStyle>, val chosen: String) {
    /** The style the page is drawn in: the chosen one, or the first where the module that brought it is gone. */
    val drawn: PackPageStyle? get() = offered.firstOrNull { it.id == chosen } ?: offered.firstOrNull()
}

/** A section of a pack's page. [label] is a key into the strings of [module], and [icon] a Material Symbols name. */
data class PackPageSection(val id: String, val label: String, val module: String, val icon: String)

/** A pack's page as it stands. What is known of the pack itself is the packs API's, by [pack]. */
data class PackPageView(
    /** The pack's id. */
    val pack: String,
    /** The sections there are, in their order. The worlds are absent where no module draws them. */
    val sections: List<PackPageSection>,
    /** The id of the one on screen. */
    val shown: String,
    /** Whether [PackPageWidgets.Note] has something to say, and so takes room. */
    val noted: Boolean,
)

/** The pack page's keys: the styles at app level, the page itself at the level of the page. */
object PackPageKeys {
    const val STYLES_ID: String = "pack.page.styles"
    const val CHOOSE_STYLE_ID: String = "pack.page.styles.choose"
    const val PAGE_ID: String = "pack.page.view"
    const val SHOW_SECTION_ID: String = "pack.page.section.show"
    const val OPEN_SETTINGS_ID: String = "pack.page.settings.open"

    val Styles: SourceKey<PackPageStyles> = SourceKey(STYLES_ID)

    /** Draws every pack's page in the style of this id, now and after a restart. */
    val ChooseStyle: CommandKey<String> = CommandKey(CHOOSE_STYLE_ID)

    /** The page this is drawn on. */
    val Page: SourceKey<PackPageView> = SourceKey(PAGE_ID, ScopeLevel.Page)

    /** Shows the section of this id. */
    val ShowSection: CommandKey<String> = CommandKey(SHOW_SECTION_ID, ScopeLevel.Page)

    /** Opens the pack's settings over the page. */
    val OpenSettings: CommandKey<Unit> = CommandKey(OPEN_SETTINGS_ID, ScopeLevel.Page)
}

/** What a style places on the page, drawn by the page's own module. Each reads the page it is on and takes no props. */
object PackPageWidgets {
    /** The section on screen. It draws no plane, so it stands on the style's, and fills the room it is given. */
    val Section: WidgetKind = WidgetKind("pack.page.section")

    /** The pack's note, how it came to be, until the person closes it. Nothing where [PackPageView.noted] is false. */
    val Note: WidgetKind = WidgetKind("pack.page.note")

    /** The instance of [kind] on a page, which holds one of each. */
    fun instance(kind: WidgetKind): WidgetInstance = WidgetInstance(kind, kind.value)
}
