package dev.hivens.library.page

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.i18n.api.strings
import dev.hivens.pack.ui.kit.LaunchControl
import dev.hivens.pack.ui.kit.NameCover
import dev.hivens.pack.ui.kit.PendingUpdateBadge
import dev.hivens.pack.ui.kit.SourceBadge
import dev.hivens.pack.ui.kit.lastPlayedLabel
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.pack.ui.kit.rememberPackArt
import dev.hivens.pack.ui.kit.rememberPackDeleteBlock
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.packs.api.PackView
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxKebabButton
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.nx.NxMetaChip
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.Status
import dev.hivens.ui.theme.familyForText
import kotlin.math.roundToInt

/** How tall a tile of [width] is: its picture and the plate under it. */
fun tileHeight(width: Dp): Dp = width * 9f / 16f + PLATE

/**
 * One pack: its cover with where it comes from and what is going on with it, and under that its name, what it runs on
 * and its launch. A press anywhere else opens its page.
 */
@Composable
fun PackTile(
    pack: PackView,
    control: LaunchControl,
    width: Dp,
    height: Dp,
    onOpen: () -> Unit,
    onOpenFolder: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val art = rememberPackArt(pack)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val launch = rememberScopedSource(PackKeys.Launches).valueOrNull()?.get(pack.id)
    Column(Modifier.size(width, height).clip(NxShapes.card).hoverable(interaction).clickable(interactionSource = interaction, indication = null, onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            val banner = art.bannerUrl
            if (banner == null) NameCover(pack.id, pack.name, height * 0.7f) else Picture(banner, Modifier.fillMaxSize()) { NameCover(pack.id, pack.name, height * 0.7f) }
            // Dark where the marks and the menu are, and nowhere else.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to NxMedia.scrim.copy(alpha = 0.55f), 0.4f to Color.Transparent)))
            Row(Modifier.align(Alignment.TopStart).padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SourceBadge(pack.source.origin)
                pack.packVersion?.takeIf { it.isNotBlank() }?.let { NxMetaChip(it, modifier = Modifier.widthIn(max = VERSION_MAX), tone = NxMetaChipTone.OnMedia) }
                if (pack.forkedFrom != null) NxMetaChip("fork", tone = NxMetaChipTone.OnMediaAccent)
                // The launch owns the place while one is in flight.
                if (launch == null) PendingUpdateBadge(pack.id) else LaunchStatus(launch)
            }
            PackMenu(pack, onOpenFolder, onDelete, Modifier.align(Alignment.TopEnd).padding(2.dp))
        }
        Row(
            Modifier.fillMaxWidth().height(PLATE).background(NxColor.wash(NxInk.main, if (hovered) 0.16f else 0.1f)).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Picture(art.iconUrl, pack.name, Modifier.size(44.dp).clip(NxShapes.mark))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                NxText(pack.name, fontFamily = familyForText(pack.name), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = NxInk.main, maxLines = 1, overflow = TextOverflow.Ellipsis)
                NxText(runsOn(pack), fontSize = 13.sp, color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TileLaunch(control, hovered)
        }
    }
}

/** When it was played and what it runs on. */
@Composable
private fun runsOn(pack: PackView): String = listOfNotNull(
    lastPlayedLabel(pack.lastPlayedEpochSecond),
    listOfNotNull(pack.loader?.takeIf { pack.loaderId != VANILLA }?.let { loaderLabel(it) }, pack.gameVersion).joinToString(" ").ifBlank { null },
).joinToString("  ·  ")

/** The pack's launch, quiet until the pointer is on the tile: a wall of them in the lead colour would be all there is to see. */
@Composable
private fun TileLaunch(control: LaunchControl, hovered: Boolean) {
    val lit = hovered && control.actionable
    val fill = if (lit) NxColor.lead() else NxColor.wash(NxInk.main, 0.12f)
    Box(
        Modifier.size(44.dp).clip(NxShapes.control).background(fill).clickable(enabled = control.actionable, onClick = control.onClick),
        contentAlignment = Alignment.Center,
    ) {
        Symbol(control.icon, contentDescription = control.label, tint = if (lit) NxColor.on(fill) else NxInk.main.copy(alpha = if (control.actionable) 1f else 0.5f), size = 24.dp, fill = 1f)
    }
}

@Composable
private fun PackMenu(pack: PackView, onOpenFolder: (() -> Unit)?, onDelete: () -> Unit, modifier: Modifier) {
    val s = strings(LibraryPageModule.ID)
    val deleteBlock = rememberPackDeleteBlock(pack.id)
    NxKebabButton(contentDescription = s.text("packCardMore"), modifier = modifier, tint = NxMedia.ink) { dismiss ->
        if (onOpenFolder != null) NxMenuItem(label = s.text("serverSettingsOpenFolder"), icon = NxIcon.FolderOpen, onClick = { dismiss(); onOpenFolder() })
        NxMenuItem(
            label = s.text("editorDelete"),
            icon = NxIcon.Delete,
            destructive = true,
            hint = deleteBlock,
            enabled = deleteBlock == null,
            onClick = { dismiss(); onDelete() },
        )
    }
}

/** Where a launch of this pack stands, so it shows on the pack and not in a passing notice alone. */
@Composable
private fun LaunchStatus(launch: PackLaunch) {
    val s = strings(LibraryPageModule.ID)
    val (dot, label) = when (launch) {
        PackLaunch.Preparing -> NxColor.status(Status.Info) to s.text("launchPreparing")
        is PackLaunch.Downloading ->
            NxColor.status(Status.Info) to (launch.progress?.let { "${(it * 100).roundToInt()}%" } ?: s.text("launchDownloading").removeSuffix(":"))
        PackLaunch.Running -> NxColor.status(Status.Success) to s.text("launchRunning")
        PackLaunch.Stopping -> NxColor.status(Status.Info) to s.text("launchStopping")
        PackLaunch.Failed -> NxColor.status(Status.Error) to s.text("launchFailed")
    }
    NxMetaChip(text = label, tone = NxMetaChipTone.OnMedia, dot = dot)
}

private val PLATE = 72.dp

/** How much of a cover a build may take to name itself. Some sources name theirs with a whole line. */
private val VERSION_MAX = 120.dp
