package dev.hivens.home.page

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.browse.page.api.BrowsePage
import dev.hivens.launch.LaunchControlMode
import dev.hivens.pack.page.api.PackPage
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackView
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
import dev.hivens.pack.ui.kit.rememberLaunchControl
import dev.hivens.ui.effects.pixelArtBackground
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxMetaChipTone
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.NxVerticalScrollbar
import dev.hivens.ui.nx.Picture
import dev.hivens.ui.nx.PlayGround
import dev.hivens.ui.nx.PlayLayout
import dev.hivens.ui.press.clickable
import dev.hivens.pack.ui.kit.PendingUpdateBadge
import dev.hivens.pack.ui.kit.lastPlayedLabel
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.pack.ui.kit.decorativePair
import dev.hivens.ui.theme.familyForText
import dev.hivens.widget.api.rememberProps
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

@Serializable
data class PackListProps(
    @PropLabel("widget.home.new.packlist.title") val title: String = "",
    @PropLabel("widget.home.new.packlist.maxRows") @PropRange(0.0, 48.0) val maxRows: Int = 0,
    @PropLabel("widget.home.new.packlist.skipContinued") val skipContinued: Boolean = true,
)

// The library as a list, the way a player lists tracks: the pack's mark, its name,
// what it runs on, when it was last played, a waiting build if there is one, and the
// hours on the far edge. A list carries a library with no art far better than tiles
// do, because a row needs a mark the size of a thumbnail and not a picture.
//
// A row opens its pack. Play appears at the end of the row under the pointer, and
// stays while that pack is launching or running. By default the pack the continue
// widget is showing is left out, so the two do not say the same thing twice.
//
// Narrow, the facts that are least needed to choose a pack go first: when it was
// played, then what it runs on, then the hours and the waiting build. The name stays.
//
// Every pack is listed unless the props name a ceiling. Where the slot bounds the
// height, as on a Home that does not scroll, the list scrolls inside it rather than
// dropping the rows that do not fit.
@Widget(
    id = "home.new.packlist",
    enter = "rise",
    displayName = "widget.home.new.packlist",
    propsClass = PackListProps::class,
    minWidth = 280, minHeight = 120,
    maxWidth = 2400, maxHeight = 1600,
    needs = ["nav.show", "packs.library", "pack.launch"],
)
@Composable
fun HomeNewPackList(instance: WidgetInstance) = NxSurface(SurfaceKind.Panel, borderWidthDp = 0f) {
    HomeNewPackListBody(instance)
}

@Composable
private fun HomeNewPackListBody(instance: WidgetInstance) {
    val p = instance.rememberProps<PackListProps>()
    val appState = rememberScopedSource(AccountKeys.Session).valueOrNull()
    val show = rememberScopedCommand(PagesKeys.Show) ?: return
    val s = strings(HomePageModule.ID)
    val all = rememberScopedSource(PackKeys.Library).valueOrNull() ?: return
    val continued = rememberQuickLaunchTarget()?.target

    // An empty library is where somebody starts, and what the home says then is its own
    // widget ([HomeNewEmpty]): it is placed first and carries the room around it, which a
    // list that is never first cannot.
    if (all.isEmpty()) return

    val rows = remember(all, continued, p.skipContinued, p.maxRows) {
        all.sortedWith(RecentFirst)
            .filterNot { p.skipContinued && it.id == continued?.id }
            .let { if (p.maxRows > 0) it.take(p.maxRows) else it }
    }
    if (rows.isEmpty()) return

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
        NxText(
            text       = p.title.ifBlank { s.text("homeRecentTitle") },
            style      = NxType.titleSmall,
            color      = NxInk.main,
            fontWeight = FontWeight.SemiBold,
            modifier   = Modifier.padding(bottom = 6.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = PackListColumns.forWidth(maxWidth.value)
            ScrollingRows(bounded = maxHeight != Dp.Infinity) {
                rows.forEachIndexed { i, pack ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(RULE).background(NxInk.line))
                    PackRow(pack, columns, appState, show)
                }
            }
        }
    }
}

/**
 * The rows, scrolling inside the height the slot leaves them when it leaves a bound.
 *
 * Unbounded, which is what a scrolling page hands down, there is nothing to scroll
 * against and a scroll measured against nothing throws, so the rows are laid out in
 * full and the page does the scrolling.
 *
 * The bar sits in the widget's side padding, clear of Play at the end of each row,
 * and is sized to the list rather than to the height on offer: filling the offer
 * stretched the panel to the bottom of the window under a list of two packs. The
 * position is saved, so Home opens where the list was left.
 */
