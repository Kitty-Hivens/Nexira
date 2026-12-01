package hivens.ui.widgets

import hivens.ui.screens.PackScreens
import hivens.ui.screens.ProfileScreens
import hivens.ui.screens.SettingsScreens
import hivens.ui.utils.GameConsoleService
import hivens.ui.utils.PickedCopies
import hivens.ui.widgets.modules.WidgetModules
import hivens.widget.model.SourceKey

/**
 * The host's own sources, for its own screens and surfaces alone: what they are made from, which no module could
 * name, so none of them leaves the host.
 *
 * Every key a module may read is in an API of its own: the system, the console, the running games, the network, the
 * news, the wallpaper, the notices and the activity (`hivens.system.api`, `hivens.console.api`, `hivens.sessions.api`,
 * `hivens.net.api`, `hivens.news.api`, `hivens.background.api`, `hivens.notices.api`, `hivens.activity.api`), which
 * the host answers and offers, and the modules' own, the packs, the accounts, the catalogue, the themes, the update.
 * A composition's history is the kernel's key, in `hivens.widget.api.CompositionKeys`.
 */
internal object Sources {
    /** The game's console: what the game running prints, and the sessions it captured, for the launcher's own console surfaces. */
    val GameConsole = SourceKey<GameConsoleService>("console.game")

    /** What the screens of packs are made from, for them alone. */
    val PackScreens = SourceKey<PackScreens>("packs.screens")

    /** What the settings screens are made from, for them alone. */
    val SettingsScreens = SourceKey<SettingsScreens>("settings.screens")

    /** What the profile and the wardrobe are made from, for them alone. */
    val ProfileScreens = SourceKey<ProfileScreens>("profile.screens")

    /** Where the tracks a player picked with no path of their own are copied, for as long as its queue holds them. */
    val PickedAudio = SourceKey<PickedCopies>("players.picked.copies")

    /** The module list, for what draws and adjusts the screen effects the modules brought. */
    val ScreenEffects = SourceKey<WidgetModules>("modules.effects")
}
