package dev.hivens.about.page

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.ui.nx.AdaptiveWidth
import dev.hivens.ui.nx.WidthClass
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.ui.puppet.PuppetScreen
import dev.hivens.history.api.HistoryKeys
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.rememberScopedAction
import dev.hivens.update.api.UpdateKeys
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

// The page as the pages draw it. Not removable, which keeps it out of the palette, and with no arrival of its own,
// since the page that holds it arrives.
@Widget(id = "screen.about", enter = "none", removable = false, slots = ["left", "right"])
@Composable
fun AboutScreenWidget(instance: WidgetInstance) = AboutSurface(instance, onBack = rememberScopedAction(HistoryKeys.Back) ?: {})

// about surface. What the about config holds. Two
// side-by-side slots: `left` (logo + credits) and `right` (update
// panel, system rows, links). Chrome stays surface-level (back +
// title) -- per the carve-out rule, removing them orphans the
// screen.
//
// The update panel reads the launcher's own update through its keys, and its
// dialog is the update resident's, so the page keeps no update state of its own.
//
// The RIGHT slot scrolls and the left does not, which is the one asymmetry here and is deliberate. Half a phone's
// height does not hold the update panel, the machine's facts and the links at once, and what fell off the bottom
// was simply unreachable: reported from a phone, where the memory row was cut in half and nothing would move. The
// left slot keeps no scroll of its own because the credits widget in it self-scrolls its long body text, and a
// scroll inside a scroll takes the gesture from whichever of them the finger did not mean.
@Composable
fun AboutSurface(instance: WidgetInstance, onBack: () -> Unit) {
    val check = rememberScopedAction(UpdateKeys.Check)
    val details = rememberScopedAction(UpdateKeys.ShowDetails)

    PuppetScreen("About")
    PuppetClick("about.back") { onBack() }
    PuppetClick("about.checkUpdates", enabled = check != null) { check?.invoke() }
    PuppetClick("about.openUpdateDialog", enabled = details != null) { details?.invoke() }

    AdaptiveWidth(Modifier.fillMaxSize()) { widthClass, _ ->
        val pad = when (widthClass) {
            WidthClass.Expanded -> 24.dp
            WidthClass.Medium   -> 16.dp
            WidthClass.Compact  -> 12.dp
        }
        Column(Modifier.fillMaxSize().padding(pad)) {
            // Title lives in the top-bar breadcrumb now -- no in-screen duplicate.
            if (widthClass == WidthClass.Expanded) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    SlotRenderer(
                        instance,
                        SlotId("left"),
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        spacing  = 16.dp,
                    )
                    SlotRenderer(
                        instance,
                        SlotId("right"),
                        modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        spacing  = 16.dp,
                    )
                }
            } else {
                // Too narrow for side-by-side: stack the slots, each weight-bounded
                // so a self-scrolling widget has a height to scroll within.
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SlotRenderer(
                        instance,
                        SlotId("left"),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        spacing  = 16.dp,
                    )
                    SlotRenderer(
                        instance,
                        SlotId("right"),
                        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        spacing  = 16.dp,
                    )
                }
            }
        }
    }
}
