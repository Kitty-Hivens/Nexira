package dev.hivens.library.page

import dev.hivens.pack.ui.kit.PendingUpdateBadge
import dev.hivens.pack.ui.kit.lastPlayedLabel
import dev.hivens.pack.ui.kit.rememberPackArt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import dev.hivens.pack.versions.page.api.PackVersionsPage
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.packs.api.PackUpdateView
import dev.hivens.packs.api.PackView
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pack.ui.kit.SourceBadge
import dev.hivens.pack.ui.kit.rememberPackDeleteBlock
import dev.hivens.ui.effects.pixelArtBackground
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.InitialsAvatar
import dev.hivens.ui.nx.NxKebabButton
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.nx.NxMetaChip
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.pack.ui.kit.Dimens
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status
import dev.hivens.pack.ui.kit.decorativePair
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

/**
 * One Library row. Same three-layer background as the Browse card: a
 * deterministic pixel-art fill (so an art-less instance is never a flat
 * gradient), the [PackView.bannerUrl] image on top when the install
 * captured one (transparent while loading / on failure, art shows through),
 * then a dark scrim. Avatar + title + metadata chips overlay it, quick actions
 * on the right. Whole card click-routes to the pack's page; the explicit
 * Play / Settings / Overflow buttons short-circuit common actions without the
 * detail hop.
 *
 * Source-badge is the small chip next to the title; it differentiates cards
 * by source at a glance, so one list can hold every source instead of
 * splitting per origin, and says so where a pack's source is not loaded.
 */
@Composable
fun PackCard(
    instance: PackView,
    onOpenDetail: () -> Unit,
    onOpenFolder: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = strings(LibraryPageModule.ID)
    val (hueA, hueB) = decorativePair(instance.id)
    val art = rememberPackArt(instance)
    PuppetClick("library.pack.${instance.id}") { onOpenDetail() }
    val indication = rememberScopedSource(PackKeys.Launches).valueOrNull()?.get(instance.id)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.packCardHeight)
            .clip(NxShapes.card)
            .clickable(onClick = onOpenDetail),
    ) {
        Box(Modifier.fillMaxSize().pixelArtBackground(instance.id, hueA, hueB))
        if (art.bannerUrl != null) {
            AsyncImage(
                model              = art.bannerUrl,
                contentDescription = null,
                contentScale       = ContentScale.Crop,
                modifier           = Modifier.fillMaxSize(),
            )
        }
        Box(Modifier.fillMaxSize().background(NxMedia.scrim.copy(alpha = if (art.bannerUrl != null) 0.45f else 0.32f)))

        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Tight card (right panel open + narrow window): drop the source badge
            // before it eats the title.
            val showBadge = maxWidth >= 380.dp

            Row(
                modifier              = Modifier.fillMaxSize().padding(14.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PackAvatar(iconUrl = art.iconUrl, displayName = instance.name, hue = hueA)

                Column(
                    modifier              = Modifier.weight(1f),
                    verticalArrangement   = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NxText(
                            text       = instance.name,
                            fontFamily = familyForText(instance.name),
                            style      = NxType.titleMedium,
                            color      = NxMedia.ink,
                            fontWeight = FontWeight.SemiBold,
                            maxLines   = 1,
                            overflow   = TextOverflow.Ellipsis,
                            modifier   = Modifier.weight(1f, fill = false),
                        )
                        if (showBadge) SourceBadge(instance.source.origin)
                    }

                    // One line, and a chip is placed at its own width or not at all.
                    // A plain row narrowed its last child to make everything fit, so
                    // a source that publishes long version strings ended the row on a
                    // word chopped in half.
                    //
                    // The cap below is not a yielding: it is a ceiling, so the row is
                    // at most 180 + fork + last-played wide. Narrower than that -- a
                    // small window with the right panel open -- and the last chip is
                    // dropped rather than cut, which is the honest shape but is a
                    // fact going missing with nothing said about it.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                        maxLines              = 1,
                    ) {
                        // Capped, because it is the one chip here with no bound on its
                        // length: a Modrinth pack names a build SNAPSHOT-0.0.0-2026.07.17
                        // and that alone filled the row, pushing "last played" off the
                        // card entirely. Truncated it still says which build; absent, the
                        // other facts say nothing.
                        // A pack with no build of its own, a local one, has no version to
                        // name, and a dash in its place read as a fact rather than as none.
                        instance.source.version?.takeIf { it.isNotBlank() }?.let { version ->
                            NxMetaChip(
                                version,
                                modifier = Modifier.widthIn(max = VERSION_CHIP_MAX),
                                tone = NxMetaChipTone.OnMedia,
                            )
                        }
                        instance.forkedFrom?.let {
                            NxMetaChip("fork", tone = NxMetaChipTone.OnMediaAccent)
                        }
                        LastPlayedChip(instance.lastPlayedEpochSecond)
                    }
                }

                // No Play / Settings on the card: the whole card opens the detail,
                // where launch + every setting live. Card keeps only the overflow
                // (open folder / delete) as out-of-the-way quick actions.
                val deleteBlock = rememberPackDeleteBlock(instance.id)
                NxKebabButton(contentDescription = s.text("packCardMore"), tint = NxMedia.ink) { dismiss ->
                    NxMenuItem(
                        label   = s.text("serverSettingsOpenFolder"),
                        icon    = NxIcon.FolderOpen,
                        onClick = { dismiss(); onOpenFolder() },
                    )
                    NxMenuItem(
                        label       = s.text("editorDelete"),
                        icon        = NxIcon.Delete,
                        destructive = true,
                        hint        = deleteBlock,
                        enabled     = deleteBlock == null,
                        onClick     = { dismiss(); onDelete() },
                    )
                }
            }
        }

        // Launch state for this pack, produced by LaunchDriver -- a corner pill so
        // launching a pack reflects on its card instead of only in a transient toast.
        indication?.let {
            LaunchStatusPill(it, Modifier.align(Alignment.TopEnd).padding(10.dp))
        }
        // Update-available badge from the status hub. The launch pill owns the
        // corner while a launch is in flight; clicking routes straight to the
        // versions screen through the nav mediator.
        if (indication == null) {
            PendingUpdateBadge(instance.id, Modifier.align(Alignment.TopEnd).padding(10.dp))
        }
    }
}

