package dev.hivens.pack.page.card

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.MediaWidgets
import dev.hivens.media.api.VideoEmbed
import dev.hivens.media.api.VideoShow
import dev.hivens.media.api.isVideoUrl
import dev.hivens.media.api.videoWidget
import dev.hivens.pack.page.api.PackPageKeys
import dev.hivens.pack.page.api.PackPageView
import dev.hivens.pack.page.api.PackPageWidgets
import dev.hivens.pack.ui.kit.decorativePair
import dev.hivens.pack.ui.kit.lastPlayedLabel
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.pack.ui.kit.originColor
import dev.hivens.pack.ui.kit.playtimeLabel
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.pack.ui.kit.sourceName
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackUpdateView
import dev.hivens.packs.api.PackView
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.pages.api.PagesKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.effects.pixelArtBackground
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.NxSteadyText
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.nx.PlayButton
import dev.hivens.ui.nx.PlayGround
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.model.Widget

/** The page as a card with the pack's banner, the names of the sections on a plate under it, and the section on a plate of its own. */
@Widget(id = "pack.page.card", enter = "none", removable = false)
@Composable
fun PackPageCardWidget() {
    val page = rememberScopedSource(PackPageKeys.Page).valueOrNull() ?: return
    val pack = rememberScopedSource(PackKeys.Library).valueOrNull()?.firstOrNull { it.id == page.pack } ?: return
    val registry = LocalWidgetRegistry.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A low window, a phone on its side, has to leave the section room under the card.
        val low = maxHeight < LOW_WINDOW
        Column(Modifier.fillMaxSize()) {
            Hero(pack, compact = low)
            if (page.noted) Box(Modifier.padding(start = EDGE, end = EDGE, top = 8.dp)) { registry[PackPageWidgets.Note]?.Render(PackPageWidgets.instance(PackPageWidgets.Note)) }
            SectionPills(page)
            NxSurface(SurfaceKind.Panel, Modifier.fillMaxSize().padding(start = EDGE, end = EDGE, top = 4.dp, bottom = EDGE), shape = NxShapes.card) {
                Box(Modifier.fillMaxSize().padding(start = 8.dp, top = 8.dp, end = 8.dp)) { registry[PackPageWidgets.Section]?.Render(PackPageWidgets.instance(PackPageWidgets.Section)) }
            }
        }
    }
}

/** The banner as a card: the ways into the pack at its top, and its picture, name, facts and launch along its foot. */
@Composable
private fun Hero(pack: PackView, compact: Boolean) {
    val s = strings(PackPageCardModule.ID)
    val openSettings = rememberScopedCommand(PackPageKeys.OpenSettings)
    val openFolder = rememberScopedCommand(PackKeys.OpenFolder)
    val launch = rememberLaunchControl(pack, rememberScopedSource(AccountKeys.Session).valueOrNull())
    val banner = pack.bannerUrl
    val video = banner?.takeIf(::isVideoUrl)
    val showOverWindow = rememberScopedCommand(MediaKeys.ShowVideo)
    val (a, b) = decorativePair(pack.id)
    Box(Modifier.fillMaxWidth().padding(start = EDGE, top = 8.dp, end = EDGE).height(if (compact) 88.dp else 196.dp).clip(NxShapes.card)) {
        Box(Modifier.fillMaxSize().pixelArtBackground(pack.id, a, b))
        when {
            video != null -> BannerVideo(video, Modifier.fillMaxSize())
            banner != null -> AsyncImage(banner, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(NxMedia.scrim.copy(alpha = if (banner != null) 0.5f else 0.4f)))

        val actions: @Composable () -> Unit = {
            Row {
                if (video != null && showOverWindow != null) HeroAction(NxIcon.OpenInFull, s.text("packPageCardFullscreen")) { showOverWindow(VideoShow(video)) }
                HeroAction(NxIcon.FolderOpen, s.text("packPageCardFolder")) { openFolder?.invoke(pack.id) }
                HeroAction(NxIcon.Settings, s.text("packPageCardSettings")) { openSettings?.invoke(Unit) }
            }
        }
        // As the card narrows it gives up the hours, then the source, and the launch becomes its sign alone.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = maxWidth
            // Beside the name on a phone held upright, the launch left the name four letters wide, so it joins the top row.
            val playOnTop = !compact && width < PLAY_ON_TOP
            val play: @Composable () -> Unit = {
                PlayButton(launch.label, launch.onClick, icon = launch.icon, tone = launch.tone, progress = launch.progress, ground = PlayGround.Media, iconOnly = width < 500.dp)
            }
            if (!compact) Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically,
            ) {
                actions()
                if (playOnTop) play()
            }
            val side = if (playOnTop) 16.dp else 24.dp
            Row(
                Modifier.fillMaxSize().then(if (compact) Modifier.padding(horizontal = 12.dp, vertical = 8.dp) else Modifier.padding(start = side, end = side, top = 52.dp, bottom = 20.dp)),
                verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
            ) {
                Picture(pack.iconUrl, pack.name, Modifier.size(if (compact) 56.dp else 72.dp).clip(NxShapes.mark))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
                    NxText(
                        pack.name,
                        fontFamily = familyForText(pack.name),
                        style = if (compact) NxType.titleMedium else if (playOnTop) NxType.titleLarge else NxType.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = NxMedia.ink,
                        maxLines = if (compact) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Facts(pack, source = width >= 460.dp, playtime = width >= 560.dp, lines = if (compact) 1 else 2)
                }
                if (compact) actions()
                if (!playOnTop) play()
            }
        }
    }
}

