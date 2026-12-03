package dev.hivens.home.page

import androidx.compose.runtime.Composable
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

// The home's screen as the pages draw it, a container whose slot holds the widgets the home is made of. Not removable,
// which keeps it out of the palette, and with no arrival of its own, since the page that holds it arrives.
@Widget(id = "screen.home", enter = "none", removable = false, slots = ["main"])
@Composable
fun HomeScreenWidget(instance: WidgetInstance) = NewHomeScreen(instance)
