package dev.hivens.media.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.VideoShow
import dev.hivens.platform.api.WindowVisibility
import dev.hivens.playback.api.Playback
import dev.hivens.playback.api.PlaybackPhase
import dev.hivens.playback.api.PlaybackSource
import dev.hivens.playback.api.PlaybackState
import dev.hivens.playback.api.PlaybackWant
import dev.hivens.playback.api.Playhead
import dev.hivens.raster.api.Raster
import dev.hivens.raster.api.RasterSize
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import dev.hivens.services.NoServices
import dev.hivens.services.ScopeLevel
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.SystemKeys
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.FakeWindow
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.WindowLayers
import dev.hivens.ui.theme.NxThemed
import dev.hivens.video.api.Video
import dev.hivens.video.api.VideoEngine
import dev.hivens.video.api.VideoKeys
import dev.hivens.video.api.VideoStills
import dev.hivens.video.fetch.api.VideoAbout
import dev.hivens.video.fetch.api.VideoFetch
import dev.hivens.video.fetch.api.VideoFetchKeys
import dev.hivens.video.fetch.api.VideoQuality
import dev.hivens.window.api.Window
import dev.hivens.window.api.WindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.file.Paths

/** What the picture of a pretended video is: the grounds the controls have to be read on. */
internal enum class Ground(val draw: DrawScope.() -> Unit) {
    White({ drawRect(Color.White) }),
    Black({ drawRect(Color.Black) }),
    Busy({
        val step = size.width / 40
        for (y in 0..(size.height / step).toInt()) for (x in 0..40) {
            drawRect(Color.hsv(((x * 37 + y * 61) % 360).toFloat(), 0.8f, if ((x + y) % 2 == 0) 1f else 0.35f), Offset(x * step, y * step), Size(step, step))
        }
    }),
}

/** A playback that does as it is told at once and writes down what it was told. */
internal class ToldPlayback(source: PlaybackSource, val want: PlaybackWant, durationMs: Long) : Playback {
    override val state = MutableStateFlow(
        PlaybackState(source, if (want.paused) PlaybackPhase.Paused else PlaybackPhase.Playing, Playhead(want.startMs, rate = want.rate), durationMs),
    )
    val told = ArrayList<String>()
    var volume = want.volume
        private set

    override fun play() = tell("play") { it.copy(phase = PlaybackPhase.Playing) }
    override fun pause() = tell("pause") { it.copy(phase = PlaybackPhase.Paused) }
    override fun seek(positionMs: Long) = tell("seek $positionMs") { it.copy(playhead = it.playhead.copy(positionMs = positionMs, jump = it.playhead.jump + 1)) }
    override fun setLoop(loop: Boolean) = tell("loop $loop") { it }
    override fun setRate(rate: Float) = tell("rate $rate") { it.copy(playhead = it.playhead.copy(rate = rate)) }
    override fun load(source: PlaybackSource) = tell("load") { it.copy(source = source) }
    override fun setVolume(volume: Float) {
        this.volume = volume
    }

    override fun close() = tell("close") { it }

    fun end() {
        state.value = state.value.copy(phase = PlaybackPhase.Ended)
    }

    private fun tell(what: String, change: (PlaybackState) -> PlaybackState) {
        told += what
        state.value = change(state.value)
    }
}

internal class PretendedVideo(source: PlaybackSource, want: PlaybackWant, private val ground: Ground, seen: RasterSize, durationMs: Long, override val quick: Boolean = false) : Video {
    private val shape = seen.width.toFloat() / seen.height
    override val playback = ToldPlayback(source, want, durationMs)
    override val size = MutableStateFlow<RasterSize?>(seen)
    override val hardware = true

    @Composable
    override fun Picture(modifier: Modifier, fill: Boolean) = Canvas(modifier) {
        val whole = if (size.width / size.height > shape) Size(size.height * shape, size.height) else Size(size.width, size.width / shape)
        inset((size.width - whole.width) / 2, (size.height - whole.height) / 2) { clipRect { ground.draw(this) } }
    }

    override suspend fun glance(edge: Int): Raster = Raster(4, 2, ByteArray(32) { if (it % 4 == 1) 40 else -1 })
    override fun close() = playback.close()
}

internal class PretendedEngine(private val ground: Ground = Ground.Black, private val shape: RasterSize = RasterSize(1920, 1080), private val durationMs: Long = 100_000L) : VideoEngine {
    val opened = ArrayList<PretendedVideo>()
    override fun open(source: PlaybackSource, want: PlaybackWant, sound: Boolean, quick: Boolean): Video = PretendedVideo(source, want, ground, shape, durationMs, quick).also { opened += it }
    override fun stills(source: PlaybackSource): VideoStills = object : VideoStills {
        override suspend fun at(positionMs: Long, edge: Int): Raster = Raster(16, 9, ByteArray(16 * 9 * 4) { if (it % 4 == 2) 40 else -1 })
        override fun close() = Unit
    }
}

/** A window that stands the way it is told to, [late] frames after it is told, as [frame] counts them. */
internal class ObedientWindow(override val state: MutableStateFlow<WindowState>, private val late: Int) : Window by FakeWindow(1, 1) {
    private var asked: WindowVisibility? = null
    private var left = 0

    override fun show(visibility: WindowVisibility) {
        asked = visibility
        left = late
        if (late == 0) obey()
    }

    fun frame() {
        if (asked != null && left-- <= 1) obey()
    }

    private fun obey() {
        asked?.let { state.value = state.value.copy(visibility = it) }
        asked = null
    }
}

