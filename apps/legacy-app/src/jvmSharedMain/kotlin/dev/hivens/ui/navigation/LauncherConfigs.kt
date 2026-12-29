package dev.hivens.ui.navigation

import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ConfigId

/** The launcher's own compositions, and the console's one config. */
object LauncherConfigs {
    /** The composition the launcher's window draws. */
    val Composition = CompositionName("launcher")

    /** Its one config, the frame around the pages host. */
    val Main = ConfigId("main")

    /** The console's composition, in a window of its own, and its one config. */
    val ConsoleComposition = CompositionName("console")
    val Console = ConfigId("console")
}
