package hivens.ui

import androidx.compose.runtime.Composable
import hivens.core.api.interfaces.IUpdateApplicator
import hivens.launcher.legacy.RetiredClientAdopter
import hivens.launcher.legacy.RetiredClientScanner
import hivens.launcher.legacy.RetiredDataSweeper
import hivens.media.VideoCacheService
import hivens.media.YtDlpService
import hivens.ui.audio.AudioOutput
import hivens.ui.audio.PlaybackRouter
import hivens.ui.audio.WallpaperSession
import hivens.ui.components.LauncherUpdateState
import hivens.ui.legacy.RetiredClientsGate
import hivens.ui.notifications.NotificationCenter
import hivens.ui.screens.ScreenRoot
import hivens.update.DesktopIntegration
import hivens.update.UpdateService
import hivens.widget.api.WidgetDataRegistry
import hivens.widget.api.flowSource
import hivens.widget.api.get
import hivens.widget.api.hostServices
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.file.Path
import kotlin.reflect.KClass

/**
 * What the desktop's media is made from: videos fetched by their address, the wallpaper's player and where its sound
 * goes, and where the wallpaper's pictures are cached. Read through [DesktopSources.Media].
 */
internal class MediaParts(resolve: (KClass<*>) -> Any) : ScreenRoot(resolve) {
    val videoCache: VideoCacheService by lazy { get<VideoCacheService>() }
    val ytDlp: YtDlpService by lazy { get<YtDlpService>() }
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

/** What the launcher's own update is made from: the check, the download and its applying, and the notice that offers it. */
internal class UpdateParts(resolve: (KClass<*>) -> Any) : ScreenRoot(resolve) {
    val updates: UpdateService by lazy { get<UpdateService>() }
    val desktop: DesktopIntegration by lazy { get<DesktopIntegration>() }
    val applicator: IUpdateApplicator by lazy { get<IUpdateApplicator>() }
    val notices: NotificationCenter by lazy { get<NotificationCenter>() }
    val state: LauncherUpdateState by lazy { get<LauncherUpdateState>() }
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
    val Updates = SourceKey<UpdateParts>("desktop.updates")
    val Retired = SourceKey<RetiredParts>("desktop.retired")
}

/** Registers the desktop's keys into [registry], each answered by the root of its kind the app level's services hold. */
internal fun registerDesktopSources(registry: WidgetDataRegistry) {
    registry.registerFactory(DesktopSources.Media) { app -> flowSource(MutableStateFlow(app.hostServices.get<MediaParts>())) }
    registry.registerFactory(DesktopSources.Updates) { app -> flowSource(MutableStateFlow(app.hostServices.get<UpdateParts>())) }
    registry.registerFactory(DesktopSources.Retired) { app -> flowSource(MutableStateFlow(app.hostServices.get<RetiredParts>())) }
}

/** The desktop's media root, which only the launcher's own composition answers. */
@Composable
internal fun mediaParts(): MediaParts =
    checkNotNull(rememberScopedSource(DesktopSources.Media).valueOrNull()) { "media is drawn where nothing answers ${DesktopSources.Media.id}" }

/** The launcher's update root, which only the launcher's own composition answers. */
@Composable
internal fun updateParts(): UpdateParts =
    checkNotNull(rememberScopedSource(DesktopSources.Updates).valueOrNull()) { "the update is drawn where nothing answers ${DesktopSources.Updates.id}" }

/** The retired clients' root, which only the launcher's own composition answers. */
@Composable
internal fun retiredParts(): RetiredParts =
    checkNotNull(rememberScopedSource(DesktopSources.Retired).valueOrNull()) { "the retired clients are drawn where nothing answers ${DesktopSources.Retired.id}" }
