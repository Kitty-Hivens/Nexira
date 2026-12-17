package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings

/**
 * Why a pack was not installed, as a page says it. [refusedLoader] is the loader this device cannot install, or null
 * for a failure nobody foresaw, whose own message is English and belongs to the notice and the log.
 */
@Composable
fun installFailureText(refusedLoader: String?): String = strings(PackUiKitModule.ID).installFailure(refusedLoader)

internal fun Strings.installFailure(refusedLoader: String?): String =
    if (refusedLoader == null) text("packInstallFailed") else text("packInstallLoaderRefused", loaderLabel(refusedLoader))
