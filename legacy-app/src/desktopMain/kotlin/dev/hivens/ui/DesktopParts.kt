package dev.hivens.ui

import androidx.compose.runtime.Composable
import dev.hivens.launcher.legacy.RetiredClientAdopter
import dev.hivens.launcher.legacy.RetiredClientScanner
import dev.hivens.launcher.legacy.RetiredDataSweeper
import dev.hivens.ui.audio.AudioOutput
import dev.hivens.ui.audio.PlaybackRouter
import dev.hivens.ui.audio.WallpaperSession
import dev.hivens.ui.legacy.RetiredClientsGate
import dev.hivens.ui.screens.ScreenRoot
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.flowSource
import dev.hivens.services.get
import dev.hivens.widget.api.hostServices
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.file.Path
import kotlin.reflect.KClass

/**
 * What the desktop's wallpaper is made from: its player and where its sound goes, and where its pictures are cached.
 * Read through [DesktopSources.Media]. Videos played anywhere else are the media module's.
 */
internal class MediaParts(resolve: (KClass<*>) -> Any) : ScreenRoot(resolve) {
    val wallpaper: WallpaperSession by lazy { get<WallpaperSession>() }
    val router: PlaybackRouter by lazy { get<PlaybackRouter>() }

    /**
     * Where the sound leaves, null where it cannot be had. Optional, and read as optional: what the named output buys
     * is a mixer row that says Nexira rather than an anonymous JVM, and losing that must never cost the sound itself.
     */
    val output: AudioOutput? by lazy { runCatching { get<AudioOutput>() }.getOrNull() }

    /** The app's scope: a native player is closed off the thread that draws, after the screen that held it went. */
    val appScope: CoroutineScope by lazy { get<CoroutineScope>() }

    /** The data directory, under which the wallpaper's display-height copies are cached. */
    val dataDir: Path by lazy { get<Path>() }
}

/** What the reminder about the retired server path's clients is made from: what it finds, adopts and sweeps. */
internal class RetiredParts(resolve: (KClass<*>) -> Any) : ScreenRoot(resolve) {
    val gate: RetiredClientsGate by lazy { get<RetiredClientsGate>() }
    val scanner: RetiredClientScanner by lazy { get<RetiredClientScanner>() }
    val adopter: RetiredClientAdopter by lazy { get<RetiredClientAdopter>() }
    val sweeper: RetiredDataSweeper by lazy { get<RetiredDataSweeper>() }

    /** The app's scope: a sweep outlives the reminder that started it. */
    val appScope: CoroutineScope by lazy { get<CoroutineScope>() }
}

/** The keys only the desktop answers, which its host registers beside the launcher's own. */
internal object DesktopSources {
    val Media = SourceKey<MediaParts>("desktop.media")
    val Retired = SourceKey<RetiredParts>("desktop.retired")
}

/** Registers the desktop's keys into [registry], each answered by the root of its kind the app level's services hold. */
internal fun registerDesktopSources(registry: WidgetDataRegistry) {
    registry.registerFactory(DesktopSources.Media) { app -> flowSource(MutableStateFlow(app.hostServices.get<MediaParts>())) }
    registry.registerFactory(DesktopSources.Retired) { app -> flowSource(MutableStateFlow(app.hostServices.get<RetiredParts>())) }
}

/** The desktop's media root, which only the launcher's own composition answers. */
@Composable
internal fun mediaParts(): MediaParts =
    checkNotNull(rememberScopedSource(DesktopSources.Media).valueOrNull()) { "media is drawn where nothing answers ${DesktopSources.Media.id}" }

/** The retired clients' root, which only the launcher's own composition answers. */
@Composable
internal fun retiredParts(): RetiredParts =
    checkNotNull(rememberScopedSource(DesktopSources.Retired).valueOrNull()) { "the retired clients are drawn where nothing answers ${DesktopSources.Retired.id}" }
