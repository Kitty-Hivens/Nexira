package dev.hivens.background.api

import dev.hivens.filepicker.api.PickedFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Where a wallpaper the person picked is taken in, the way the platform keeps one: copied into the launcher's own
 * storage where the platform hands over no lasting path, and made smaller once where the platform does that. The
 * wallpaper's owner does it rather than the widget that asked, on the app's scope, so leaving the screen halfway
 * drops nothing. A widget reads it through `BackgroundKeys.Wallpaper`.
 */
interface WallpaperIntake {
    /** Whether a picked file is being made ready now, which outlives the screen that picked it. */
    val busy: StateFlow<Boolean>

    /** Takes [picked] in as the wallpaper and switches the wallpaper on, or takes the wallpaper away on null. Returns at once. */
    fun take(picked: PickedFile?)

    /** Stops making a picked file ready, the wallpaper staying as it was. Nothing where nothing is under way. */
    fun cancel()
}

/** An intake that takes nothing in: what a gallery and an editor draw the picker on. */
object IdleWallpaperIntake : WallpaperIntake {
    override val busy: StateFlow<Boolean> = MutableStateFlow(false)
    override fun take(picked: PickedFile?) = Unit
    override fun cancel() = Unit
}