@Composable
internal fun ScrollingRows(
    bounded: Boolean,
    state: ScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) },
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!bounded) {
        Column(content = content)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(Modifier.fillMaxWidth().hoverable(interaction)) {
        Column(Modifier.fillMaxWidth().verticalScroll(state), content = content)
        Box(Modifier.matchParentSize()) {
            // The bar answers the pointer itself as well as the rows, since it stands in
            // the padding beside them: on the way to grab it the pointer leaves the rows,
            // and a bar that read only their hover faded out from under the hand.
            NxVerticalScrollbar(
                state    = state,
                revealed = hovered || state.isScrollInProgress,
                modifier = Modifier.align(Alignment.CenterEnd).offset(x = BAR_OFFSET).fillMaxHeight().hoverable(interaction),
            )
        }
    }
}

/** Which of the optional columns a row of this width has room for. */
internal data class PackListColumns(val runsOn: Boolean, val played: Boolean, val hoursAndUpdate: Boolean) {
    companion object {
        fun forWidth(widthDp: Float) = PackListColumns(
            runsOn = widthDp >= RUNS_ON_FROM,
            played = widthDp >= PLAYED_FROM,
            hoursAndUpdate = widthDp >= HOURS_FROM,
        )

        /** Below this a row is a mark and a name: with these beside it a phone held upright left the name no width at all. */
        private const val HOURS_FROM = 400f
        private const val RUNS_ON_FROM = 520f
        private const val PLAYED_FROM = 720f
    }
}

@Composable
private fun PackRow(pack: PackView, columns: PackListColumns, appState: SessionState?, show: (Show) -> Unit) {
    val s = strings(HomePageModule.ID)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val control = rememberLaunchControl(pack, appState)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .clip(NxShapes.control)
            .background(NxInk.main.copy(alpha = if (hovered) HOVER_ALPHA else 0f))
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null) { show(PackPage.show(pack.id)) }
            .padding(horizontal = 8.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PackMark(pack, Modifier.size(MARK))
        NxText(
            text       = pack.name,
            fontFamily = familyForText(pack.name),
            color      = NxInk.main,
            fontWeight = FontWeight.Medium,
            maxLines   = 1,
            overflow   = TextOverflow.Ellipsis,
            modifier   = Modifier.weight(2f),
        )
        if (columns.runsOn) {
            NxText(
                text     = pack.runsOn(),
                style    = NxType.bodySmall,
                color    = NxInk.quiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.4f),
            )
        }
        if (columns.played) {
            NxText(
                text     = lastPlayedLabel(pack.lastPlayedEpochSecond),
                style    = NxType.bodySmall,
                color    = NxInk.quiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (columns.hoursAndUpdate) {
            Box(Modifier.weight(1.2f)) {
                PendingUpdateBadge(pack.id, tone = NxMetaChipTone.Surface)
            }
            val hours = pack.playtimeSeconds / 3600
            NxText(
                text     = if (hours > 0) s.text("homeFactHours", hours) else "",
                style    = NxType.bodyMedium,
                color    = NxInk.quiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(HOURS_WIDTH),
            )
        }
        val underWay = control.mode != LaunchControlMode.Play
        if (columns.hoursAndUpdate || underWay) {
            RowPlay(QuickLaunchTarget(pack, control), visible = hovered || underWay)
        }
    }
}

/** Play at the end of a row: under the pointer, or while its pack is under way. */
@Composable
private fun RowPlay(quickLaunch: QuickLaunchTarget, visible: Boolean) {
    Box(Modifier.width(PLAY_WIDTH), contentAlignment = Alignment.CenterEnd) {
        AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
            QuickLaunchButton(
                quickLaunch = quickLaunch,
                ground      = PlayGround.Surface,
                layout      = PlayLayout.Plate,
                iconOnly    = true,
            )
        }
    }
}

/** The pack's icon when it has one, a square of its fill when it does not. */
@Composable
private fun PackMark(pack: PackView, modifier: Modifier) {
    val (hueA, hueB) = decorativePair(pack.id)
    Picture(pack.iconUrl, modifier.clip(NxShapes.mark)) {
        Box(Modifier.matchParentSize().pixelArtBackground(pack.id, hueA, hueB))
    }
}

private val ROW_HEIGHT = 52.dp
private val RULE = 1.dp
private val MARK = 32.dp
private val HOURS_WIDTH = 64.dp
private val PLAY_WIDTH = 40.dp
private const val HOVER_ALPHA = 0.05f

/** Into the 20dp side padding, so the 8dp bar stands 6dp off the panel's edge. */
private val BAR_OFFSET = 14.dp
