package dev.hivens.pack.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import dev.hivens.widget.model.Widget

/** What the page draws in the places its style leaves for it. */
internal class PackPageBody(val section: @Composable () -> Unit, val note: @Composable () -> Unit)

internal val LocalPackPageBody = compositionLocalOf<PackPageBody?> { null }

/** The section on screen, see [dev.hivens.pack.page.api.PackPageWidgets.Section]. */
@Widget(id = "pack.page.section", enter = "none", removable = false)
@Composable
fun PackPageSectionWidget() {
    LocalPackPageBody.current?.section?.invoke()
}

/** The pack's note, see [dev.hivens.pack.page.api.PackPageWidgets.Note]. */
@Widget(id = "pack.page.note", enter = "none", removable = false)
@Composable
fun PackPageNoteWidget() {
    LocalPackPageBody.current?.note?.invoke()
}

/** The sections of the page. [label] is a key into this module's strings. */
internal enum class PackSection(val icon: String, val label: String) {
    Content("widgets", "packDetailTabContent"),
    Files("folder_open", "packDetailTabFiles"),
    Worlds("public", "packDetailTabWorlds"),
    Logs("description", "packDetailTabLogs"),
}
