package dev.hivens.backgrounds

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.WallpaperScene
import dev.hivens.background.api.WallpaperTrouble
import dev.hivens.background.api.hasUsableImage
import dev.hivens.scope.PublishSource
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.themes.api.WallpaperTone
import dev.hivens.themes.api.coloursFromRgba
import dev.hivens.themes.api.luminanceOfArgb
import dev.hivens.themes.api.wallpaperToneFromImage
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.toWidgetColorOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Path
import java.nio.file.Paths

/**
 * The person's own wallpaper, with its effects, its scale and the parallax. Nothing is drawn while the file is read and where
 * nothing reads it, which is published as [BackgroundKeys.Trouble]. [tell] is told the picture's colours once there is a picture,
 * and [WallpaperTone.NONE] where there is none.
 */
@Composable
internal fun WallpaperPicture(
    settings: BackgroundSettings,
    parts: WallpaperParts,
    seen: Boolean,
    pointer: () -> Offset,
    tell: (WallpaperTone) -> Unit,
    /** Keeps the volume a player set. */
    keepVolume: (Float) -> Unit,
) {
    if (!settings.hasUsableImage()) {
        LaunchedEffect(Unit) { tell(WallpaperTone.NONE) }
        return
    }
    val file = Paths.get(checkNotNull(settings.imagePath))
    // The darkening is the theme's page colour, not black: it is the one place the
    // theme reaches a page that has a picture on it, and black left every theme
    // looking the same over the same wallpaper.
    val page = NxColor.page

    Box(Modifier.fillMaxSize()) {
        val painter = rememberWallpaper(file, settings, parts, seen, tell, keepVolume)
        if (painter != null) MovedPicture(painter, settings, parts, pointer)

        // Darkening overlay, in the page colour.
        if (settings.darkenAmount > 0f) {
            Box(Modifier.fillMaxSize().background(page.copy(alpha = settings.darkenAmount)))
        }

        // Color tint overlay
        val tintColor = settings.tintColor
        if (tintColor != null && settings.tintOpacity > 0f) {
            // The parser every other colour the launcher reads goes through. Prefixed
            // with FF by hand, a three-digit value parsed as a wrong colour, and an
            // eight-digit one lost its own alpha.
            val tint = tintColor.toWidgetColorOrNull()
            if (tint != null) {
                Box(Modifier.fillMaxSize().background(tint.copy(alpha = settings.tintOpacity)))
            }
        }

        // Vignette overlay
        if (settings.vignetteIntensity > 0f) {
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    drawIntoCanvas {
                        val centerX = size.width / 2
                        val centerY = size.height / 2
                        val radius  = maxOf(size.width, size.height) * 0.7f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    page.copy(alpha = settings.vignetteIntensity * 0.6f)
                                ),
                                center = Offset(centerX, centerY),
                                radius = radius
                            ),
                            center = Offset(centerX, centerY),
                            radius = radius * 1.5f
                        )
                    }
                }
            )
        }
    }
}

