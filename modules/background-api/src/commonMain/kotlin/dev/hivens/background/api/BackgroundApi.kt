package dev.hivens.background.api

import dev.hivens.module.ApiVersion

/**
 * The background API: what another module compiles against to read and change the wallpaper ([BackgroundKeys]).
 */
object BackgroundApi {
    /** What a manifest names this API by. */
    const val ID: String = "nexira.background"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.backgroundApi` Gradle property, which a test holds equal to this.
     *
     * 1.1: [BackgroundSettings.source], the background source chosen, and in the JVM source set `BackgroundSource`, the
     * kind of contribution that brings one, with `BackgroundKeys.Sources`, every source brought in.
     *
     * 1.2: in the JVM source set, `BackgroundSource.DrawOver`, what a source draws in front of the interface, and
     * `BackgroundFrame.ledges` with `Ledge`, `LedgeBoard` and `Modifier.ledge`, the tops of what stands in front.
     *
     * 1.3: in the JVM source set, `BackgroundKeys.Ledges`, a composition's board of ledges.
     *
     * 1.4: in the JVM source set, `hasUsableImage`, whether the person's own picture can be drawn.
     *
     * 2.0: the API moved into the package dev.hivens, beside the domain the project has.
     *
     * 3.0: in the JVM source set, `WallpaperIntake.take` takes a picked file of the file picker API, and
     * `BackgroundKeys.Update` takes a `SettingsChange`, as every other settings command does.
     *
     * 3.1: in the JVM source set, `WallpaperMedia` and `WallpaperSway`, kinds of contribution, `BackgroundKeys.Behind`, and
     * `BackgroundKeys.Trouble`, why the wallpaper is not drawn.
     */
    val VERSION: ApiVersion = ApiVersion(3, 1)
}