/**
 * How much of the row a version string may take before it yields.
 *
 * Leaves room for the fork mark and for when the pack was last played, which
 * are the two facts a long build name used to push off the card.
 */
private val VERSION_CHIP_MAX = 180.dp

/** Compact launch-state pill overlaid on the card while a launch of this pack is in flight. */
@Composable
private fun LaunchStatusPill(indication: PackLaunch, modifier: Modifier = Modifier) {
    val s = strings(LibraryPageModule.ID)
    val (dotColor, label) = when (indication) {
        PackLaunch.Preparing -> NxColor.status(Status.Info) to s.text("launchPreparing")
        is PackLaunch.Downloading ->
            NxColor.status(Status.Info) to (indication.progress?.let { "${(it * 100).roundToInt()}%" } ?: s.text("launchDownloading").removeSuffix(":"))
        PackLaunch.Running -> NxColor.status(Status.Success) to s.text("launchRunning")
        PackLaunch.Stopping -> NxColor.status(Status.Info) to s.text("launchStopping")
        PackLaunch.Failed  -> NxColor.status(Status.Error) to s.text("launchFailed")
    }
    NxMetaChip(text = label, modifier = modifier, tone = NxMetaChipTone.OnMedia, dot = dotColor)
}

@Composable
private fun PackAvatar(iconUrl: String?, displayName: String, hue: Color) {
    SubcomposeAsyncImage(
        model              = iconUrl,
        contentDescription = null,
        contentScale       = ContentScale.Crop,
        modifier           = Modifier.size(Dimens.packAvatar).clip(RoundedCornerShape(Dimens.packAvatarCorner)),
        loading            = { Box(Modifier.fillMaxSize().background(hue)) },
        error              = { InitialsAvatar(displayName, hue) },
    )
}

@Composable
private fun LastPlayedChip(lastPlayedEpoch: Long) {
    NxMetaChip(lastPlayedLabel(lastPlayedEpoch), tone = NxMetaChipTone.OnMedia)
}

/** The card's on-media meta chip, kept as a named alias for other over-banner surfaces. */
@Composable
internal fun PackMetaChip(text: String, emphasis: Boolean = false) {
    NxMetaChip(text, tone = if (emphasis) NxMetaChipTone.OnMediaAccent else NxMetaChipTone.OnMedia)
}
