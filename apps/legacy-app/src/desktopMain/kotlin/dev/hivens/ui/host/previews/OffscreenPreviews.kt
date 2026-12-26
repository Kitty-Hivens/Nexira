package dev.hivens.ui.host.previews

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.hivens.widget.api.LocalSlotPath
import dev.hivens.ui.widgets.ChildLevel
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.widget.api.LocalHiddenWidget
import dev.hivens.widget.api.LocalMisplacedWidget
import dev.hivens.scope.ProvideSamples
import dev.hivens.scope.ProvideScoped
import dev.hivens.scope.SourceRegistry
import dev.hivens.widget.api.LocalWidgetDecorator
import dev.hivens.widget.api.LocalUnknownWidgetDecorator
import dev.hivens.widget.api.LocalSlotChromeModifier
import dev.hivens.widget.api.LocalSlotBoundsReporter
import dev.hivens.widget.api.LocalEmptySlotDecorator
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.widget.api.LocalWidgetFootprintDp
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.LocalWidgetServiceRegistry
import dev.hivens.widget.api.LocalWidgetSizing
import dev.hivens.widget.api.LocalWidgetStateHost
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetPreview
import dev.hivens.widget.api.WidgetPreviewHost
import dev.hivens.widget.api.WidgetPreviewer
import dev.hivens.widget.api.previewFrameOf
import dev.hivens.widget.api.WidgetServiceRegistry
import dev.hivens.widget.api.WidgetStateHost
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.NodeRoot
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.WidgetSizing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.awaitPendingResourceStateLoads
import org.jetbrains.skia.Bitmap
import org.slf4j.LoggerFactory
import kotlin.math.roundToInt

private val log = LoggerFactory.getLogger("WidgetPreview")

/**
 * Draws widgets off screen so the gallery can show the real thing.
 *
 * Android does not need this: its widgets are RemoteViews, a description the
 * launcher inflates, with no code in it to throw and no process of its own to be
 * missing. Ours are composables in the launcher's own composition, and Compose
 * forbids try/catch around a composable invocation, so a widget that throws takes
 * the shell with it. An off-screen scene is the way round that, because its
 * composition runs inside an ordinary function call.
 *
 * The net has to cover the CONSTRUCTOR and not the render. [ImageComposeScene]
 * composes its content in its constructor by way of setContent, so a widget has
 * already thrown before render() is reached, and a net around render() alone
 * catches nothing. Measured, not assumed -- see OffscreenPreviewProbeTest.
 *
 * The environment comes from [locals], captured from the live composition rather
 * than rebuilt. A separate scene inherits nothing, and rebuilding the theme, the
 * locale, the registries and the graph by hand would be a second copy of the
 * launcher's own wiring kept in step by hand. The drag ghost already carries its
 * locals across a composition boundary this way.
 */
