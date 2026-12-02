package hivens.layout.containers

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import hivens.widget.api.SlotRenderer
import hivens.widget.model.SlotId
import hivens.widget.model.Widget
import hivens.widget.model.WidgetInstance

/**
 * Takes all the room it is given and lays out its slot by the slot's own arrangement, a column, a row or free placement:
 * a plain layout a config uses where it needs one, the whole interface standing over a backdrop say. Draws nothing of its
 * own.
 */
@Widget(id = "container.fill", displayName = "widget.container.fill", enter = "none", slots = ["content"])
@Composable
fun FillContainerWidget(instance: WidgetInstance) {
    SlotRenderer(instance, SlotId("content"), Modifier.fillMaxSize())
}
