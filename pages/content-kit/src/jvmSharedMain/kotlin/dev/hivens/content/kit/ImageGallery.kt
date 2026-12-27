package dev.hivens.content.kit

import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.MediaWidgets
import dev.hivens.media.api.VideoEmbed
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isVideoUrl
import dev.hivens.media.api.videoWidget
import dev.hivens.scope.PublishSource
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Size
import dev.hivens.pictures.keep
import dev.hivens.ui.icons.IconKey
import dev.hivens.catalogue.api.GalleryItem
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.Layer
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxMedia
import dev.hivens.widget.api.LocalWidgetRegistry

/**
 * One gallery item: a still [Image] or a [Video]. The strip shows the light
 * [thumb]; an image opens full-res in the lightbox, a video opens in the player.
 * Splitting thumb from full keeps the strip cheap -- opening a pack pulls ~350px
 * previews, not a dozen multi-MB originals.
 */
sealed interface GalleryMedia {
    /** Light preview URL for the grid; null for a video with no image poster. */
    val thumb: String?

    /**
     * The author's caption: a short name for the shot and, where they wrote one, a
     * sentence about it. Without them a gallery is a wall of pictures with nothing
     * saying what any of them is of.
     */
    val title: String?
    val description: String?

    data class Image(
        override val thumb: String,
        val full: String,
        override val title: String? = null,
        override val description: String? = null,
    ) : GalleryMedia

    data class Video(
        override val thumb: String?,
        val url: String,
        override val title: String? = null,
        override val description: String? = null,
    ) : GalleryMedia
}

/**
 * Catalogue gallery items as [GalleryMedia], classified by extension ([isVideoUrl])
 * where the source may hand over [videos]. A video's poster is its thumbnail only when
 * that thumbnail is itself an image, else null and a placeholder with a play badge.
 *
 * The same furniture for a pack and a project, because it is the same thing: a strip of
 * shots with captions and a lightbox behind it. A project's gallery uploads are stills,
 * so its page asks for no videos, and the order is the catalogue module's, featured first.
 */
fun galleryMedia(items: List<GalleryItem>, videos: Boolean = true): List<GalleryMedia> =
    items.map { item ->
        if (videos && isVideoUrl(item.full)) {
            GalleryMedia.Video(
                thumb = item.thumb.takeUnless { isVideoUrl(it) },
                url = item.full,
                title = item.title,
                description = item.description,
            )
        } else {
            GalleryMedia.Image(
                thumb = item.thumb,
                full = item.full,
                title = item.title,
                description = item.description,
            )
        }
    }

/**
 * The narrowest a screenshot cell is allowed to get before the grid drops a
 * column. Below this a Minecraft screenshot stops being readable -- the HUD, the
 * inventory, whatever the shot was taken to show, all of it turns to texture.
 */
private val MIN_CELL = 300.dp

/** Shots are framed 2:1, the shape a widescreen game window crops to most kindly. */
private const val CELL_ASPECT = 2f

private val CELL_GAP = 12.dp

/**
 * Screenshot grid with a full-window lightbox.
 *
 * A grid rather than a strip: the strip gave every shot the same 220x124 box and
 * cropped whatever did not fit, which is the worst size a screenshot can be --
 * too small to read and too cropped to recognise. Cells here are at least
 * [MIN_CELL] wide and share the row evenly, so a wide window shows bigger shots
 * rather than more of the same small ones, and every shot is on screen at once
 * instead of behind a sideways scroll.
 *
 * Tapping a shot opens [GalleryLightbox] over the whole window; arrows /
 * arrow-keys page, the scrim / Esc / close button dismiss.
 *
 * A video plays in its own cell, by the media module's widget, which has the way to
 * the full screen. One at a time: starting another puts the first back to its still.
 * Without a media module a video cell opens nothing.
 */
