package dev.hivens.home.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.PlayGround
import dev.hivens.ui.nx.PlayLayout
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk

@Serializable
data class QuickLaunchProps(
    @PropLabel("widget.home.new.quicklaunch.buttonLabel") val buttonLabel: String = "",
    @PropLabel("widget.home.new.quicklaunch.playLayout") val playLayout: PlayLayout = PlayLayout.Plate,
)

// Quick-launch target = most recently played, falling back to most
// recently installed when nothing has been played. Empty repo elides
// the widget entirely -- HomeNewRecent already shows the install CTA
// in that state and two empty cards would be noisy.
@Widget(
    id = "home.new.quicklaunch",
    enter = "rise",
    displayName = "widget.home.new.quicklaunch",
    propsClass = QuickLaunchProps::class,
    needs = ["packs.library", "pack.launch"],
)
@Composable
fun HomeNewQuickLaunch(instance: WidgetInstance) = NxSurface(SurfaceKind.Panel, borderWidthDp = 0f) {
    HomeNewQuickLaunchBody(instance)
}

@Composable
private fun HomeNewQuickLaunchBody(instance: WidgetInstance) {
    val p = instance.rememberProps<QuickLaunchProps>()
    val s = strings(HomePageModule.ID)
    val quickLaunch = rememberQuickLaunchTarget(p.buttonLabel.ifBlank { s.text("homeQuickButton") }) ?: return
    val target = quickLaunch.target

    val label = if (target.lastPlayedEpochSecond > 0L) s.text("homeQuickContinue") else s.text("homeQuickStart")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NxText(
            text       = label,
            style      = NxType.labelLarge,
            color      = NxInk.quiet,
            fontWeight = FontWeight.Medium,
        )
        Row(
            modifier              = Modifier.fillMaxWidth(),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                NxText(
                    text       = target.name,
                    style      = NxType.titleMedium,
                    color      = NxInk.main,
                    fontWeight = FontWeight.SemiBold,
                )
                NxText(
                    text  = target.source.id,
                    style = NxType.bodySmall,
                    color = NxInk.quiet,
                )
            }
            Spacer(Modifier.width(12.dp))
            QuickLaunchButton(quickLaunch = quickLaunch, ground = PlayGround.Surface, layout = p.playLayout)
        }
    }
}
