package dev.hivens.editor.decoration

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.editor.editorStrings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Status
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind

/**
 * What the editor draws for a widget whose kind is not in the registry: renamed, removed, or brought by a module that
 * is not loaded. Nobody else sees it, and the record keeps its props and children, so the widget comes back as it was
 * when its module does. It stands in the same chrome as any widget, so it is moved and removed the same way. The kind is
 * shown as it is stored, a technical id and not a word to translate, so a report can say which widget went missing.
 */
@Composable
fun UnsupportedWidgetPlaceholder(instance: WidgetInstance) {
    val s = editorStrings()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, NxColor.status(Status.Error).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .background(NxColor.status(Status.Error).copy(alpha = 0.08f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Symbol(NxIcon.Warning,
            contentDescription = null,
            tint = NxColor.status(Status.Error),
            modifier = Modifier.size(18.dp),
        )
        Column(Modifier.weight(1f)) {
            NxText(
                s.text("editorUnsupportedWidget"),
                color = NxColor.status(Status.Error),
                style = NxType.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            NxText(
                instance.kind.value,
                color = NxInk.quiet,
                style = NxType.labelSmall,
                fontFamily = NxType.mono,
            )
        }
    }
}

/**
 * The declaration the editor's chrome is handed for a widget of a [kind] the registry does not have: nothing declared,
 * no slots it could draw, and removable, since nothing this build knows depends on it.
 */
internal data class UnknownWidget(override val kind: WidgetKind) : WidgetDescriptor {
    override val displayName: String get() = kind.value
    override val removable: Boolean get() = true

    @Composable
    override fun Render(instance: WidgetInstance) = Unit
}
