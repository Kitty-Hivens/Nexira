package dev.hivens.filepicker.api

import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel

/** The file picker API: the system dialog of a window ([FilePickerKeys], [pickFiles]) and the picked files as files on disk ([PickedCopies]). */
object FilePickerApi {
    const val ID: String = "nexira.file.picker"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.filePickerApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

object FilePickerKeys {
    const val PICK_ID: String = "window.pick.files"

    /**
     * Opens the system dialog for files or a folder over the window this is fired in. Use [pickFiles]. Absent where the
     * build opens no dialogs, and a control that needs it is disabled.
     */
    val Pick: CommandKey<FilePick> = CommandKey(PICK_ID, ScopeLevel.Window)
}