/** The module's widgets in a window of their own, with a video that is there already. */
@OptIn(HostApi::class)
internal class Stand(width: Int, height: Int, val engine: PretendedEngine = PretendedEngine(), fetch: VideoFetch = VideoFetch.Ready(Paths.get("a.mp4")), private val abouts: Map<String, VideoAbout> = emptyMap(), late: Int = 0, apart: Boolean = false, content: @Composable () -> Unit) : AutoCloseable {
    val window = MutableStateFlow(WindowState(width, height))
    private val obedient = ObedientWindow(window, late)
    val shown = WindowVideo()
    val playlist = MutableStateFlow(emptyList<VideoShow>())
    val viewings = Viewings(engine)
    val fetches = MutableStateFlow(mapOf(URL to fetch))
    val opened = ArrayList<String>()
    val chosen = ArrayList<VideoQuality>()
    val copied = ArrayList<String>()
    val quick = MutableStateFlow(false)

    /** The addresses held now, once for each place that holds one. */
    val held = ArrayList<String>()
    private val sources = SourceRegistry().apply {
        register(ViewingsKey, flowSource(MutableStateFlow(viewings)))
        register(VideoFetchKeys.Fetches, flowSource(fetches))
        register(VideoFetchKeys.About, flowSource(MutableStateFlow(abouts)))
        register(VideoKeys.Quick, flowSource(quick))
        registerFactory(MediaKeys.Playlist) { flowSource(playlist) }
        registerFactory(MediaKeys.Shown) { flowSource(shown.shown) }
        registerFactory(Expanded) { flowSource(shown.expanded) }
        registerFactory(Asked) { flowSource(shown.asked) }
        registerFactory(HostSystemKeys.Window) { flowSource(MutableStateFlow<Window?>(obedient)) }
    }
    private val commands = CommandRegistry().apply {
        register(VideoFetchKeys.Fetch, command<String> { })
        register(VideoFetchKeys.Stop, command<String> { fetches.value = mapOf(it to VideoFetch.Stopped) })
        register(VideoFetchKeys.Hold, command<String> { held += it })
        register(VideoFetchKeys.Release, command<String> { held -= it })
        register(SystemKeys.OpenUrl, command<String> { opened += it })
        register(SystemKeys.CopyText, command<String> { copied += it })
        register(VideoFetchKeys.SetQuality, command<VideoQuality> { chosen += it })
        register(VideoKeys.SetQuick, command<Boolean> { quick.value = it })
        registerFactory(MediaKeys.ShowVideo) { command<VideoShow>(shown::show) }
        registerFactory(TurnTo) { command<VideoShow>(shown::turnTo) }
        registerFactory(ExpandVideo) { command<VideoShow>(shown::expand) }
        registerFactory(MediaKeys.CloseVideo) { command<Unit> { shown.close() } }
    }
    private val layers = WindowLayers()
    private val level = LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands).child(ScopeLevel.Window).child(ScopeLevel.Composition)
    val scene = TestScene(width, height) {
        NxThemed(Themes.default, dark = true) {
            CompositionLocalProvider(
                LocalSourceRegistry provides sources, LocalCommandRegistry provides commands, LocalScope provides level, LocalTranslator provides mediaTranslator("en"),
            ) {
                LayerHost(layers) {
                    val widgets: @Composable () -> Unit = {
                        content()
                        FullscreenVideoWidget()
                    }
                    if (apart) BoxWithConstraints(Modifier.fillMaxSize()) { widgets() } else Box(Modifier.fillMaxSize()) { widgets() }
                }
            }
        }
    }
    private var now = 0L

    val playback get() = engine.opened.last().playback

    /** Lets everything asked for happen, the fades with it. */
    fun settle(frames: Int = 30) = repeat(frames) {
        scene.render(now).close()
        now += 16_000_000L
        scene.onSceneThread(obedient::frame)
        Thread.sleep(3)
    }

    /** A finger that lands at [at], is never quite still there, and lifts. */
    fun tap(at: Offset) {
        scene.touch(PointerEventType.Press, at)
        settle(2)
        scene.touch(PointerEventType.Move, at + Offset(2f, 1f))
        settle(2)
        scene.touch(PointerEventType.Release, at + Offset(2f, 1f))
        settle()
    }

    /** What the window makes of an Escape nobody took. */
    fun back() = scene.onSceneThread { layers.dismiss.dismissTop() }

    fun shot() = scene.render(now)

    /** The middle of the control called [name]. */
    fun middleOf(name: String): Offset = placeOf(name)?.center ?: error("no \"$name\" among ${names()}")

    fun placeOf(name: String): Rect? = scene.semantics { owners ->
        owners.flatMap { it.rootSemanticsNode.all() }.lastOrNull { name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }?.boundsInRoot
    }

    /** Every text on screen. */
    fun texts(): List<String> = scene.semantics { owners -> owners.flatMap { it.unmergedRootSemanticsNode.all() }.flatMap(::said) }

    /** The middle of the words [text]. */
    fun middleOfText(text: String): Offset = placeOfText { it == text }.center

    /** Where the last words stand that [are] the ones looked for. */
    fun placeOfText(are: (String) -> Boolean): Rect =
        scene.semantics { owners -> owners.flatMap { it.unmergedRootSemanticsNode.all() }.lastOrNull { said(it).any(are) }?.boundsInRoot } ?: error("no such words among ${texts()}")

    private fun said(node: SemanticsNode): List<String> = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun names() = scene.semantics { owners -> owners.flatMap { it.rootSemanticsNode.all() }.flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() } }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    override fun close() {
        scene.close()
        level.close()
    }

    companion object {
        const val URL = "https://example.com/a.mp4"
    }
}