@Stable
class OffscreenPreviewHost internal constructor(
    private val locals: CompositionLocalContext,
    private val density: Density,
) : WidgetPreviewHost {
    private val cache: SnapshotStateMap<WidgetKind, WidgetPreview> = mutableStateMapOf()

    /**
     * Stand-in sources, built once and handed to every preview.
     *
     * Several widgets show what is happening, and in a gallery nothing is. See
     * [previewDataRegistry] for why the live registry is replaced rather than
     * fallen back to.
     */
    private val data = previewDataRegistry()

    /** Holds the gallery to one preview at a time. See [draw] for why one. */
    private val gate = Mutex()

    /** The scenes previews are drawn into, kept warm for as long as the gallery is open. */
    private val pool = ScenePool(density)

    init {
        PreviewDiagnostics.hostsBuilt++
    }

    /** Releases the scenes. Called when the gallery leaves the composition. */
    override fun close() {
        pool.close()
        PreviewDiagnostics.scenesHeld = 0
    }

    /** What is known about [kind] right now, without asking for it to be drawn. */
    override fun peek(kind: WidgetKind): WidgetPreview = cache[kind] ?: WidgetPreview.Pending

    /**
     * Draws [kind] unless it is already drawn, and records the outcome.
     *
     * On the caller's thread, which is the composition's, and it has to be.
     * Compose's snapshot apply-observers are process wide and run on whichever
     * thread advanced the snapshot, so a scene composed on a worker reaches into
     * the live window's own observer from that worker. Nothing fails there. The
     * next pointer event on the interface thread finds the observer marked with
     * another thread's id and the window dies on a multithreaded-access check.
     * This ran on a dedicated thread for one session, and that is what it did.
     *
     * So the cost is cut rather than moved. Most of it was never the widget:
     * building a scene costs thirty to forty five milliseconds against five to
     * fourteen to draw a widget into a warm one, so [ScenePool] keeps them and
     * a tile now pays for its own composition and nothing else.
     *
     * One at a time, by [gate], and one to a frame. The platform's loop runs what it was handed until nothing is
     * left, and each tile hands it the next one, so without the wait every tile in view was drawn between two frames
     * and the interface stood still for all of them. A tile that a search took away meanwhile is not drawn at all.
     */
    override suspend fun draw(kind: WidgetKind, descriptor: WidgetDescriptor) {
        if (cache.containsKey(kind)) return
        val outcome = gate.withLock {
            cache[kind] ?: run {
                // No clock where nothing draws frames, a test say.
                currentCoroutineContext()[MonotonicFrameClock]?.withFrameNanos {}
                render(kind, descriptor)
            }
        }
        cache[kind] = outcome
    }

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun render(kind: WidgetKind, descriptor: WidgetDescriptor): WidgetPreview {
        val box = fitToRaster(previewFrameOf(descriptor.sizing), density.density)
        val w = (box.width * density.density).roundToInt().coerceAtLeast(1)
        val h = (box.height * density.density).roundToInt().coerceAtLeast(1)
        val raster = IntSize(w, h)
        val done = CompletableDeferred<WidgetPreview>()
        PreviewLoop.post { done.complete(compose(kind, descriptor, box, raster)) }
        val outcome = done.await()
        try {
            awaitPendingResourceStateLoads()
        } finally {
            pool.empty(raster)
        }
        return outcome
    }

    /**
     * Composes the widget into a scene and reads the picture out, on the platform's thread and outside any coroutine.
     * See [PreviewLoop] for why the second half of that matters.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun compose(
        kind: WidgetKind,
        descriptor: WidgetDescriptor,
        box: Size,
        raster: IntSize,
    ): WidgetPreview {
        PreviewDiagnostics.drawing = kind.value
        PreviewDiagnostics.lastKind = kind.value
        return runCatching {
            // Handed to a scene that already exists, which is also what makes a
            // failing widget catchable at all: an ImageComposeScene composes
            // whatever its constructor was given, so content passed there has
            // thrown before the reference comes back and there is nothing left
            // to release. See OffscreenPreviewProbeTest.
            pool.draw(raster) { scene ->
                scene.setContent {
                    CompositionLocalProvider(locals) {
                        PreviewEnvironment(data) { PreviewSubject(descriptor, kind, box) }
                    }
                }
                val image = scene.render()
                // render() hands back a skia Image; a bitmap is what the pixels can
                // be read out of. Both are full-frame rasters and neither outlives
                // this function: what is kept is the trimmed copy.
                val frame = try { Bitmap.makeFromImage(image) } finally { image.close() }
                try {
                    // A widget can compose without throwing and still draw nothing:
                    // an activity pill with no activity, a list with no items. An
                    // empty rectangle says less than the letter it would replace, so
                    // it is refused rather than shown.
                    trimmedToInk(frame)?.let { WidgetPreview.Drawn(it.asComposeImageBitmap()) }
                        ?: WidgetPreview.Refused
                } finally {
                    frame.close()
                }
            }
        }.also {
            PreviewDiagnostics.drawing = null
            PreviewDiagnostics.drawn++
        }.onFailure { cause ->
            // Debug: a widget declining to compose outside its surface is normal,
            // and a palette that logs a warning per tile would drown the console
            // the first time it is opened. The cause goes in whole, because one
            // line naming neither the place nor the chain is not diagnostics.
            log.debug("no preview for {}", kind.value, cause)
        }.getOrElse { WidgetPreview.Refused }
    }
}

/**
 * The scenes previews are drawn into, one per raster size, kept between widgets.
 *
 * A scene was built and closed per preview until it was measured: thirty to forty
 * five milliseconds to build one against five to fourteen to draw a widget into a
 * warm one. Most of what the gallery spent on a tile was therefore scaffolding,
 * not the widget, and the registry only declares about a dozen distinct sizes
 * across its widgets, so keeping them costs a dozen scenes and saves one
 * construction per tile.
 *
 * Keyed by the raster and not pooled as one oversized scene. The raster is what
 * the ink trim then walks, so a small widget drawn into a large frame would pay
 * for every pixel of the frame twice, once to clear it and once to read it back.
 *
 * Every entry holds a skia surface and, while it lives, a Recomposer registered
 * as a process-wide snapshot apply-observer that every state write in the
 * launcher walks. [close] is not optional.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal class ScenePool(private val density: Density) {

    private val scenes = mutableMapOf<IntSize, ImageComposeScene>()

    /** How many scenes were built. The saving is only real if this stays well under the tile count. */
    var built: Int = 0
        private set

    /** How many are held right now. */
    val held: Int get() = scenes.size

    /**
     * Runs [block] against a scene of [raster], building one if none is held.
     *
     * The scene comes empty and is emptied again by [empty], which the caller runs once
     * the tile's resources have settled rather than here, where there is nothing to wait
     * with. A
     * widget's composition is live for as long as it is mounted, so a preview
     * left in a kept scene goes on running its effects: an animation, a flow
     * collection, a service registration renewed on every composition. Held
     * until the gallery closed, that is a widget nobody can see doing work
     * nobody asked for. Emptying the scene unmounts it and the effects come
     * down with it.
     *
     * A scene whose block threw is closed and dropped rather than handed on. A
     * reused scene does survive a throwing composition, which was measured
     * rather than assumed, but surviving is not the question: a composition that
     * died halfway can leave nodes behind, and the next widget through the same
     * scene would be a picture with someone else's leftovers in it. One rebuild
     * on a widget that already has no preview is not worth reasoning about.
     */
    fun <T> draw(raster: IntSize, block: (ImageComposeScene) -> T): T {
        val scene = scenes.getOrPut(raster) {
            built++
            ImageComposeScene(width = raster.width, height = raster.height, density = density)
        }
        PreviewDiagnostics.scenesHeld = scenes.size
        PreviewDiagnostics.scenesBuilt = built
        return try {
            block(scene)
        } catch (cause: Throwable) {
            scenes.remove(raster)?.let { spoiled -> val _ = runCatching { spoiled.close() } }
            throw cause
        }
    }

    /**
     * Unmounts whatever the scene of [raster] still holds, so a preview left in a kept
     * scene stops running its effects.
     *
     * Reads the map rather than taking a scene, so a scene [draw] already closed after a
     * throw is not composed into.
     */
    fun empty(raster: IntSize) {
        scenes[raster]?.let { kept -> val _ = runCatching { kept.setContent {} } }
    }

    fun close() {
        scenes.values.forEach { scene -> val _ = runCatching { scene.close() } }
        scenes.clear()
    }
}

