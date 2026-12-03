package dev.hivens.ui.host.previews

import dev.hivens.widget.api.WidgetPreviewer

/** How the launcher draws a gallery's pictures where it runs, which every window provides as the kernel's previewer. */
expect val HostWidgetPreviewer: WidgetPreviewer