@Composable
fun ImageGallery(
    media: List<GalleryMedia>,
    modifier: Modifier = Modifier,
) {
    if (media.isEmpty()) return
    // The lightbox pages images only; videos open in the player. The image index
    // a cell click sets is into this filtered list.
    val images = remember(media) { media.filterIsInstance<GalleryMedia.Image>() }
    // Where each entry of the whole list sits within the images-only list the
    // lightbox pages through. -1 for a video, which the lightbox never opens.
    val imageIndices = remember(media) {
        var seen = 0
        media.map { if (it is GalleryMedia.Image) seen++ else -1 }
    }
    var lightbox by remember(media) { mutableStateOf<Int?>(null) }
    // Saved, so on the way back to the page the player is in its cell.
    var playing by rememberSaveable(media) { mutableStateOf<Int?>(null) }
    // One of them on the full screen leads to the others, by the names they have here.
    val videos = remember(media) { media.filterIsInstance<GalleryMedia.Video>().map { VideoShow(it.url, it.thumb, it.title) } }
    if (videos.isNotEmpty()) PublishSource(MediaKeys.Playlist, videos)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        // How many cells of at least MIN_CELL fit, counting the gaps between
        // them. One column always, however narrow the pane gets.
        val columns = (((maxWidth + CELL_GAP) / (MIN_CELL + CELL_GAP)).toInt()).coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(CELL_GAP)) {
            // Carried with its place in the list. A data class compares by value,
            // so looking a cell up by its content opened the FIRST shot that
            // matched -- and a pack listing one URL twice, which the mirror passes
            // through unchecked, then had a cell that opened someone else.
            media.withIndex().chunked(columns).forEach { row ->
                // Intrinsic height so every cell in a row matches the tallest of
                // them: a caption of two lines beside one of none would otherwise
                // leave the shorter cell's frame ending in mid-air.
                Row(
                    modifier              = Modifier.height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(CELL_GAP),
                ) {
                    row.forEach { (index, item) ->
                        GalleryCell(
                            item     = item,
                            playing  = playing == index,
                            modifier = Modifier.weight(1f),
                            onClick  = {
                                when (item) {
                                    is GalleryMedia.Image -> lightbox = imageIndices[index]
                                    is GalleryMedia.Video -> playing = index
                                }
                            },
                        )
                    }
                    // A short last row keeps the cell width of a full one instead
                    // of one shot stretching across the pane.
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }

    lightbox?.let { idx ->
        if (idx in images.indices) {
            GalleryLightbox(
                images        = images,
                index         = idx,
                onIndexChange = { lightbox = it },
                onDismiss     = { lightbox = null },
            )
        }
    }
}

/**
 * One framed shot with its caption, on a plane with the library's own edge.
 *
 * The caption is drawn only where there is one. A source that publishes none --
 * the mirror does not -- gets the bare frame rather than an empty band under
 * every shot.
 */
@Composable
private fun GalleryCell(item: GalleryMedia, playing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val player = if (playing && item is GalleryMedia.Video) LocalWidgetRegistry.current[MediaWidgets.Video] else null
    val shape = NxShapes.card
    // The surface draws the hover state itself, inside its own clip. Left to the
    // clickable it was painted on the node above, which is not clipped to the
    // shape, so a rounded cell lit up as a square with its corners filled in.
    val interaction = remember { MutableInteractionSource() }
    NxSurface(
        kind     = SurfaceKind.Card,
        shape    = shape,
        interactionSource = interaction,
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .layerTrigger()
            // The player takes its own presses, and a press beside it starts nothing again.
            .clickable(interactionSource = interaction, indication = null, enabled = player == null, onClick = onClick),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().aspectRatio(CELL_ASPECT)) {
                when (item) {
                    is GalleryMedia.Image -> AsyncImage(
                        model              = item.thumb,
                        contentDescription = item.title,
                        contentScale       = ContentScale.Crop,
                        modifier           = Modifier.fillMaxSize(),
                    )
                    is GalleryMedia.Video -> if (player != null) {
                        player.Render(remember(item) { videoWidget("content.gallery.video", VideoEmbed(url = item.url, posterUrl = item.thumb)) })
                    } else {
                        if (item.thumb != null) {
                            AsyncImage(
                                model              = item.thumb,
                                contentDescription = item.title,
                                contentScale       = ContentScale.Crop,
                                modifier           = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier         = Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape)
                                .background(NxMedia.scrim.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Symbol(NxIcon.PlayArrow, contentDescription = null, tint = NxMedia.ink, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
            val title = item.title
            val description = item.description
            if (title != null || description != null) {
                Column(
                    modifier            = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    title?.let {
                        NxText(
                            it,
                            style      = NxType.titleSmall,
                            color      = NxInk.main,
                            fontWeight = FontWeight.SemiBold,
                            maxLines   = 1,
                            overflow   = TextOverflow.Ellipsis,
                        )
                    }
                    description?.let {
                        NxText(
                            it,
                            style    = NxType.bodySmall,
                            color    = NxInk.quiet,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryLightbox(
    images: List<GalleryMedia.Image>,
    index: Int,
    onIndexChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    // A modal layer of the window: Escape and back close it from the window's dismiss
    // stack, and anything opened from it draws above it.
    Layer(visible = true, modal = true, onDismissRequest = onDismiss) {
        val focus = remember { FocusRequester() }
        val scrim = remember { MutableInteractionSource() }
        val scope = rememberCoroutineScope()
        val ctx = LocalPlatformContext.current
        // Live horizontal drag offset of the photo. Drag pages it; pulling past the
        // first / last shot meets resistance and springs back like jelly (rubber-band).
        val offsetX = remember(images) { Animatable(0f) }
        var boxW by remember(images) { mutableFloatStateOf(1f) }
        val jelly = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
        val gallerySlide = Motion.panelSlide.of<Float>()

        // Moving through a gallery is a straight line, so a neighbour is the one
        // picture certainly wanted next. Fetched to disk and not decoded: the fetch is
        // the part that costs hundreds of milliseconds, while a full-res original held
        // decoded for each neighbour would evict the memory cache a page at a time.
        LaunchedEffect(images, index) {
            for (step in intArrayOf(1, -1)) {
                images.getOrNull(index + step)?.let { SingletonImageLoader.get(ctx).keep(ctx, it.full) }
            }
        }

        // Commit a page move with slide-out -> swap -> slide-in; spring back to centre
        // when there is no neighbour in that direction.
        fun page(dir: Int) {
            if (index + dir !in images.indices) {
                scope.launch { offsetX.animateTo(0f, jelly) }
                return
            }
            scope.launch {
                offsetX.animateTo(-dir * boxW, gallerySlide)
                onIndexChange(index + dir)
                offsetX.snapTo(dir * boxW)
                offsetX.animateTo(0f, gallerySlide)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.DirectionLeft  -> { page(-1); true }
                        Key.DirectionRight -> { page(1); true }
                        else               -> false
                    }
                }
                // Click on the backdrop closes.
                .clickable(interactionSource = scrim, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { boxW = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(images, index) {
                        // Compose takes a mouse for dragging after a fraction of a dp, where a finger has gone its
                        // whole distance by then. A mouse that went less than that is a click.
                        var went = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { went = 0f },
                            onHorizontalDrag = { change, delta ->
                                change.consume()
                                went += if (change.type == PointerType.Mouse) abs(delta) else viewConfiguration.touchSlop
                                // Dampen the pull when there's nowhere to go -- the photo
                                // gives a little, the release spring brings it home.
                                val atEdge = (delta > 0 && index == 0) || (delta < 0 && index == images.lastIndex)
                                scope.launch { offsetX.snapTo(offsetX.value + delta * if (atEdge) 0.32f else 1f) }
                            },
                            onDragEnd = {
                                val o = offsetX.value
                                val threshold = boxW * 0.18f
                                when {
                                    went < viewConfiguration.touchSlop -> onDismiss()
                                    o <= -threshold -> page(1)
                                    o >=  threshold -> page(-1)
                                    else            -> scope.launch { offsetX.animateTo(0f, jelly) }
                                }
                            },
                        )
                    }
                    // Tap (no drag) dismisses; a real drag cancels the tap, so the two
                    // gestures coexist on the same node instead of fighting.
                    .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) },
                contentAlignment = Alignment.Center,
            ) {
                val frame = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 80.dp, vertical = 56.dp)
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .clip(NxShapes.card)
                // The grid behind this holds a decoded copy of this very shot, and the
                // full one is a different address, so nothing in memory can answer it
                // and an empty frame stood here for as long as the fetch took. The
                // thumbnail stands under the full picture until that is drawn: blurry
                // and immediate, which is the whole of what it is for. Let go after,
                // the way [Picture] lets its own placeholder go, since it would show
                // through a shot with clear parts.
                var drawn by remember(images, index) { mutableStateOf(false) }
                if (!drawn) {
                    AsyncImage(
                        model              = images[index].thumb,
                        contentDescription = null,
                        contentScale       = ContentScale.Fit,
                        modifier           = frame,
                    )
                }
                // Full-res decode (Size.ORIGINAL) of the full-res source URL; offset by
                // the live drag. A click anywhere on the photo dismisses -- the nav
                // arrows / close button sit on top and consume their clicks first.
                AsyncImage(
                    model              = remember(images, index) {
                        ImageRequest.Builder(ctx).data(images[index].full).size(Size.ORIGINAL).build()
                    },
                    contentDescription = null,
                    contentScale       = ContentScale.Fit,
                    modifier           = frame,
                    onSuccess          = { drawn = true },
                )
            }

            OverlayButton(NxIcon.Close, onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp))

            if (index > 0) {
                OverlayButton(NxIcon.ChevronLeft, onClick = { page(-1) },
                    modifier = Modifier.align(Alignment.CenterStart).padding(12.dp))
            }
            if (index < images.lastIndex) {
                OverlayButton(NxIcon.ChevronRight, onClick = { page(1) },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(12.dp))
            }

            // The caption and the counter, together at the foot. A shot opened
            // full-window is the one moment there is room for the whole caption,
            // and the grid can only afford two lines of it.
            val shot = images[index]
            Column(
                modifier            = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp, start = 96.dp, end = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                shot.title?.let {
                    NxText(
                        text       = it,
                        style      = NxType.titleMedium,
                        color      = NxMedia.ink,
                        fontWeight = FontWeight.SemiBold,
                        textAlign  = TextAlign.Center,
                    )
                }
                shot.description?.let {
                    NxText(
                        text      = it,
                        style     = NxType.bodyMedium,
                        color     = NxMedia.ink.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                    )
                }
                if (images.size > 1) {
                    NxText(
                        text  = "${index + 1} / ${images.size}",
                        style = NxType.labelMedium,
                        color = NxMedia.ink.copy(alpha = 0.85f),
                    )
                }
            }
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

@Composable
private fun OverlayButton(icon: IconKey, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier         = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(NxMedia.scrim.copy(alpha = 0.45f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Symbol(icon, contentDescription = null, tint = NxMedia.ink, modifier = Modifier.size(22.dp))
    }
}