/**
 * The widget's own rectangle, copied out of the frame, or null if it drew too
 * little to be worth a tile.
 *
 * Ink is anything not transparent. The scene clears to transparent and the
 * preview paints no page behind the widget, so that is literally what "nothing
 * here" is. It used to compare against the corner pixel, on the belief that the
 * frame carried the theme's page colour: that reading breaks on a widget that
 * paints its own full-bleed plane, where the corner IS the widget and everything
 * matching it reads as empty. The players and the theme grid paint one, and only
 * their rounded corners kept it working.
 *
 * Every pixel, from one read of the buffer. Sampling every fourth was a way to
 * keep the cost of a call-per-pixel down, and it cost correctness for it: a
 * hairline off the sampling grid was invisible, and whether it landed on one
 * depended on the display's scale, so the same widget had a preview on one
 * machine and a letter on another. One readPixels and a walk over the bytes is
 * both exact and cheaper than the sampling was.
 */
private fun trimmedToInk(frame: Bitmap): Bitmap? {
    val info = frame.imageInfo
    // Four-byte pixels with alpha last is what an N32 raster surface gives. A
    // frame in any other layout is kept whole rather than measured wrongly.
    if (info.bytesPerPixel != 4) return frame.copyOf(0, 0, info.width, info.height)
    val rowBytes = info.minRowBytes
    val pixels = frame.readPixels(info, rowBytes, 0, 0)
        ?: return frame.copyOf(0, 0, info.width, info.height)

    var left = info.width
    var top = info.height
    var right = -1
    var bottom = -1
    for (y in 0 until info.height) {
        val row = y * rowBytes
        for (x in 0 until info.width) {
            if (pixels[row + x * 4 + ALPHA_BYTE] == 0.toByte()) continue
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            bottom = y
        }
    }
    if (right < 0) return null

    val w = right - left + 1
    val h = bottom - top + 1
    // Too little of the frame touched to read as anything. Measured against the
    // frame rather than against the trim, because a widget that inked four pixels
    // has a tiny trim and a huge magnification of nothing.
    if (w.toLong() * h < info.width.toLong() * info.height * MIN_INK) return null
    return frame.copyOf(left, top, w, h)
}

