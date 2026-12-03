package dev.hivens.pack.page.worlds

import dev.hivens.pack.page.PackPageModule
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.FilterQuality
import coil3.compose.AsyncImage
import dev.hivens.core.data.GameMode
import dev.hivens.core.data.MultiplayerServerEntry
import dev.hivens.core.data.WorldEntry
import dev.hivens.i18n.api.Strings
import dev.hivens.launcher.instance.ServersDatReader
import dev.hivens.launcher.instance.WorldScanner
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.CenteredProgress
import dev.hivens.ui.nx.NxSectionHeader
import dev.hivens.ui.nx.NxSwap
import dev.hivens.ui.nx.RetryStateBlock
import dev.hivens.ui.surface.NxCard
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.familyForText
import java.io.File
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.hivens.ui.theme.NxInk

/**
 * Library PackDetail Worlds tab. Two stacked sections:
 *  - Local worlds scanned from `<instanceDir>/saves/` (cards with
 *    icon.png thumbnail, name, dimensions, last-played, MC version).
 *  - Multiplayer server history from `<instanceDir>/servers.dat`
 *    (player's vanilla "Add Server" list, base64 icons decoded).
 *
 * Read-only inspection. No delete / rename / launch-directly actions
 * in this pass; those land in a follow-up once we agree on what the
 * Library "open this world" flow even looks like (vanilla MC opens
 * the singleplayer world picker, not a specific world by path).
 */
@Composable
fun WorldsTabPane(instanceDir: Path, modifier: Modifier = Modifier) {
    val s = strings(PackPageModule.ID)

    var state by remember(instanceDir) { mutableStateOf<WorldsState>(WorldsState.Loading) }
    var retryTick by remember(instanceDir) { mutableIntStateOf(0) }

    // Off-thread scan: a corrupt servers.dat / malformed NBT / permission error
    // throws, so a bare assignment would leave the pane on an endless spinner.
    LaunchedEffect(instanceDir, retryTick) {
        state = WorldsState.Loading
        state = runCatching {
            withContext(Dispatchers.IO) {
                WorldsState.Loaded(
                    worlds  = WorldScanner().scan(instanceDir),
                    servers = ServersDatReader().read(instanceDir),
                )
            }
        }.getOrElse { WorldsState.Error }
    }

    // One panel under the whole tab, as the Logs tab has, from the first frame: the
    // section headings are text and need something under them, and a panel that
    // only arrived with the scan left a frame of bare wallpaper and then a jump.
    // What is on it changes by a fade, so the scan landing is not a second jump.
    NxSurface(SurfaceKind.Panel, modifier = modifier.fillMaxSize()) {
        NxSwap(target = state, label = "worldsState") { st ->
            when (st) {
                WorldsState.Loading -> CenteredProgress(Modifier.fillMaxSize())
                WorldsState.Error -> RetryStateBlock(
                    title      = s.text("worldsTabErrorTitle"),
                    message    = s.text("worldsTabErrorMessage"),
                    retryLabel = s.text("contentTabRetry"),
                    onRetry    = { retryTick++ },
                    modifier   = Modifier.fillMaxSize(),
                )
                is WorldsState.Loaded -> WorldsList(worlds = st.worlds, servers = st.servers)
            }
        }
    }
}

private sealed interface WorldsState {
    data object Loading : WorldsState
    data object Error : WorldsState
    data class Loaded(
        val worlds: List<WorldEntry>,
        val servers: List<MultiplayerServerEntry>,
    ) : WorldsState
}

@Composable
private fun WorldsList(
    worlds: List<WorldEntry>,
    servers: List<MultiplayerServerEntry>,
) {
    val s = strings(PackPageModule.ID)
    LazyColumn(
        modifier            = Modifier.fillMaxSize(),
        contentPadding      = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { NxSectionHeader(text = s.text("worldsTabLocalSection", worlds.size)) }
        if (worlds.isEmpty()) {
            item { EmptyHint(text = s.text("worldsTabLocalEmpty")) }
        } else {
            items(items = worlds, key = { it.dirName }) { w -> WorldCard(world = w) }
        }

        item { Spacer(Modifier.height(4.dp)) }

        item { NxSectionHeader(text = s.text("worldsTabServersSection", servers.size)) }
        if (servers.isEmpty()) {
            item { EmptyHint(text = s.text("worldsTabServersEmpty")) }
        } else {
            // Keyed on position, because a server list has no identity of its own:
            // Minecraft lets the same address be added twice, a blank name falls back
            // to the address, and the concatenation had no separator either -- all
            // three produce a duplicate key, which LazyColumn throws on. The file is
            // an ordered list and is re-read whole, so the index is the identity.
            items(count = servers.size, key = { it }) { i -> ServerCard(entry = servers[i]) }
        }

    }
}