/** What is known of the pack as chips. They wrap rather than narrow: narrowed, a chip broke its words letter by letter. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Facts(pack: PackView, source: Boolean, playtime: Boolean, lines: Int) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    itemVerticalAlignment = Alignment.CenterVertically, maxLines = lines,
) {
    if (source) PackOrigin(pack.source.origin).let { FilledChip(sourceName(it), originColor(it).copy(alpha = 0.9f)) }
    pack.gameVersion?.let { Chip(onMinecraft(pack.loader?.let { id -> if (id.equals("vanilla", ignoreCase = true)) null else loaderLabel(id) }, it)) }
    pack.packVersion?.takeIf { it.isNotBlank() }?.let { Chip("v${it.removePrefix("v")}") }
    PendingUpdate(pack.id)
    if (playtime) playtimeLabel(pack.playtimeSeconds)?.let { Chip(it) }
    Chip(lastPlayedLabel(pack.lastPlayedEpochSecond))
}

/** The name of the loader and the version of the game, or the version alone for a pack with no loader. */
internal fun onMinecraft(loader: String?, version: String): String =
    listOfNotNull(loader?.takeIf { it.isNotBlank() }, version).joinToString(" ")

/** The build move waiting on the pack, which leads to its builds. */
@Composable
private fun PendingUpdate(packId: String) {
    val pending = rememberScopedSource(PackKeys.Updates).valueOrNull()?.get(packId) as? PackUpdateView.Pending ?: return
    val show = rememberScopedCommand(PagesKeys.Show)
    val s = strings(PackPageCardModule.ID)
    if (pending.direction == UpdateDirection.Older) FilledChip(s.text("packPageCardRollback"), NxColor.status(Status.Warning)) { show?.invoke(PackVersionsPage.show(packId)) }
    else FilledChip(s.text("packPageCardUpdate"), NxColor.lead()) { show?.invoke(PackVersionsPage.show(packId)) }
}

@Composable
private fun Chip(text: String) = Box(Modifier.clip(NxShapes.tooltip).background(NxMedia.scrim.copy(alpha = 0.4f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
    NxText(text, style = NxType.labelSmall, color = NxMedia.ink.copy(alpha = 0.9f), maxLines = 1)
}

@Composable
private fun FilledChip(text: String, fill: Color, onClick: (() -> Unit)? = null) =
    Box(Modifier.clip(NxShapes.tooltip).background(fill).then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(horizontal = 8.dp, vertical = 3.dp)) {
        NxText(text, style = NxType.labelSmall, fontWeight = FontWeight.Bold, color = NxColor.on(fill), maxLines = 1)
    }

/** It opens the settings and the video over the window, so it marks itself for the focus to come back to. */
@Composable
private fun HeroAction(icon: IconKey, name: String, onClick: () -> Unit) =
    IconButton(onClick = onClick, modifier = Modifier.layerTrigger()) { Symbol(icon, contentDescription = name, tint = NxMedia.ink) }

/** A looping, silent video behind the card, by the media module's widget. Nothing where no module brings it, and the art under it stays. */
@Composable
private fun BannerVideo(url: String, modifier: Modifier) {
    val player = LocalWidgetRegistry.current[MediaWidgets.Video] ?: return
    val banner = remember(url) { videoWidget("pack.page.card.banner", VideoEmbed(url = url, autoPlay = true, loop = true, sound = false, controls = false, fill = true)) }
    Box(modifier) { player.Render(banner) }
}

/** The names of the sections from the left, on a plate no wider than they are, and on a second line where they do not fit one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionPills(page: PackPageView) {
    val show = rememberScopedCommand(PackPageKeys.ShowSection)
    NxSurface(SurfaceKind.Panel, Modifier.padding(horizontal = EDGE, vertical = 8.dp), shape = NxShapes.card) {
        FlowRow(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            page.sections.forEach { section ->
                val active = section.id == page.shown
                val fill = if (active) NxColor.lead() else NxColor.wash(NxInk.quiet, 0.12f)
                OnFill(fill) {
                    val tint = if (active) NxColor.on(fill) else NxInk.quiet
                    Row(
                        Modifier.clip(NxShapes.control).background(fill).clickable { show?.invoke(section.id) }.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Symbol(IconKey.named(section.icon), contentDescription = null, tint = tint, size = 16.dp)
                        // Steady: the name on screen is bold and so wider, and the row would move under the pointer at each press.
                        NxSteadyText(strings(section.module).text(section.label), weight = if (active) FontWeight.Bold else FontWeight.Normal, style = NxType.labelLarge, color = tint, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** From the edges of the page to its plates. */
private val EDGE = 16.dp

/** Below this height the card gives up its banner. */
private val LOW_WINDOW = 480.dp
private val PLAY_ON_TOP = 420.dp
