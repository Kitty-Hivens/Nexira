package dev.hivens.ui.host.previews

import androidx.compose.runtime.remember
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetPreview
import dev.hivens.widget.api.WidgetPreviewHost
import dev.hivens.widget.api.WidgetPreviewer
import dev.hivens.widget.model.WidgetKind

// Compose on Android has no off-screen scene to compose a widget into outside the
// surface it belongs to, so every tile shows its letter, which is what a widget that
// cannot be drawn there already gets.
actual val HostWidgetPreviewer: WidgetPreviewer = WidgetPreviewer { remember { LetterPreviewHost } }

private object LetterPreviewHost : WidgetPreviewHost {
    override fun peek(kind: WidgetKind): WidgetPreview = WidgetPreview.Refused
    override suspend fun draw(kind: WidgetKind, descriptor: WidgetDescriptor) = Unit
    override fun close() = Unit
}