/** What [file] is drawn with, or null until it is read. */
@Composable
private fun rememberWallpaper(
    file: Path,
    settings: BackgroundSettings,
    parts: WallpaperParts,
    seen: Boolean,
    tell: (WallpaperTone) -> Unit,
    keepVolume: (Float) -> Unit,
): Painter? {
    // The tallest, since the window may be moved to any of them.
    val maxHeight = rememberScopedSource(HostSystemKeys.Screens).valueOrNull()?.maxOfOrNull { it.heightPx } ?: 0
    val brought by parts.media.collectAsState()
    // Kept by the file, so another one does not show or play as the one before until it is read.
    var read by remember(file) { mutableStateOf<WallpaperFile?>(null) }
    var tone by remember(file) { mutableStateOf<WallpaperTone?>(null) }
    var failed by remember(file) { mutableStateOf(false) }
    LaunchedEffect(file, maxHeight, brought) { read = withContext(Dispatchers.IO) { parts.reader.read(file, maxHeight) } }
    // Not before the picture says something: an empty answer reads as no wallpaper and drops the theme made of it.
    LaunchedEffect(tone) { tone?.let(tell) }
    val painter = when (val now = read) {
        null, is WallpaperFile.Refused -> null
        is WallpaperFile.Still -> {
            LaunchedEffect(now) { tone = withContext(Dispatchers.Default) { wallpaperToneFromImage(now.image) } }
            remember(now) { BitmapPainter(now.image) }
        }
        is WallpaperFile.Brought -> now.media.rememberPainter(
            WallpaperScene(
                file, settings, seen, maxHeight, keepVolume,
                pictured = { rgba, width, height ->
                    val colours = coloursFromRgba(rgba, width, height)
                    if (colours.isNotEmpty()) tone = WallpaperTone(colours, luminanceOfArgb(colours.first()))
                },
                failed = { failed = true },
            ),
        )
    }
    // It may play after all, once a setting has it opened anew.
    if (painter != null && failed) SideEffect { failed = false }
    PublishSource(BackgroundKeys.Trouble, if (painter != null) null else (read as? WallpaperFile.Refused)?.trouble ?: WallpaperTrouble.Failed.takeIf { failed })
    return painter
}

@Composable
private fun MovedPicture(painter: Painter, settings: BackgroundSettings, parts: WallpaperParts, pointer: () -> Offset) {
    // Scale mode and alignment decide where every pixel of the wallpaper lands.
    val contentScale = bgContentScale(settings.scaleMode)
    val alignment = bgAlignment(settings.alignX, settings.alignY)

    // Saturation applies at the Image, so it covers the static painter and every
    // video frame alike.
    val saturationFilter = remember(settings.saturation) { bgSaturationFilter(settings.saturation) }
    // alpha OUTSIDE the blur (leftmost = outermost): an opacity tick then only
    // recomposites the cached blurred layer. With alpha inside, every tick of
    // the opacity slider invalidated the blur's input and re-blurred the whole
    // wallpaper, which was the jank of dragging that slider. Uniform alpha commutes with a linear
    // blur, so the output is identical.
    val baseModifier = Modifier
        .fillMaxSize()
        .alpha(settings.opacity)
        .let {
            if (settings.blurRadius > 0f)
                it.blur(settings.blurRadius.dp, BlurredEdgeTreatment.Unbounded)
            else it
        }

    val sway = rememberSway(parts, on = settings.parallaxIntensity > 0f)
    val parallax = rememberParallaxOffset({ (pointer() + sway()).within() }, settings.parallaxIntensity)
    Image(
        painter            = painter,
        contentDescription = null,
        contentScale       = contentScale,
        alignment          = alignment,
        colorFilter        = saturationFilter,
        modifier           = if (parallax == null) baseModifier else baseModifier.graphicsLayer {
            val extraScale = parallaxScaleFor(settings.parallaxIntensity)
            scaleX       = extraScale
            scaleY       = extraScale
            // Read here and nowhere else: graphicsLayer runs in the draw phase, so
            // the pointer moving invalidates a draw rather than a composition. The size is
            // the draw phase's too, which is why the spring carries a share of the room and
            // the pixels are worked out here.
            translationX = parallaxTranslationFor(parallax.x.value, settings.parallaxIntensity, size.width)
            translationY = parallaxTranslationFor(parallax.y.value, settings.parallaxIntensity, size.height)
        },
    )
}

/** Everything that moves the wallpaper besides the pointer, together. */
@Composable
private fun rememberSway(parts: WallpaperParts, on: Boolean): () -> Offset {
    val brought by parts.sways.collectAsState()
    val shifts = brought.map { sway -> key(sway) { sway.rememberSway(on) } }
    return { shifts.fold(Offset.Zero) { all, shift -> all + shift() } }
}

private fun Offset.within() = Offset(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