@Composable
private fun EmptyHint(text: String) {
    NxSurface(SurfaceKind.Panel, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier         = Modifier.fillMaxWidth().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            NxText(
                text  = text,
                style = NxType.bodySmall,
                color = NxInk.quiet,
            )
        }
    }
}

@Composable
private fun WorldCard(world: WorldEntry) {
    val s = strings(PackPageModule.ID)
    NxCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier              = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WorldThumb(iconPath = world.iconPath)

            // Minecraft's own world-list layout: icon, name, then two muted lines
            // (folder + last-played date, game mode + version) instead of a row of
            // accent chips -- "Overworld" sat on nearly every world and read as noise.
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                NxText(
                    text       = world.displayName,
                    fontFamily = familyForText(world.displayName),
                    style      = NxType.bodyLarge,
                    color      = NxInk.main,
                    fontWeight = FontWeight.SemiBold,
                    maxLines   = 1,
                    overflow   = TextOverflow.Ellipsis,
                )
                NxText(
                    text     = worldSubtitle(world),
                    style    = NxType.labelSmall,
                    color    = NxInk.quiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val info = worldInfoLine(world, s)
                if (info.isNotBlank()) {
                    NxText(
                        text     = info,
                        style    = NxType.labelSmall,
                        color    = NxInk.quiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun WorldThumb(iconPath: String?) {
    NxSurface(
        kind          = SurfaceKind.Field,
        modifier      = Modifier.size(56.dp),
        shape         = RoundedCornerShape(8.dp),
        borderWidthDp = 0f,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (iconPath != null) {
                AsyncImage(
                    model              = File(iconPath),
                    contentDescription = null,
                    modifier           = Modifier.size(56.dp),
                    filterQuality      = FilterQuality.None,
                )
            } else {
                Symbol(icon = NxIcon.Public,
                    contentDescription = null,
                    tint               = NxInk.quiet,
                    modifier           = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun ServerCard(entry: MultiplayerServerEntry) {
    val s = strings(PackPageModule.ID)
    NxCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier              = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ServerThumb(iconBase64 = entry.iconBase64)

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NxText(
                        text       = entry.name,
                        style      = NxType.bodyLarge,
                        color      = NxInk.main,
                        fontWeight = FontWeight.SemiBold,
                        maxLines   = 1,
                        overflow   = TextOverflow.Ellipsis,
                    )
                    if (entry.hidden) {
                        Symbol(icon = NxIcon.VisibilityOff,
                            contentDescription = s.text("worldsTabServerHiddenLabel"),
                            tint               = NxInk.quiet,
                            modifier           = Modifier.size(14.dp),
                        )
                    }
                }
                NxText(
                    text  = entry.ip,
                    style = NxType.labelSmall,
                    color = NxInk.quiet,
                )
            }
        }
    }
}

@Composable
private fun ServerThumb(iconBase64: String?) {
    val bytes = remember(iconBase64) {
        if (iconBase64.isNullOrBlank()) null
        else runCatching { Base64.getDecoder().decode(iconBase64) }.getOrNull()
    }
    NxSurface(
        kind          = SurfaceKind.Field,
        modifier      = Modifier.size(48.dp),
        shape         = RoundedCornerShape(8.dp),
        borderWidthDp = 0f,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (bytes != null) {
                AsyncImage(
                    model              = bytes,
                    contentDescription = null,
                    modifier           = Modifier.size(48.dp),
                    filterQuality      = FilterQuality.None,
                )
            } else {
                Symbol(icon = NxIcon.Computer,
                    contentDescription = null,
                    tint               = NxInk.quiet,
                    modifier           = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** Second line, MC-style: "<folder>  ·  <last-played date>" (date omitted if unknown). */
private fun worldSubtitle(world: WorldEntry): String {
    val date = world.lastPlayedEpochMs
        .takeIf { it > 0L }
        ?.let { WORLD_DATE_FMT.format(Instant.ofEpochMilli(it)) }
    return listOfNotNull(world.dirName, date).joinToString("  ·  ")
}

/** Third line, MC-style: "<game mode>  ·  <version>" (each part dropped when absent). */
private fun worldInfoLine(world: WorldEntry, s: Strings): String =
    listOfNotNull(world.gameMode?.let { gameModeLabel(it, s) }, world.mcVersion)
        .joinToString("  ·  ")

private val WORLD_DATE_FMT: DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())

private fun gameModeLabel(mode: GameMode, s: Strings): String = when (mode) {
    GameMode.Survival  -> s.text("worldsTabGameSurvival")
    GameMode.Creative  -> s.text("worldsTabGameCreative")
    GameMode.Adventure -> s.text("worldsTabGameAdventure")
    GameMode.Spectator -> s.text("worldsTabGameSpectator")
    GameMode.Unknown   -> s.text("worldsTabGameUnknown")
}
