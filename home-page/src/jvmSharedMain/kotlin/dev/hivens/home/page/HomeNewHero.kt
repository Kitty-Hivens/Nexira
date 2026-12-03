package dev.hivens.home.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pages.api.PagesKeys
import dev.hivens.ui.effects.pixelArtBackground
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.InitialsAvatar
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.PlayGround
import dev.hivens.ui.nx.PlayLayout
import dev.hivens.ui.press.clickable
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.pack.ui.kit.PendingUpdateBadge
import dev.hivens.pack.ui.kit.lastPlayedLabel
import dev.hivens.pack.ui.kit.rememberPackArt
import dev.hivens.ui.theme.NxMedia
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.pack.ui.kit.decorativePair
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

@Serializable
data class HeroProps(
    /** The height, or with [followWidth] the least height: a wider card is taller than this. */
    @PropLabel("widget.home.new.hero.height") @PropRange(120.0, 340.0) val height: Int = 170,
    @PropLabel("widget.home.new.hero.followWidth") val followWidth: Boolean = true,
    /** Takes the height the slot gives it, when the slot gives one: a card that is a column, not a strip. */
    @PropLabel("widget.home.new.hero.fillHeight") val fillHeight: Boolean = false,
    @PropLabel("widget.home.new.hero.showMeta") val showMeta: Boolean = true,
    @PropLabel("widget.home.new.hero.playLayout") val playLayout: PlayLayout = PlayLayout.Plate,
)

// The quicklaunch grown art: a compact "continue playing" card filled with
// the target pack's banner (else the deterministic pixel-art fill). NOT a
// billboard by design -- Home is the user's space, so the card starts small
// and only the user grows it (height prop) or removes it; the full showcase
// lives on the pack detail, which is where a card click goes. The button
// launches. Empty repo elides the widget -- HomeNewRecent owns the CTA.
//
// The card keeps its shape as the window grows: by default its height follows its
// width, so a wide window gets a taller card instead of a longer strip of the same
// 170dp, and the mark and the name grow with it. The height prop is then the floor.
@Widget(
    id = "home.new.hero",
    enter = "rise",
    displayName = "widget.home.new.hero",
    propsClass = HeroProps::class,
    minWidth = 280, minHeight = 140,
    maxWidth = 1600, maxHeight = 640,
    needs = ["nav.show", "packs.library", "pack.launch"],
)
@Composable
fun HomeNewHero(instance: WidgetInstance) {
    val p = instance.rememberProps<HeroProps>()
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    val s = strings(HomePageModule.ID)
    val quickLaunch = rememberQuickLaunchTarget(s.text("homeQuickButton")) ?: return
    val target = quickLaunch.target
    val (hueA, hueB) = decorativePair(target.id)
    val art = rememberPackArt(target)

    val eyebrow = if (target.lastPlayedEpochSecond > 0L) s.text("homeQuickContinue") else s.text("homeQuickStart")
    val openDetail = { show(PackPage.show(target.id)) }

    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        val height = when {
            // Only a bounded slot has a height to give. An unbounded one would hand
            // over infinity, and the card falls back to its own measure instead.
            p.fillHeight && maxHeight != Dp.Infinity -> maxHeight
            p.followWidth -> maxOf(p.height.dp, maxWidth / HERO_RATIO).coerceAtMost(HERO_MAX)
            else -> p.height.dp
        }
        val tall = height >= TALL_HERO
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(NxShapes.card)
                .clickable(onClick = openDetail),
        ) {
            Box(Modifier.fillMaxSize().pixelArtBackground(target.id, hueA, hueB))
            if (art.bannerUrl != null) {
                AsyncImage(
                    model              = art.bannerUrl,
                    contentDescription = null,
                    contentScale       = ContentScale.Crop,
                    modifier           = Modifier.fillMaxSize(),
                )
            }
            // A build waiting for this pack, in the corner the library card carries it in.
            PendingUpdateBadge(target.id, Modifier.align(Alignment.TopStart).padding(12.dp).zIndex(1f))
            // Bottom-weighted scrim so the caption row reads over any art.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to NxMedia.scrim.copy(alpha = 0.10f),
                        1f to NxMedia.scrim.copy(alpha = 0.72f),
                    ),
                ),
            )

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SubcomposeAsyncImage(
                    model              = art.iconUrl,
                    contentDescription = null,
                    contentScale       = ContentScale.Crop,
                    modifier           = Modifier.size(if (tall) 64.dp else 44.dp).clip(RoundedCornerShape(if (tall) 14.dp else 10.dp)),
                    loading            = { Box(Modifier.fillMaxSize().background(hueA)) },
                    error              = { InitialsAvatar(target.name, hueA) },
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    NxText(
                        text       = eyebrow,
                        style      = NxType.labelSmall,
                        color      = NxMedia.quiet,
                        fontWeight = FontWeight.Medium,
                    )
                    NxText(
                        text       = target.name,
                        fontFamily = familyForText(target.name),
                        style      = if (tall) NxType.headlineMedium else NxType.titleLarge,
                        color      = NxMedia.ink,
                        fontWeight = FontWeight.SemiBold,
                        maxLines   = 1,
                        overflow   = TextOverflow.Ellipsis,
                    )
                    if (p.showMeta) {
                        val meta = buildList {
                            target.source.version?.let { add(it) }
                            val hours = target.playtimeSeconds / 3600
                            if (hours > 0) add(s.text("homeHeroPlaytime", hours))
                            if (target.lastPlayedEpochSecond > 0L) add(lastPlayedLabel(target.lastPlayedEpochSecond))
                        }
                        if (meta.isNotEmpty()) {
                            NxText(
                                text     = meta.joinToString(" · "),
                                style    = NxType.bodySmall,
                                color    = NxMedia.ink.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                QuickLaunchButton(quickLaunch = quickLaunch, ground = PlayGround.Media, layout = p.playLayout)
            }

            val control = quickLaunch.control
            PuppetClick("home.hero.launch", enabled = control.actionable) { control.onClick() }
            PuppetClick("home.hero.open") { openDetail() }
        }
    }
}

/** Width over height when the card follows its width: a wide strip, not a poster. */
private const val HERO_RATIO = 6f

/** Past this the card would take the screen it is meant to sit on. */
private val HERO_MAX = 420.dp

/** From this height the mark and the name step up a size. */
private val TALL_HERO = 230.dp
