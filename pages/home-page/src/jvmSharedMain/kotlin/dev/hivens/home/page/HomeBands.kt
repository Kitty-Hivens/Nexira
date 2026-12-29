package dev.hivens.home.page

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.app.information.api.AppInformation
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsKeys
import dev.hivens.news.api.NewsOrder
import dev.hivens.news.api.NewsRequest
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pack.ui.kit.NameCover
import dev.hivens.pack.ui.kit.coverSeed
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.packs.api.LaunchIntoRequest
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackUpdateView
import dev.hivens.packs.api.PackView
import dev.hivens.packs.api.UpdateDirection
import dev.hivens.pages.api.PagesKeys
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.update.api.UpdateKeys
import dev.hivens.system.api.SystemKeys
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.worlds.api.Shelf
import dev.hivens.worlds.api.WorldsKeys
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Base64

/**
 * The worlds and the servers of the pack on stage. Not there for a pack with neither. A press starts the pack right there,
 * and opens its page where its version of the game cannot be started into the place.
 */
@Widget(id = "home.places", enter = "rise", displayName = "widget.home.places", minWidth = 320, minHeight = 160, maxHeight = AS_TALL_AS_IT_IS, needs = ["nav.show", "packs.library", HomeKeys.PICKED_ID, WorldsKeys.PACKS_ID, WorldsKeys.READ_ID])
@Composable
fun HomePlaces(instance: WidgetInstance) {
    val pack = rememberPickedPack() ?: return
    val read = rememberScopedCommand(WorldsKeys.Read) ?: return
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    val s = strings(HomePageModule.ID)
    LaunchedEffect(pack.id) { read(pack.id) }
    val held = rememberScopedSource(WorldsKeys.Packs).valueOrNull()?.get(pack.id) ?: return
    val worlds = (held.worlds as? Shelf.Read)?.items.orEmpty().filter { it.readable }
    val servers = (held.servers as? Shelf.Read)?.items.orEmpty()
    if (worlds.isEmpty() && servers.isEmpty()) return
    val open = { show(PackPage.show(pack.id)) }
    val control = rememberLaunchControl(pack, rememberScopedSource(AccountKeys.Session).valueOrNull())
    val launch = rememberScopedSource(PackKeys.Launches).valueOrNull()?.get(pack.id)
    val launchInto = rememberScopedCommand(PackKeys.LaunchInto)
    val into = rememberScopedSource(PackKeys.LaunchTargets).valueOrNull()?.get(pack.id)
    fun start(target: LaunchTarget, possible: Boolean): CardStart? =
        if (possible && launchInto != null) cardStart(control, launch, s) { launchInto(LaunchIntoRequest(pack.id, target)) } else null
    Band(s.text("homePlacesTitle"), worlds.size + servers.size, first = pack.id) { whole ->
        items(worlds, key = { "world:${it.folder}" }) { world ->
            TwoToneCard(world.name, whole, open, start = start(LaunchTarget.World(world.folder), into?.world == true), picture = {
                val icon = world.icon
                if (icon == null) Symbol(NxIcon.Public, contentDescription = null, tint = NxInk.quiet, size = 30.dp) else AsyncImage(File(icon), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }) {
                world.gameVersion?.let { Strong(it) }
                Quiet(world.lastPlayedEpochMillis?.let { s.day(it / 1000) }.orEmpty())
            }
        }
        items(servers) { server ->
            val icon = remember(server.icon) { server.icon?.let { runCatching { Base64.getMimeDecoder().decode(it) }.getOrNull() } }
            TwoToneCard(server.name, whole, open, start = start(LaunchTarget.Server(server.address), into?.server == true && server.address.isNotBlank()), picture = {
                if (icon == null) Symbol(NxIcon.Computer, contentDescription = null, tint = NxInk.quiet, size = 30.dp) else AsyncImage(icon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }) { Quiet(server.address) }
        }
    }
}

/** What is new, of every channel at once: the packs a person has, the game, and whatever else a module brings. */
@Widget(id = "home.news", enter = "rise", displayName = "widget.home.news", minWidth = 320, minHeight = 200, maxHeight = AS_TALL_AS_IT_IS, needs = ["nav.show", "packs.library", NewsKeys.CHANNELS_ID, NewsKeys.ASK_ID])
@Composable
fun HomeNews(instance: WidgetInstance) {
    // A channel whose entries have no date has no place among the others.
    val channels = rememberScopedSource(NewsKeys.Channels).valueOrNull()?.filter { it.configured && it.order == NewsOrder.Newest } ?: return
    val ask = rememberScopedCommand(NewsKeys.Ask) ?: return
    val show = rememberScopedCommand(PagesKeys.Show)
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val packs = rememberScopedSource(PackKeys.Library).valueOrNull().orEmpty()
    val s = strings(HomePageModule.ID)
    val ids = channels.map { it.id }
    LaunchedEffect(ids) { ids.forEach { ask(NewsRequest.Open(it)) } }
    val entries = remember(channels) { newsBand(channels) }
    if (entries.isEmpty()) return
    Band(s.text("homeNewsTitle"), first = entries.first().second.id) { whole ->
        items(entries, key = { (channel, entry) -> "${channel.id}/${entry.id}" }) { (channel, entry) ->
            val pack = entry.packId?.let { id -> packs.firstOrNull { it.id == id } }
            PictureCard(
                picture = pack?.bannerUrl ?: entry.imageUrl ?: entry.thumbnailUrl,
                title = entry.title,
                whole = whole,
                text = entry.text,
                foot = "${s.day(entry.dateEpochSeconds)}  ·  ${strings(channel.module).text(channel.label)}",
                onClick = if (pack != null) show?.let { open -> { open(PackVersionsPage.show(pack.id)) } } else entry.url?.let { url -> openUrl?.let { open -> { open(url) } } },
                stand = { if (pack != null) NameCover(coverSeed(pack), pack.name, 220.dp) },
            )
        }
    }
}

/**
 * The entries of [channels] as one band, the newest first. A channel that says the same thing again and again, the results
 * of a vote each month, says it once: of entries whose titles differ in the last word alone the newest stays. A number for
 * a last word is a version, and each of those is news of its own.
 */
internal fun newsBand(channels: List<NewsChannel>): List<Pair<NewsChannel, NewsItem>> = channels
    .flatMap { channel ->
        channel.items.filter { it.dateEpochSeconds > 0 }.sortedByDescending { it.dateEpochSeconds }.distinctBy { entry ->
            val last = entry.title.substringAfterLast(' ', "")
            if (last.isEmpty() || last.any(Char::isDigit)) entry.id else entry.title.dropLast(last.length)
        }.map { channel to it }
    }
    .sortedByDescending { (_, entry) -> entry.dateEpochSeconds }
    .take(NEWS)

/** As many as somebody scrolls through. */
private const val NEWS = 24

/** What moved since the last look: a new launcher, and the packs with a build waiting or just taken. */
@Widget(id = "home.updates", enter = "rise", displayName = "widget.home.updates", minWidth = 320, minHeight = 160, maxHeight = AS_TALL_AS_IT_IS, needs = ["nav.show", "packs.library", "packs.updates"])
@Composable
fun HomeUpdates(instance: WidgetInstance) {
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    val packs = rememberScopedSource(PackKeys.Library).valueOrNull() ?: return
    val statuses = rememberScopedSource(PackKeys.Updates).valueOrNull() ?: return
    val launcher = rememberScopedSource(UpdateKeys.State).valueOrNull()?.takeIf { isNews(it.phase) }?.target
    val showUpdate = rememberScopedAction(UpdateKeys.ShowDetails)
    val s = strings(HomePageModule.ID)
    val news = remember(packs, statuses) { packNews(packs, statuses) }
    if (launcher == null && news.isEmpty()) return
    Band(s.text("homeUpdatesTitle"), news.size + if (launcher == null) 0 else 1) { whole ->
        if (launcher != null) item {
            TwoToneCard(AppInformation.found.name, whole, { showUpdate?.invoke() }, picture = { Symbol(NxIcon.FiberNew, contentDescription = null, tint = NxColor.lead(), size = 32.dp) }) {
                Strong("v$launcher")
                Quiet(s.text("homeWhatsNewLauncherHint"))
            }
        }
        items(news, key = { it.first.id }) { (pack, status) ->
            TwoToneCard(pack.name, whole, { show(PackVersionsPage.show(pack.id)) }, picture = { Picture(pack.iconUrl, pack.name, Modifier.fillMaxSize()) }) {
                Quiet(
                    when (status) {
                        is PackUpdateView.Pending -> s.text(if (status.direction == UpdateDirection.Older) "homeWhatsNewPackRollback" else "homeWhatsNewPackReady", status.toVersion)
                        is PackUpdateView.Updated -> s.text("homeWhatsNewPackUpdated", status.toVersion)
                        else -> ""
                    },
                )
            }
        }
    }
}

/** The pack on stage: the one picked, or the one played last. */
@Composable
private fun rememberPickedPack(): PackView? {
    val all = rememberScopedSource(PackKeys.Library).valueOrNull() ?: return null
    val picked = rememberScopedSource(HomeKeys.Picked).valueOrNull()
    return remember(all, picked) { all.firstOrNull { it.id == picked } ?: all.minWithOrNull(RecentFirst) }
}

private fun Strings.day(epochSeconds: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(epochSeconds))
