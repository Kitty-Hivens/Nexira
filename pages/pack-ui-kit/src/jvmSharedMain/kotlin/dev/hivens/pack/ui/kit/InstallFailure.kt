package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.packs.api.ArchiveFault

/**
 * Why a pack was not installed, as a page says it. [refusedLoader] is the loader this device cannot install, or null
 * for a failure nobody foresaw, whose own message is English and belongs to the notice and the log.
 */
@Composable
fun installFailureText(refusedLoader: String?): String = strings(PackUiKitModule.ID).installFailure(refusedLoader?.let { loaderLabel(it) })

/** [installFailureText] for a pack that came as a file, where [archive] says what is wrong with the file if that is why. */
@Composable
fun importFailureText(refusedLoader: String?, archive: ArchiveFault?): String =
    strings(PackUiKitModule.ID).installFailure(refusedLoader?.let { loaderLabel(it) }, archive)

/** [importFailureText] outside a composition, with [refused] the name of the loader. The receiver is the localized strings of this module. */
internal fun Strings.installFailure(refused: String?, archive: ArchiveFault? = null): String = when {
    refused != null -> text("packInstallLoaderRefused", refused)
    archive == ArchiveFault.Damaged -> text("packInstallArchiveDamaged")
    archive == ArchiveFault.NotAPack -> text("packInstallNotAPack")
    else -> text("packInstallFailed")
}
