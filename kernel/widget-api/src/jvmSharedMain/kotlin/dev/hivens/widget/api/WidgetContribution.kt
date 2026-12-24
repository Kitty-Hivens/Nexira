package dev.hivens.widget.api

import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.widget.model.WidgetKind

/**
 * The widgets a module brings, as one of the things a module contributes.
 *
 * A widget is what this kernel is for, and nothing else in the launcher knows what one is: the module
 * contract says a module carries contributions of kinds, and this is the kind the kernel takes. A module
 * that brings no widgets carries none of these, and a launcher assembled without the widget kernel reads
 * them from nobody.
 *
 * Carried like any other contribution: a jar lists it as a service under this interface's name, which the
 * processor writes beside the registry it generates, and a module compiled into the application puts one in
 * its contributions, [widgetsOf] over the registry it holds.
 *
 * [id] and [label] are the same for every module's, because no two of a module's own are told apart and
 * nothing shows them to a person. A module carries one.
 */
interface WidgetContribution : ModuleContribution {
    /** The widgets, by kind. Read once when the module is brought in. */
    val widgets: WidgetRegistry

    override val id: String get() = ID

    override val label: String get() = ID

    companion object {
        /** What a module's widget contribution is known by, which is every module's. */
        const val ID: String = "widgets"
    }
}

/** [widgets] as the contribution a module carries them in. */
fun widgetsOf(widgets: WidgetRegistry): WidgetContribution = BroughtWidgets(widgets)

/**
 * Widgets a module compiled in makes out of what other modules bring: a module whose API takes something to draw, where
 * each such thing is to be placed like any widget. The host asks it of every jar as the jar loads, and the widgets are
 * then the jar's: they come and go with it and are named in its words, and in those of the module that made them where
 * the jar has none.
 */
interface DerivedWidgets : ModuleContribution {
    /** The widgets for what the module [moduleId] brings, empty where there is nothing to make one of. */
    fun widgetsOf(moduleId: String, brought: List<ModuleContribution>): WidgetRegistry
}

private class BroughtWidgets(override val widgets: WidgetRegistry) : WidgetContribution

/**
 * The widgets [this] brings, every widget contribution it carries in the order it carries them, as one
 * registry. Empty for a module that brings none.
 *
 * The kernel's reading of a module: the module contract knows nothing of widgets, and this is where
 * the kind the kernel takes is turned back into the registry the kernel resolves from.
 */
val CompiledModule.widgets: WidgetRegistry
    get() {
        val brought = contributions.filterIsInstance<WidgetContribution>()
        return when (brought.size) {
            0 -> NoWidgets
            1 -> brought.first().widgets
            else -> CompositeWidgetRegistry(brought.map { it.widgets })
        }
    }

/** The widgets of a module that brings none. */
internal object NoWidgets : WidgetRegistry {
    override fun all(): Map<WidgetKind, WidgetDescriptor> = emptyMap()

    override fun get(kind: WidgetKind): WidgetDescriptor? = null
}
