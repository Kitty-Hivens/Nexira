package dev.hivens.pack.page

import dev.hivens.ui.theme.NxShapes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.MediaWidgets
import dev.hivens.media.api.VideoEmbed
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isVideoUrl
import dev.hivens.media.api.videoWidget
import dev.hivens.pack.ui.kit.BigLaunch
import dev.hivens.pack.ui.kit.LaunchControl
import dev.hivens.pack.ui.kit.PackColours
import dev.hivens.pack.ui.kit.PackFacts
import dev.hivens.pack.ui.kit.PendingUpdateBadge
import dev.hivens.pack.ui.kit.SquareAction
import dev.hivens.pack.ui.kit.StageControl
import dev.hivens.pack.ui.kit.StageControlSmall
import dev.hivens.pack.ui.kit.decorativePair
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackView
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.ui.effects.pixelArtBackground
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.LocalWidgetRegistry

/**
 * What the page's window leaves its header: how tall it is open, the page's side margin, and whether it is
 * [narrow], [short] or so [low] that there is only a strip. [alone] is whether its launch has a line of its own.
 */
@Immutable
internal data class PackHeaderSize(val tall: Dp, val edge: Dp, val narrow: Boolean, val short: Boolean, val low: Boolean, val alone: Boolean = false) {
    /** Whether its controls and its margins are the small ones. */
    val small: Boolean get() = narrow || short || low
}

/** How tall the header is once folded. */
internal val FOLDED_HEADER = 72.dp

/**
 * The pack's picture from edge to edge with its name on it, and under it, on the picture's own colours, its launch as the
 * largest control and its facts. [fold] takes the picture down to a strip that keeps the name. A low window has only the
 * strip, with the launch in it.
 */
@Composable
internal fun PackHeader(
    pack: PackView,
    size: PackHeaderSize,
    fold: HeaderFold,
    launchControl: LaunchControl,
    onUnfold: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFolder: () -> Unit,
) {
    val s = strings(PackPageModule.ID)
    val video = pack.bannerUrl?.takeIf(::isVideoUrl)
    val showOverWindow = rememberScopedCommand(MediaKeys.ShowVideo)
    val side = if (size.small) StageControlSmall else StageControl
    val actions: @Composable RowScope.(Boolean) -> Unit = { wide ->
        if (!size.alone) BigLaunch(launchControl, if (wide) Modifier.weight(1f) else Modifier, side)
        // Marked for the focus to come back to, since what they open covers the page.
        SquareAction(NxIcon.Settings, s.text("packCardSettings"), onOpenSettings, Modifier.layerTrigger(), side)
        SquareAction(NxIcon.FolderOpen, s.text("packHeaderFolder"), onOpenFolder, size = side)
        if (video != null && showOverWindow != null) {
            SquareAction(NxIcon.OpenInFull, s.text("videoFullscreen"), { showOverWindow(VideoShow(video)) }, Modifier.layerTrigger(), side)
        }
    }
    val height = size.tall - with(LocalDensity.current) { fold.pixels.toDp() }
    Column {
        Box(Modifier.fillMaxWidth().height(height).clipToBounds().then(if (fold.share > 0.5f && !size.low) Modifier.clickable(onClick = onUnfold) else Modifier)) {
            val (a, b) = decorativePair(pack.id)
            Box(Modifier.fillMaxSize().pixelArtBackground(pack.id, a, b))
            when {
                video != null -> BannerVideo(url = video, modifier = Modifier.fillMaxSize())
                pack.bannerUrl != null -> AsyncImage(pack.bannerUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Box(Modifier.fillMaxSize().background(NxMedia.scrim.copy(alpha = 0.72f * fold.share)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to NxMedia.scrim.copy(alpha = 0.82f))))
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = size.edge, vertical = if (size.low) 12.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (size.low) 12.dp else 18.dp),
            ) {
                Picture(pack.iconUrl, pack.name, Modifier.size(lerp(if (size.small) 56.dp else 88.dp, 40.dp, fold.share)).clip(NxShapes.mark))
                NxText(
                    pack.name,
                    Modifier.weight(1f, fill = size.low),
                    fontFamily = familyForText(pack.name),
                    fontSize = lerp(if (size.narrow) 26.sp else if (size.short) 34.sp else 46.sp, if (size.narrow) 18.sp else 24.sp, fold.share),
                    fontWeight = FontWeight.Bold,
                    color = NxMedia.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PendingUpdateBadge(pack.id)
                if (size.low) actions(false)
            }
        }
        if (!size.low) {
            Box(Modifier.fillMaxWidth()) {
                // Low in the picture, which the band goes on from, and above the frame a banner may have.
                PackColours(pack.id, pack.bannerUrl.takeIf { video == null }, Modifier.matchParentSize(), BiasAlignment(0f, 0.5f))
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(NxMedia.scrim.copy(alpha = 0.8f), NxMedia.scrim.copy(alpha = 0.62f)))))
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = size.edge, vertical = if (size.small) 12.dp else 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (size.small) 24.dp else 36.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    // The least of the facts is left out before one of them stands alone on a line of its own.
                    maxLines = if (size.narrow) 2 else 1,
                ) {
                    if (size.alone) BigLaunch(launchControl, Modifier.fillMaxWidth(), side)
                    Row(if (size.narrow && !size.alone) Modifier.fillMaxWidth() else Modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) { actions(size.narrow) }
                    PackFacts(
                        lastPlayedEpochSecond = pack.lastPlayedEpochSecond,
                        playtimeSeconds = pack.playtimeSeconds,
                        gameVersion = pack.gameVersion,
                        loader = pack.loader,
                        loaderVersion = pack.loaderVersion,
                        packVersion = pack.packVersion,
                        origin = PackOrigin(pack.source.origin),
                        small = size.small,
                    )
                }
            }
        }
    }
}

/**
 * A looping, silent video behind the hero, with no controls: the media module's video widget drawn by its kind. Where
 * no media module brought it, nothing is drawn and the art under it stays.
 */
@Composable
private fun BannerVideo(url: String, modifier: Modifier) {
    val descriptor = LocalWidgetRegistry.current[MediaWidgets.Video] ?: return
    val banner = remember(url) {
        videoWidget("pack.page.banner", VideoEmbed(url = url, autoPlay = true, loop = true, sound = false, controls = false, fill = true))
    }
    Box(modifier) { descriptor.Render(banner) }
}
