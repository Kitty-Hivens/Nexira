package dev.hivens.home.page

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.pack.page.api.PackPage
import dev.hivens.pages.api.PagesKeys
import dev.hivens.ui.effects.pixelArtBackground
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.nx.PlayGround
import dev.hivens.ui.nx.PlayLayout
import dev.hivens.ui.press.clickable
import dev.hivens.pack.ui.kit.PendingUpdateBadge
import dev.hivens.pack.ui.kit.lastPlayedLabel
import dev.hivens.pack.ui.kit.rememberPackArt
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.pack.ui.kit.decorativePair
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.rememberProps
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

@Serializable
data class ContinueProps(
    @PropLabel("widget.home.new.continue.showFacts") val showFacts: Boolean = true,
    @PropLabel("widget.home.new.hero.playLayout") val playLayout: PlayLayout = PlayLayout.Plate,
)

// The pack to go back to, said in type rather than shown as a picture.
//
// Most packs have no art, and a picture of a pack with none is its pixel fill blown
// up to a banner, which reads as noise. So the name carries it: set at display size,
// growing with the width it is given, beside the pack's mark (its icon when it has
// one, a strip of its fill when it does not). Under it the facts as numerals, how long
// it has been played, when it was last, what it runs on, read at a glance rather than
// parsed out of a caption. Play is the one button. The name opens the pack.
//
// Empty library elides the widget: the pack list owns the call to action then.
@Widget(
    id = "home.new.continue",
    enter = "rise",
    displayName = "widget.home.new.continue",
    propsClass = ContinueProps::class,
    minWidth = 280, minHeight = 160,
    maxWidth = 2400, maxHeight = 640,
    needs = ["nav.show", "packs.library", "pack.launch"],
)
@Composable
fun HomeNewContinue(instance: WidgetInstance) = NxSurface(SurfaceKind.Panel, borderWidthDp = 0f) {
    HomeNewContinueBody(instance)
}

@Composable
private fun HomeNewContinueBody(instance: WidgetInstance) {
    val p = instance.rememberProps<ContinueProps>()
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    val s = strings(HomePageModule.ID)
    val quickLaunch = rememberQuickLaunchTarget(s.text("homeQuickButton")) ?: return
    val pack = quickLaunch.target
    val art = rememberPackArt(pack)
    val (hueA, hueB) = decorativePair(pack.id)
    val openDetail = { show(PackPage.show(pack.id)) }
    val nameHover = remember { MutableInteractionSource() }
    val hovered by nameHover.collectIsHoveredAsState()
    val nameInk by animateColorAsState(
        targetValue   = if (hovered) NxColor.lead() else NxInk.main,
        animationSpec = Motion.colorShift.of(),
        label         = "continueName",
    )

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The name is the picture here, so it takes its size from the room it has:
        // a wide window sets it large, a narrow slot still sets it as a heading.
        val narrow = maxWidth < NARROW
        val nameSize = if (narrow) NAME_NARROW else ((maxWidth.value - WIDE_PADDING * 2) / NAME_DIVISOR).coerceIn(NAME_MIN, NAME_MAX)
        val markHeight = (nameSize * MARK_RATIO).dp
        val facts: @Composable (Modifier) -> Unit = { modifier ->
            FlowRow(
                modifier              = modifier,
                horizontalArrangement = Arrangement.spacedBy(if (narrow) 24.dp else 44.dp),
                verticalArrangement   = Arrangement.spacedBy(12.dp),
            ) {
                val hours = pack.playtimeSeconds / 3600
                if (hours > 0) Numeral(s.text("homeFactHours", hours), s.text("homeFactPlaytime"))
                Numeral(lastPlayedLabel(pack.lastPlayedEpochSecond), s.text("homeFactLastSession"))
                pack.gameVersion?.let { version -> Numeral(version, loaderLabel(pack.loader ?: "vanilla")) }
            }
        }
        Column(
            Modifier.padding(
                horizontal = if (narrow) 20.dp else WIDE_PADDING.dp,
                vertical   = if (narrow) 20.dp else 28.dp,
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NxText(
                    text       = if (pack.lastPlayedEpochSecond > 0L) s.text("homeQuickContinue") else s.text("homeQuickStart"),
                    style      = NxType.labelLarge,
                    color      = NxInk.quiet,
                    modifier   = Modifier.weight(1f),
                )
                PendingUpdateBadge(pack.id, tone = NxMetaChipTone.Surface)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (art.iconUrl != null) {
                    Picture(art.iconUrl, Modifier.size(markHeight).clip(NxShapes.mark)) {
                        Box(Modifier.matchParentSize().pixelArtBackground(pack.id, hueA, hueB))
                    }
                } else {
                    Box(
                        Modifier.size(width = MARK_STRIP, height = markHeight)
                            .clip(RoundedCornerShape(MARK_STRIP / 2))
                            .pixelArtBackground(pack.id, hueA, hueB),
                    )
                }
                // The name answers the pointer in its own ink and takes no plate. A
                // control's plate drawn on the glyph bounds of a name set at seventy
                // points is a rectangle the size of the word, which reads as a
                // selection over a heading rather than as something that opens.
                NxText(
                    text       = pack.name,
                    fontFamily = familyForText(pack.name),
                    fontSize   = nameSize.sp,
                    lineHeight = (nameSize * 1.06f).sp,
                    fontWeight = FontWeight.Bold,
                    color      = nameInk,
                    maxLines   = if (narrow) 2 else 1,
                    overflow   = TextOverflow.Ellipsis,
                    modifier   = Modifier.weight(1f, fill = false)
                        .hoverable(nameHover)
                        .clickable(interactionSource = nameHover, indication = null, onClick = openDetail),
                )
            }
            Spacer(Modifier.height(22.dp))
            // Beside the button, a phone held upright left the facts a few letters of width each.
            if (narrow) {
                if (p.showFacts) {
                    facts(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(16.dp))
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    QuickLaunchButton(quickLaunch = quickLaunch, ground = PlayGround.Surface, layout = p.playLayout)
                }
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    if (p.showFacts) facts(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                    Spacer(Modifier.width(24.dp))
                    QuickLaunchButton(quickLaunch = quickLaunch, ground = PlayGround.Surface, layout = p.playLayout)
                }
            }
        }
    }
}

/** A fact read at a glance: the value set large, what it is set small under it. */
@Composable
internal fun Numeral(value: String, label: String) {
    Column {
        NxText(
            text       = value,
            fontSize   = 30.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.SemiBold,
            color      = NxInk.main,
            maxLines   = 1,
        )
        NxText(
            text  = label,
            style = NxType.labelMedium,
            color = NxInk.quiet,
            maxLines = 1,
        )
    }
}

/** Below this the facts stand over the button and the name may take two lines. */
private val NARROW = 420.dp
private const val NAME_NARROW = 28f
private const val WIDE_PADDING = 32f

/** Width over name size: at 1500dp of room the name is set at about 72sp. */
private const val NAME_DIVISOR = 21f
private const val NAME_MIN = 34f
private const val NAME_MAX = 76f

/** The mark beside the name stands as tall as the name is set. */
private const val MARK_RATIO = 1.0f

/** Width of the fill strip that stands in for a mark when the pack has no icon. */
private val MARK_STRIP = 10.dp