/**
 * A standalone copy of one rectangle of [this].
 *
 * A copy and not a subset: skia's extractSubset shares the source's pixels, and
 * the whole point here is that the frame goes away and only what the widget drew
 * is kept. Null when skia declines, which the caller reads as no preview.
 */
private fun Bitmap.copyOf(x: Int, y: Int, w: Int, h: Int): Bitmap? {
    val info = imageInfo.withWidthHeight(w, h)
    val out = Bitmap()
    if (!out.allocPixels(info)) return null
    val bytes = readPixels(info, info.minRowBytes, x, y) ?: return null
    if (!out.installPixels(info, bytes, info.minRowBytes)) return null
    return out
}

/** Alpha's place in an N32 pixel, which is the last byte on every platform we ship to. */
private const val ALPHA_BYTE = 3

/** Under this share of the frame touched, the letter says more than the picture. */
private const val MIN_INK = 0.004f

/**
 * Everything the scene must NOT share with the editor it was launched from.
 *
 * The captured locals carry the editor's own wiring, and some of it writes. A
 * container widget renders a nested slot, the slot is empty, and the empty-slot
 * decorator registers its bounds in the LIVE drop-target registry -- in scene
 * coordinates, which the registry reads as window coordinates. The registry has
 * no way to unregister a slot, so the phantom outlives the palette: it is small,
 * and the hit-test picks the smallest rectangle containing the pointer, so a drop
 * anywhere near the window's top-left corner lands on a surface that does not
 * exist and silently does nothing.
 *
 * So the four editor hooks are stood down and the sources are substituted.
 *
 * The same argument reaches two of the kernel's own registries, and the service
 * one is the sharper of the two. provideService registers from a SideEffect, so
 * it fires on every successful composition with nothing to opt out of, and a
 * preview would put itself in the live registry under the instance id
 * "preview:<kind>". useService picks the lowest instance id of a kind, so a
 * preview player is not merely present, it can WIN: the real player on a real
 * surface then binds to a widget that exists only in an off-screen scene.
 * rememberWidgetState is the quieter one, a snapshotFlow that persists whatever
 * the preview's state settles at under the same fictional id.
 *
 * The command registry is deliberately left live. An empty one would not silence
 * a dispatch, it would throw from it, and a widget that fires on mount does so
 * inside the scene's own coroutine scope where the render's net cannot reach.
 * Nothing in the registry dispatches without input, and a preview gets none. The
 * same holds for the composition's own commands the captured locals carry, which
 * are live too: a preview could navigate or sign out, and only input fires either.
 *
 * A page of its own, for the same reason: what a page makes for itself, the
 * profile's chosen section say, is made fresh for the preview and goes with it
 * rather than being read off, or written into, a page the person is looking at.
 * What a page's screen hands its widgets is not there, so [PreviewSubject] draws the
 * widget on the samples those keys declare, and only a widget needing a key with no
 * sample declines to draw and keeps its letter.
 *
 * The open project is the window's and not a registry's, so it is put over the
 * window for the preview alone: the rail's blocks show the sample project rather
 * than whatever page the person has open.
 *
 * Saved state is a registry of its own, and this one FAILED rather than leaked.
 * `rememberSaveable` with no key of its own takes a positional one, the slot
 * renderer holds its scroll that way, and every preview composes that same
 * position: handed the window's registry, the second tile onwards registered a
 * key the window already held and threw out of its own composition. A recording
 * of one session opening the palette counted 190 of them, which is most of the
 * letters a person sees there in place of pictures. A registry per preview makes
 * the keys its own, and it is thrown away with the tile, which is the same answer
 * [DiscardedState] gives for a widget's stored state.
 */
