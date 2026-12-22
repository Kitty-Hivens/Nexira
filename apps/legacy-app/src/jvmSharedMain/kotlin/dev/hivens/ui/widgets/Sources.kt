package dev.hivens.ui.widgets

import dev.hivens.ui.screens.PackScreens
import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.scope.SourceKey

/**
 * The host's own sources, for its own screens and surfaces alone: what they are made from, which no module could
 * name, so none of them leaves the host.
 *
 * Every key a module may read is in an API of its own: the system, the console, the wallpaper and the notices
 * (`dev.hivens.system.api`, `dev.hivens.console.api`, `dev.hivens.background.api`, `dev.hivens.notices.api`), which the
 * host answers and offers, and the modules' own.
 * A composition's history is the kernel's key, in `dev.hivens.widget.api.CompositionKeys`.
 */
internal object Sources {
    /** What the screens of packs are made from, for them alone. */
    val PackScreens = SourceKey<PackScreens>("packs.screens")

    /** The module list, for what draws and adjusts the screen effects the modules brought. */
    val ScreenEffects = SourceKey<WidgetModules>("modules.effects")
}
