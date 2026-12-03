package dev.hivens.home.page

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.ui.puppet.PuppetScreen
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance

/**
 * Widget-composed home surface. Kernel-3 ships a minimal prototype --
 * welcome banner + recent-packs row + quick-launch -- proving the
 * slot machinery for a brand-new (rather than legacy-wrapped) surface.
 * Content grows in later phases as user-customization arrives.
 */
@Composable
fun NewHomeScreen(instance: WidgetInstance) {
    PuppetScreen("NewHome")

    // The context Home's widgets read is the shell's now (see AppLayout), so a Home
    // widget works on any surface it is dropped on.
    //
    // Whether Home scrolls is the slot's own viewport, static unless the reader set
    // it otherwise, and the kernel measures each widget for it.
    // No blanket slot padding. Spacing between widgets a flow still owns, but the
    // margin from the window edge is each widget's own now, carried on its
    // placement, so a widget that wants to reach the edge can and a widget that
    // wants room says so. The bundled layout seeds the gutter it used to get here.
    SlotRenderer(
        instance,
        SlotId("main"),
        modifier = Modifier.fillMaxSize(),
        spacing  = 8.dp,
    )
}
