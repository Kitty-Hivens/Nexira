package dev.hivens.ui.theme

import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLocalization
import androidx.compose.ui.platform.PlatformLocalization
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Strings
import dev.hivens.ui.nx.NxUi
import dev.hivens.ui.nx.PointerMenu

@Composable
internal actual fun ThemedContextMenu(content: @Composable () -> Unit) {
    val translator = LocalTranslator.current
    val words = remember(translator) { FieldMenuWords(translator.strings(NxUi.ID)) }
    CompositionLocalProvider(LocalContextMenuRepresentation provides PointerMenu, LocalLocalization provides words, content = content)
}

/** What foundation calls the items of a text field's menu. It makes them itself, so no caller has a chance to name them. */
private class FieldMenuWords(strings: Strings) : PlatformLocalization {
    override val copy: String = strings.text("fieldMenuCopy")
    override val cut: String = strings.text("fieldMenuCut")
    override val paste: String = strings.text("fieldMenuPaste")
    override val selectAll: String = strings.text("fieldMenuSelectAll")
}
