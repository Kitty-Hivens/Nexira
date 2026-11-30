package hivens.ui.widgets

import hivens.ui.utils.ConsoleSettings
import hivens.core.activity.ActivityAction
import hivens.core.activity.Activity
import hivens.ui.notifications.PersistedNotification
import hivens.ui.background.BackgroundSettings
import hivens.widget.model.CommandKey

/**
 * Catalog of commands widgets fire via `rememberCommand(...)` / `rememberAction(...)`
 * -- the write counterpart of [Sources]. Lives in client-ui for the same reason:
 * the backing services are named here, while the WidgetCommandRegistry keys on the
 * string id alone.
 *
 * Every key listed is registered, made by a factory or declared on every host, except
 * the ones that say which host answers them, such as [CheckUpdate]. A key nothing
 * answers is missing where it is read, which keeps a widget that needs it off the
 * surface, and fired anyway it does nothing. A key need not have a consumer in the
 * launcher's own widgets: these are what any widget, a module's among them, can
 * fire, so a key is listed for what the launcher can do, not for who uses it today.
 *
 * A command below the app level is fired through `rememberScopedCommand(...)`. Most
 * are made by each level of their kind from the registry's factory, so they are there
 * wherever such a level is, whoever draws it. The ones that move a composition's history
 * are the kernel's, in `hivens.widget.api.CompositionKeys`.
 *
 * The pack commands are the packs module's, in `hivens.packs.api.PackKeys`, the
 * sign-in and sign-out commands the accounts module's, in `hivens.accounts.api.AccountKeys`,
 * and choosing a theme and what decides dark and light the themes module's, in
 * `hivens.themes.api.ThemesKeys`.
 */
object Commands {
    val ClearNotifications = CommandKey<Unit>("notifications.clear")

    /** Does what an entry of the activity feed offers: cancels it, retries it, dismisses it. */
    val PerformActivity = CommandKey<ActivityRequest>("activity.perform")

    /** Makes this how the console draws, on every surface that shows it. */
    val UpdateConsoleSettings = CommandKey<ConsoleSettings>("console.settings.update")

    /** Opens the folder of the pack whose instance folder is named this, in the system's file manager. */
    val OpenPackFolder = CommandKey<String>("pack.folder.open")

    /** Shows what the newer build of the launcher brings, where [Sources.NewerLauncher] names one. */
    val ShowLauncherUpdate = CommandKey<Unit>("update.details")

    /** Takes the entries named out of the notification history, the others staying as they are. */
    val DismissNotifications = CommandKey<Set<PersistedNotification>>("notifications.dismiss")

    /**
     * Checks for a newer build of the launcher. Answered only by a host that can
     * replace the launcher itself, the desktop. Absent on a phone, whose launcher is
     * updated through its package, so a widget that needs it is kept off the surface
     * there rather than drawn with a button that does nothing.
     */
    val CheckUpdate = CommandKey<Unit>("update.check")

    /** Shows or hides the developer overlay. Answered only on a build that has one. */
    val ToggleDebugOverlay = CommandKey<Unit>("debug.overlay.toggle")
    // Sets the "do not disturb" popup mute; paired with [Sources.DoNotDisturb].
    val SetDoNotDisturb = CommandKey<Boolean>("notifications.dnd.set")

    /** Changes the wallpaper settings by one change applied to what they are when it lands. */
    val UpdateBackground = CommandKey<BackgroundSettings.() -> BackgroundSettings>("background.update")

    /** Puts the console on screen or takes it off. Paired with [Sources.ConsoleVisible]. */
    val SetConsoleVisible = CommandKey<Boolean>("console.visible.set")
}

/** What [Commands.PerformActivity] is asked: the [action] an [activity] offers. */
data class ActivityRequest(val activity: Activity, val action: ActivityAction)
