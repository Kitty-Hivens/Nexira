package dev.hivens.background.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsChange

/** The background's keys, at the app level. Here rather than beside the settings, since the intake is a JVM type. */
object BackgroundKeys {
    const val SETTINGS_ID: String = "background.settings"
    const val UPDATE_ID: String = "background.update"
    const val WALLPAPER_ID: String = "background.wallpaper"
    const val SOURCES_ID: String = "background.sources"
    const val LEDGES_ID: String = "background.ledges"
    const val BEHIND_ID: String = "background.behind"
    const val TROUBLE_ID: String = "background.trouble"

    /** The wallpaper and what is done to it. Changed through [Update]. */
    val Settings: SourceKey<BackgroundSettings> = SourceKey(SETTINGS_ID, ScopeLevel.App)

    /** Changes [Settings], by one change applied to what they are when it lands: `update { it.copy(blurRadius = 4f) }`. */
    val Update: CommandKey<SettingsChange<BackgroundSettings>> = CommandKey(UPDATE_ID, ScopeLevel.App)

    /** Where a picked wallpaper is taken in, the way the platform keeps one, and whether one is being made ready. */
    val Wallpaper: SourceKey<WallpaperIntake> = SourceKey(WALLPAPER_ID, ScopeLevel.App)

    /**
     * Every background source the modules brought in, the launcher's default first. Answered by the backgrounds module,
     * which takes [BackgroundSource] contributions, and missing where the build does not carry it.
     */
    val Sources: SourceKey<List<BackgroundSource>> = SourceKey(SOURCES_ID, ScopeLevel.App)

    /**
     * The ledges of what a composition draws in front of its background, one board per composition: what stands on it
     * marks its tops with [ledge], and whatever draws the background builds its [BackgroundFrame.ledges] from the board.
     * Answered by the backgrounds module.
     */
    val Ledges: SourceKey<LedgeBoard> = SourceKey(LEDGES_ID, ScopeLevel.Composition)

    /**
     * Whether a wallpaper or a source is drawn behind the composition, so what stands over it can be glass. Published by the
     * backdrop, false where none is drawn.
     */
    val Behind: SourceKey<Boolean> = SourceKey(BEHIND_ID, ScopeLevel.Composition)

    /**
     * Why the wallpaper that is on is not drawn behind the composition, or null while it is drawn or on its way. Published by
     * the backdrop, and missing where there is none.
     */
    val Trouble: SourceKey<WallpaperTrouble?> = SourceKey(TROUBLE_ID, ScopeLevel.Composition)
}
