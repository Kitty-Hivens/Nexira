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
import dev.hivens.history.api.HistoryKeys
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.scope.rememberScopedAction
import dev.hivens.widget.api.LocalDocument
import dev.hivens.widget.api.LocalSlotPath
import dev.hivens.widget.model.contentAt
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

// The page as the pages draw it. Not removable, which keeps it out of the palette, and with no arrival of its own,
// since the page that holds it arrives.
@Widget(id = "screen.about", enter = "none", removable = false, slots = ["sheet", "left", "right"])
@Composable
fun AboutScreenWidget(instance: WidgetInstance) = AboutSurface(instance, onBack = rememberScopedAction(HistoryKeys.Back) ?: {})

/**
 * The about page: a `sheet` the width of the page, and under it two columns, `left` and `right`. The standard document
 * puts the colophon in the sheet and nothing in the columns, and a page laid out by hand fills whichever it likes. A part
 * with nothing in it takes no room, so a sheet alone fills the page and so do the columns alone.
 *
 * Chrome stays surface-level, back and title, since removing them would orphan the screen. The update is read through
 * its keys and its dialog is the update resident's, so the page keeps no update state of its own.
 *
 * The RIGHT column scrolls and the left does not, which is the one asymmetry here and is deliberate. Half a phone's
 * height does not hold the update panel, the machine's facts and the links at once, and what fell off the bottom was
 * simply unreachable: reported from a phone, where the memory row was cut in half and nothing would move. The left
 * column and the sheet keep no scroll of their own because the widgets made for them scroll their own content, and a
 * scroll inside a scroll takes the gesture from whichever of them the finger did not mean.
 */
@Composable
fun AboutSurface(instance: WidgetInstance, onBack: () -> Unit) {
    val sheet = holds(instance, SHEET)
    val columns = holds(instance, LEFT) || holds(instance, RIGHT) || !sheet

    AdaptiveWidth(Modifier.fillMaxSize()) { widthClass, _ ->
        val pad = when (widthClass) {
            WidthClass.Expanded -> 24.dp
            WidthClass.Medium   -> 16.dp
            WidthClass.Compact  -> 12.dp
        }
        Column(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Title lives in the top-bar breadcrumb, so there is no in-screen duplicate.
            if (sheet) SlotRenderer(instance, SHEET, modifier = Modifier.weight(1f).fillMaxWidth(), spacing = 16.dp)
            if (!columns) return@Column
            if (widthClass == WidthClass.Expanded) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    SlotRenderer(instance, LEFT, modifier = Modifier.weight(1f).fillMaxHeight(), spacing = 16.dp)
                    SlotRenderer(
                        instance,
                        RIGHT,
                        modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        spacing  = 16.dp,
                    )
                }
            } else {
                // Too narrow for side by side: the columns stack, each weight-bounded so a self-scrolling widget has a
                // height to scroll within.
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SlotRenderer(instance, LEFT, modifier = Modifier.weight(1f).fillMaxWidth(), spacing = 16.dp)
                    SlotRenderer(
                        instance,
                        RIGHT,
                        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        spacing  = 16.dp,
                    )
                }
            }
        }
    }
}

/** Whether the document holds any widget in [slot] of this screen. */
@Composable
private fun holds(instance: WidgetInstance, slot: SlotId): Boolean {
    val path = LocalSlotPath.current.child(instance.instanceId, slot)
    return LocalDocument.current?.contentAt(path)?.widgets?.isNotEmpty() == true
}

private val SHEET = SlotId("sheet")
private val LEFT = SlotId("left")
private val RIGHT = SlotId("right")
