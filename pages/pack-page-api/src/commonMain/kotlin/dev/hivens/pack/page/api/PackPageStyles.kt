package dev.hivens.pack.page.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.widget.model.WidgetKind

/**
 * A style of a pack's page a module brings: the header, the names of the sections and what they stand on. The page draws
 * the widget [kind] over itself whole, and what the page is made of is the page's own. [label] is a key into the
 * module's strings.
 */
class PackPageStyleContribution(
    override val id: String,
    override val label: String,
    val kind: WidgetKind,
) : ModuleContribution

/** A style on offer. [label] is a key into the strings of [module]. */
data class PackPageStyle(val id: String, val label: String, val module: String, val kind: WidgetKind)

/** The styles brought in, in the order their modules are, and the id of the one the person chose. */
data class PackPageStyles(val offered: List<PackPageStyle>, val chosen: String) {
    /** The style the page is drawn in: the chosen one, or the first where the module that brought it is gone. */
    val drawn: PackPageStyle? get() = offered.firstOrNull { it.id == chosen } ?: offered.firstOrNull()
}

/** The pack page's keys at app level. */
object PackPageKeys {
    const val STYLES_ID: String = "pack.page.styles"
    const val CHOOSE_STYLE_ID: String = "pack.page.styles.choose"

    val Styles: SourceKey<PackPageStyles> = SourceKey(STYLES_ID)

    /** Draws every pack's page in the style of this id, now and after a restart. */
    val ChooseStyle: CommandKey<String> = CommandKey(CHOOSE_STYLE_ID)
}
