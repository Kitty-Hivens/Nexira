package hivens.ui.widgets.about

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
import hivens.ui.nx.AdaptiveWidth
import hivens.ui.nx.WidthClass
import hivens.ui.puppet.PuppetClick
import hivens.ui.puppet.PuppetScreen
import hivens.widget.api.SlotRenderer
import hivens.widget.api.rememberScopedAction
import hivens.ui.widgets.Commands
import hivens.update.api.UpdateKeys
import hivens.widget.model.SlotId
import hivens.widget.model.WidgetInstance

// about surface. What the about config holds. Two
// side-by-side slots: `left` (logo + credits) and `right` (update
// panel, system rows, links). Chrome stays surface-level (back +
// title) -- per the carve-out rule, removing them orphans the
// screen.
//
// The update panel reads the launcher's own update through its keys, and its
// dialog is the update resident's, so the page keeps no update state of its own.
//
// No verticalScroll on the slot containers; the credits widget
// self-scrolls its long body text. Lazy widgets the user may drop
// via the editor render with bounded constraints.
@Composable
fun AboutSurface(instance: WidgetInstance, onBack: () -> Unit) {
    val check = rememberScopedAction(UpdateKeys.Check)
    val details = rememberScopedAction(Commands.ShowLauncherUpdate)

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
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        spacing  = 16.dp,
                    )
                }
            } else {
                // Too narrow for side-by-side: stack the slots, each weight-bounded
                // so a self-scrolling widget has a height to scroll within. No
                // verticalScroll on a slot -- it would collide with that inner scroll.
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
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        spacing  = 16.dp,
                    )
                }
            }
        }
    }
}
