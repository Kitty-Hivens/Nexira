package dev.hivens.library.page

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk

@Serializable
data class LibraryHeaderProps(
    @PropLabel("widget.library.header.title") val title: String = "",
    @PropLabel("widget.library.header.subtitle") val subtitle: String = "",
    // Hidden by default: the top-bar breadcrumb already names the location, so the
    // in-screen title/subtitle is a duplicate. Flip on per-layout to bring it back.
    @PropLabel("widget.library.header.show") val show: Boolean = false,
)

@Widget(id = "library.header", displayName = "widget.library.header", propsClass = LibraryHeaderProps::class)
@Composable
fun LibraryHeader(instance: WidgetInstance) {
    val p = instance.rememberProps<LibraryHeaderProps>()
    if (!p.show) return
    val s = strings(LibraryPageModule.ID)
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        NxText(
            text       = p.title.ifBlank { s.text("libraryHeaderTitle") },
            style      = NxType.headlineSmall,
            color      = NxInk.main,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        NxText(
            text  = p.subtitle.ifBlank { s.text("libraryHeaderSubtitle") },
            style = NxType.bodyMedium,
            color = NxInk.quiet,
        )
    }
}