@Composable
internal fun PreviewEnvironment(data: SourceRegistry, content: @Composable () -> Unit) {
    val ownServices = remember { WidgetServiceRegistry() }
    val ownSavedState = remember { SaveableStateRegistry(restoredValues = null, canBeSaved = { true }) }
    CompositionLocalProvider(
        LocalSourceRegistry provides data,
        LocalWidgetServiceRegistry provides ownServices,
        LocalSaveableStateRegistry provides ownSavedState,
        LocalWidgetStateHost provides DiscardedState,
        LocalEmptySlotDecorator provides {},
        LocalSlotBoundsReporter provides { _, _, _ -> },
        LocalSlotChromeModifier provides { _, _ -> Modifier },
        LocalWidgetDecorator provides { _, _, _, _, inner -> inner() },
        LocalUnknownWidgetDecorator provides { _, _, _ -> },
        LocalMisplacedWidget provides { _, _, _ -> },
        LocalHiddenWidget provides null,
    ) {
        ProvideScoped(CatalogueKeys.OpenProject, sampleOpenProject()) {
            ChildLevel(ScopeLevel.Page, content)
        }
    }
}

/**
 * The state store a preview writes into, which is nowhere.
 *
 * Reading nothing is not a loss: a gallery entry is the widget as it ships, not
 * as somebody configured it, and the live store holds nothing under a preview's
 * fictional instance id anyway. Writing nowhere is the point.
 */
private object DiscardedState : WidgetStateHost {
    override fun load(instanceId: String): JsonObject? = null
    override fun store(instanceId: String, value: JsonObject) = Unit
}

/**
 * The widget, mounted the way a slot would mount it.
 *
 * Deliberately the real render path and not a copy of it: the same surface
 * wrapper, the same declaration published, the same footprint. A preview drawn
 * down a second path would be a picture of something the launcher never draws.
 */
@Composable
private fun PreviewSubject(descriptor: WidgetDescriptor, kind: WidgetKind, box: Size) {
    val instance = remember(kind) { WidgetInstance(kind = kind, instanceId = "preview:${kind.value}") }
    CompositionLocalProvider(
        // Several widgets read the path and it errors when absent. The address is
        // fictional, which is the truth: a preview is not anywhere.
        LocalSlotPath provides PREVIEW_PATH,
        LocalWidgetSizing provides descriptor.sizing,
        LocalWidgetFootprintDp provides box,
    ) {
        Box(Modifier.size(box.width.dp, box.height.dp)) {
            // On the samples its keys declare for whatever the gallery does not have,
            // which is what a page hands its own widgets. What the composition does
            // have it keeps, so a rail entry shows the screen that is open.
            ProvideSamples(descriptor.needs) {
                descriptor.Render(instance)
            }
        }
    }
}

/**
 * [box] shrunk until its raster fits [MAX_PX] on both axes, keeping its shape.
 *
 * A tile is a thumbnail, so a widget that wants more than this gets drawn at a
 * size it fits in. That is a different picture from the one it draws at its own
 * size, and it is still a picture of the whole widget, which a clamped raster
 * around an unclamped layout is not.
 */
private fun fitToRaster(box: Size, density: Float): Size {
    val w = box.width * density
    val h = box.height * density
    val scale = minOf(1f, MAX_PX / w, MAX_PX / h)
    return if (scale >= 1f) box else Size(box.width * scale, box.height * scale)
}

/** A ceiling on the bitmap, so a widget declaring a huge preferred size costs a tile and not a screen. */
private const val MAX_PX = 1024

private val PREVIEW_PATH = NodePath(CompositionName("preview"), NodeRoot.Residents)

/**
 * The launcher's previewer on a desktop: one [OffscreenPreviewHost] per gallery, holding its cache for as long as the
 * gallery is open, built anew on a theme change, which retires the one it replaced.
 */
actual val HostWidgetPreviewer: WidgetPreviewer = WidgetPreviewer {
    val locals = currentCompositionLocalContext
    val density = LocalDensity.current
    val host = remember(locals, density) { OffscreenPreviewHost(locals, density) }
    // The scenes hold native surfaces and a global snapshot observer each.
    DisposableEffect(host) { onDispose { host.close() } }
    host
}
