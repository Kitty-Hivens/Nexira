package dev.hivens.pack.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import dev.hivens.i18n.api.strings
import dev.hivens.pack.ui.kit.LaunchControl
import dev.hivens.packs.api.PackInstance
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon

/** A section of a pack's page, in the order they are shown. */
enum class PackSection(val icon: IconKey, private val label: String) {
    Content(NxIcon.Widgets, "packDetailTabContent"),
    Files(NxIcon.FolderOpen, "packDetailTabFiles"),
    Worlds(NxIcon.Public, "packDetailTabWorlds"),
    Logs(NxIcon.Description, "packDetailTabLogs"),
    ;

    /** What it is called on the page. */
    val title: String @Composable get() = strings(PackPageModule.ID).text(label)
}

/** What a pack's page is made of, for the style that draws it. A style places each of these and keeps none. */
interface PackPageParts {
    val pack: PackInstance

    /** Whether the pack can be played, and why not in words a control can show. */
    val launch: LaunchControl

    /** The sections there are. The worlds are absent where no module draws them. */
    val sections: List<PackSection>
    val section: PackSection
    fun show(section: PackSection)
    fun openSettings()
    fun openFolder()

    /** The pack's note, how it came to be, until the person closes it. Nothing for a pack without one, and no room taken. */
    @Composable
    fun Note(modifier: Modifier)

    /** The section on screen. It draws no plane, so it stands on the style's, and fills the room it is given. */
    @Composable
    fun Section(modifier: Modifier)
}

internal val LocalPackPageParts = compositionLocalOf<PackPageParts?> { null }

/** The parts of the page this is drawn on, or null outside of one. Read by the widget of a style. */
@Composable
fun packPageParts(): PackPageParts? = LocalPackPageParts.current
