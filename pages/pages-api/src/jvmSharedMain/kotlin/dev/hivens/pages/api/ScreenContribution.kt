package dev.hivens.pages.api

import dev.hivens.module.api.ModuleContribution
import dev.hivens.widget.model.WidgetKind

/**
 * A screen a module brings. The pages host shows it under [id] and draws it with the widget [kind] where its own
 * record holds nothing for it. [label] is a key into the module's words, what lists of screens call it, [icon] a
 * Material Symbols name or null, and [presentation] whether it is shown in place of the page or over it.
 */
class ScreenContribution(
    override val id: String,
    override val label: String,
    val kind: WidgetKind,
    val icon: String? = null,
    val presentation: ScreenPresentation = ScreenPresentation.Page,
) : ModuleContribution
