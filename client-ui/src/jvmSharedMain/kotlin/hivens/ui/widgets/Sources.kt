package hivens.ui.widgets

import hivens.ui.screens.ProfileScreens
import hivens.ui.screens.SettingsScreens
import hivens.ui.screens.PackScreens
import hivens.launcher.network.CertificateTrustGate
import hivens.ui.notifications.NotificationCenter
import hivens.ui.widgets.shell.NewsChannels
import hivens.ui.utils.GameConsoleService
import hivens.ui.utils.ConsoleSettings
import hivens.ui.activity.Selection
import hivens.ui.notifications.SessionRegistry
import hivens.core.activity.Activity
import hivens.ui.background.BackgroundSettings
import hivens.ui.background.WallpaperIntake
import hivens.ui.platform.HostActions
import hivens.ui.utils.PickedCopies
import hivens.ui.widgets.modules.WidgetModules
import hivens.ui.notifications.PersistedNotification
import hivens.ui.update.UpdateDialogRequests
import hivens.ui.widgets.about.SystemFacts
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey

/**
 * Catalog of reactive data sources widgets bind to via `rememberSource(...)`.
 * Lives in client-ui because only this module can name the source value types
 * (Activity is client-core, PersistedNotification is client-ui); the low-level
 * WidgetDataRegistry keys on the string id alone, so a rule-engine / editor
 * references a source without seeing these types.
 *
 * A key below the app level is read with `rememberScopedSource(...)`. Most are made
 * by each level of their kind from a factory the registry holds, out of the level's
 * services, so they exist wherever such a level does, whoever draws it. What only
 * a level's owner has, its window, is declared in the registry so the editor knows
 * where it lives, and the owner provides it. A composition's history is the kernel's
 * key, in `hivens.widget.api.CompositionKeys`.
 *
 * The packs and what is done to them are not here: they are the packs module's keys,
 * in `hivens.packs.api.PackKeys`, and exist only where the document names that module.
 * Nor are the session and the accounts, which are the accounts module's, in
 * `hivens.accounts.api.AccountKeys`, nor the catalogue and the project the rail
 * describes, which are the catalogue module's, in `hivens.catalogue.api.CatalogueKeys`,
 * nor the theme in use and what decides dark and light, which are the themes module's,
 * in `hivens.themes.api.ThemesKeys`.
 */
object Sources {
    /**
     * Everything the launcher is currently doing, as the activity registry has
     * it: installs, pack updates, per-file content updates.
     *
     * One feed rather than one per service, because a widget showing "what is
     * happening" has no business knowing which subsystem is behind it -- that is
     * the registry's whole reason to exist.
     */
    val Activity = SourceKey<List<Activity>>("activity")
    val Notifications = SourceKey<List<PersistedNotification>>("notifications.archive")

    /** Where the launcher update's dialog is asked for, which its resident draws. Asked through [Commands.ShowLauncherUpdate]. */
    val UpdateDialog = SourceKey<UpdateDialogRequests>("update.dialog")

    /** What the view shown has selected, which the activity surface shows while there is one. */
    val Selection = SourceKey<Selection?>("activity.selection")

    /** How the console draws what the game prints, one choice for every surface that shows it. */
    val ConsoleSettings = SourceKey<ConsoleSettings>("console.settings")

    /** The game's console: what the game running prints, and the sessions it captured. Answered where a game runs. */
    val GameConsole = SourceKey<GameConsoleService>("console.game")

    /** The news channels the launcher can show, the right rail's among them. */
    val News = SourceKey<NewsChannels>("news.channels")

    /** The notices the launcher posts and their stack, which the notices' resident draws. */
    val Notices = SourceKey<NotificationCenter>("notifications.center")

    /** The certificate question about the launcher's own server, which its resident asks. */
    val CertificateTrust = SourceKey<CertificateTrustGate>("net.certificate.trust")

    /** What the screens of packs are made from, for them alone. */
    internal val PackScreens = SourceKey<PackScreens>("packs.screens")

    /** What the settings screens are made from, for them alone. */
    internal val SettingsScreens = SourceKey<SettingsScreens>("settings.screens")

    /** What the profile and the wardrobe are made from, for them alone. */
    internal val ProfileScreens = SourceKey<ProfileScreens>("profile.screens")

    /** The games running now, by the pack's instance id, each with its uptime and what stops it or shows its console. */
    val Sessions = SourceKey<Map<String, SessionRegistry.ActiveSession>>("sessions.active")
    // "Do not disturb" live state -- the notification-history widget reflects it
    // on its mute toggle; NotificationStack reads the same flow to gate popups.
    val DoNotDisturb = SourceKey<Boolean>("notifications.dnd")

    /** Whether the user let the launcher reach its own server past a certificate it does not trust. */
    val SslBypass = SourceKey<Boolean>("ssl.bypass")

    /** The wallpaper and what is done to it. Changed through [Commands.UpdateBackground]. */
    val Background = SourceKey<BackgroundSettings>("background.settings")

    /** Where a picked wallpaper is taken in, the way the platform keeps one, and whether one is being made ready. */
    val Wallpaper = SourceKey<WallpaperIntake>("background.wallpaper")

    /** What the host the launcher runs on can do for it, asked before it is offered. Nothing where the host offers nothing. */
    val HostActions = SourceKey<HostActions>("host.actions")

    /** Where the tracks a player picked with no path of their own are copied, for as long as its queue holds them. */
    internal val PickedAudio = SourceKey<PickedCopies>("players.picked.copies")

    /** The module list, for what draws and adjusts the screen effects the modules brought. */
    internal val ScreenEffects = SourceKey<WidgetModules>("modules.effects")

    /** The machine's memory and processor, read once a run. */
    val SystemInfo = SourceKey<SystemFacts>("system.info")

    /** Whether the console is asked to be on screen. Changed through [Commands.SetConsoleVisible]. */
    val ConsoleVisible = SourceKey<Boolean>("console.visible")
}
