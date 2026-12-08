package dev.hivens.ui.widgets.notes

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.nx.NxBasicTextField
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Status
import dev.hivens.ui.widgets.AdaptiveWidget
import dev.hivens.ui.widgets.scaled
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.api.rememberWidgetState
import dev.hivens.widget.api.widgetStateRefused
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

@Serializable
data class ChecklistProps(
    @PropLabel("widget.checklist.title") val title: String = "",
    @PropLabel("widget.checklist.hideCompleted") val hideCompleted: Boolean = false,
)

@Serializable
data class ChecklistItem(val id: Int, val text: String, val done: Boolean = false)

// Per-instance persisted state. nextId is a monotonic counter so each item gets a
// stable key (index keys glitch Compose on delete); kept in state so it survives
// restart and never collides with a deleted item's id.
@Serializable
data class ChecklistState(val items: List<ChecklistItem> = emptyList(), val nextId: Int = 1)

/**
 * A todo list: the second widget on the per-instance state primitive, and the one
 * that proves a COLLECTION lives in runtime state (something the scalar prop system
 * cannot express). Add / toggle / delete mutate [ChecklistState]; the title +
 * hide-completed are editor [ChecklistProps]. Two instances keep independent lists
 * across restarts.
 */
@Widget(
    id = "checklist",
    minWidth = 96, minHeight = 88,
    prefWidth = 240, prefHeight = 220,
    maxWidth = 960, maxHeight = 880,
    displayName = "widget.checklist",
    propsClass = ChecklistProps::class,
)
@Composable
fun ChecklistWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Panel, borderWidthDp = 0f) {
    ChecklistWidgetBody(instance)
}

@Composable
private fun ChecklistWidgetBody(instance: WidgetInstance) {
    val p = instance.rememberProps<ChecklistProps>()
    val strings = nexiraStrings()
    var state by instance.rememberWidgetState { ChecklistState() }
    val tooLong = instance.widgetStateRefused()

    fun add(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        state = state.copy(items = state.items + ChecklistItem(state.nextId, t), nextId = state.nextId + 1)
    }
    fun toggle(id: Int) {
        state = state.copy(items = state.items.map { if (it.id == id) it.copy(done = !it.done) else it })
    }
    fun delete(id: Int) {
        state = state.copy(items = state.items.filterNot { it.id == id })
    }

    val shown = if (p.hideCompleted) state.items.filterNot { it.done } else state.items
    val doneCount = state.items.count { it.done }

    AdaptiveWidget { scale ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp * scale),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                NxText(
                    text       = p.title.ifBlank { strings.text("widget.checklist") },
                    style      = NxType.labelLarge.scaled(scale),
                    color      = NxInk.quiet,
                    fontWeight = FontWeight.Medium,
                    modifier   = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp * scale))
                // As in the notes widget: past what the store keeps, the tally gives
                // way to the reason.
                NxText(
                    text  = if (tooLong) strings.text("widgetStateTooLong") else "$doneCount/${state.items.size}",
                    style = NxType.labelSmall.scaled(scale),
                    color = if (tooLong) NxColor.status(Status.Error) else NxInk.quiet,
                )
            }

            Spacer(Modifier.height(8.dp * scale))

            Column(
                modifier            = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp * scale),
            ) {
                if (shown.isEmpty()) {
                    NxText(
                        text     = strings.text("widget.checklist.empty"),
                        style    = NxType.bodySmall.scaled(scale),
                        color    = NxInk.quiet,
                        modifier = Modifier.padding(vertical = 8.dp * scale),
                    )
                } else {
                    shown.forEach { item ->
                        ChecklistRow(item, scale, onToggle = { toggle(item.id) }, onDelete = { delete(item.id) })
                    }
                }
            }

            Spacer(Modifier.height(8.dp * scale))
            AddRow(scale) { add(it) }
        }
    }
}

@Composable
private fun ChecklistRow(item: ChecklistItem, scale: Float, onToggle: () -> Unit, onDelete: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier          = Modifier.fillMaxWidth().padding(vertical = 3.dp * scale),
    ) {
        Symbol(icon = if (item.done) NxIcon.CheckBox else NxIcon.CheckBoxOutlineBlank,
            contentDescription = null,
            tint               = if (item.done) NxColor.lead() else NxInk.quiet,
            modifier           = Modifier.size(20.dp * scale).clip(RoundedCornerShape(4.dp)).clickable(onClick = onToggle),
        )
        Spacer(Modifier.width(10.dp * scale))
        NxText(
            text       = item.text,
            style      = NxType.bodyMedium.scaled(scale),
            color      = if (item.done) NxInk.quiet else NxInk.main,
            textDecoration = if (item.done) TextDecoration.LineThrough else null,
            maxLines   = 2,
            overflow   = TextOverflow.Ellipsis,
            modifier   = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp * scale))
        Symbol(icon = NxIcon.Close,
            contentDescription = null,
            tint               = NxInk.quiet,
            modifier           = Modifier.size(16.dp * scale).clip(RoundedCornerShape(4.dp)).clickable(onClick = onDelete),
        )
    }
}

@Composable
private fun AddRow(scale: Float, onAdd: (String) -> Unit) {
    val strings = nexiraStrings()
    var draft by remember { mutableStateOf("") }
    fun commit() {
        onAdd(draft)
        draft = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        NxBasicTextField(
            value           = draft,
            onValueChange   = { draft = it },
            singleLine      = true,
            textStyle       = NxType.bodyMedium.scaled(scale).copy(color = NxInk.main),
            cursorBrush     = SolidColor(NxColor.lead()),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = KeyboardActionHandler { commit() },
            modifier        = Modifier.weight(1f),
            decorationBox   = { inner ->
                if (draft.isEmpty()) {
                    NxText(
                        text  = strings.text("widget.checklist.add"),
                        style = NxType.bodyMedium.scaled(scale),
                        color = NxInk.quiet,
                    )
                }
                inner()
            },
        )
        Spacer(Modifier.width(6.dp * scale))
        Box(
            contentAlignment = Alignment.Center,
            modifier         = Modifier
                .size(24.dp * scale)
                .clip(NxShapes.control)
                .clickable(onClick = { commit() }),
        ) {
            Symbol(icon = NxIcon.Add,
                contentDescription = null,
                tint               = NxColor.lead(),
                modifier           = Modifier.size(18.dp * scale),
            )
        }
    }
}
