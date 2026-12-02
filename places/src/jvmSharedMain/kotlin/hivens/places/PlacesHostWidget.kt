package hivens.places

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import hivens.places.api.PlacesKeys
import hivens.widget.api.LocalWidgetRegistry
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.Widget
import hivens.widget.model.WidgetInstance

/**
 * The open place, drawn by the widget of the module that brought it, over whatever stands before this widget in the
 * composition. Nothing is drawn while no place is open. Stood as a resident, it is over the whole composition.
 */
@Widget(
    id          = "places.host",
    displayName = "widget.places.host",
    removable   = false,
    needs       = ["places.all", "places.opened"],
)
@Composable
fun PlacesHostWidget(instance: WidgetInstance) {
    val opened = rememberScopedSource(PlacesKeys.Opened).valueOrNull() ?: return
    val place = rememberScopedSource(PlacesKeys.Places).valueOrNull()?.firstOrNull { it.id == opened } ?: return
    val descriptor = LocalWidgetRegistry.current[place.kind] ?: return
    key(place.id) {
        val drawn = remember(place.kind) { WidgetInstance(place.kind, "${instance.instanceId}.${place.id}") }
        descriptor.Render(drawn)
    }
}
