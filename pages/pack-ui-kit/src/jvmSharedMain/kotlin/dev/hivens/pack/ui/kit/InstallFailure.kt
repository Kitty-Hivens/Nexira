package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.launcher.ArchiveFault

/**
 * Why a pack was not installed, as a page says it. [refusedLoader] is the loader this device cannot install, or null
 * for a failure nobody foresaw, whose own message is English and belongs to the notice and the log.
 */
@Composable
fun installFailureText(refusedLoader: String?): String = strings(PackUiKitModule.ID).installFailure(refusedLoader)

/** [installFailureText] for a pack that came as a file, where [archive] says what is wrong with the file if that is why. */
@Composable
fun importFailureText(refusedLoader: String?, archive: ArchiveFault?): String =
    strings(PackUiKitModule.ID).installFailure(refusedLoader, archive)

/** [importFailureText] outside a composition, for a notification. The receiver is the localized strings of this module. */
fun Strings.installFailure(refusedLoader: String?, archive: ArchiveFault? = null): String = when {
    refusedLoader != null -> text("packInstallLoaderRefused", loaderLabel(refusedLoader))
    archive == ArchiveFault.Damaged -> text("packInstallArchiveDamaged")
    archive == ArchiveFault.NotAPack -> text("packInstallNotAPack")
    else -> text("packInstallFailed")
}
