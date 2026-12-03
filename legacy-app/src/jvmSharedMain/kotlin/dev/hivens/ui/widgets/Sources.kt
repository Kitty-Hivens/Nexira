package dev.hivens.ui.widgets

import dev.hivens.ui.screens.PackScreens
import dev.hivens.ui.widgets.modules.WidgetModules
import dev.hivens.widget.model.SourceKey

/**
 * The host's own sources, for its own screens and surfaces alone: what they are made from, which no module could
 * name, so none of them leaves the host.
 *
 * Every key a module may read is in an API of its own: the system, the console, the running games, the network, the
 * news, the wallpaper, the notices and the activity (`dev.hivens.system.api`, `dev.hivens.console.api`, `dev.hivens.sessions.api`,
 * `dev.hivens.net.api`, `dev.hivens.news.api`, `dev.hivens.background.api`, `dev.hivens.notices.api`, `dev.hivens.activity.api`), which
 * the host answers and offers, and the modules' own, the packs, the accounts, the catalogue, the themes, the update.
 * A composition's history is the kernel's key, in `dev.hivens.widget.api.CompositionKeys`.
 */
internal object Sources {
    /** What the screens of packs are made from, for them alone. */
    val PackScreens = SourceKey<PackScreens>("packs.screens")

    /** The module list, for what draws and adjusts the screen effects the modules brought. */
    val ScreenEffects = SourceKey<WidgetModules>("modules.effects")
}
