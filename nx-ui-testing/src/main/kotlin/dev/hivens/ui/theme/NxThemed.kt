package dev.hivens.ui.theme

import androidx.compose.runtime.Composable
import dev.hivens.look.manager.api.LocalLookProvision
import dev.hivens.look.manager.api.LookProvision
import dev.hivens.look.preview.api.PreviewLook
import dev.hivens.themes.api.Theme
import dev.hivens.themes.api.ThemePreview

/**
 * [content] drawn in [theme], in its dark scheme or its light one by [dark]: the theme's answers provided
 * for the colour axis ([ThemePreview]), whatever the look around answers. For a render of a component in
 * one theme. [interfaceText] decides the interface face ([ProvideInterfaceText]), null takes the face the
 * look around answers.
 *
 * Every other axis is drawn as the look around answers it, and where none is around as the [PreviewLook]
 * on the class path answers it, with decorative movement held still by [reduceMotion].
 */
@Composable
fun NxThemed(
    theme: Theme,
    dark: Boolean = true,
    interfaceText: String? = null,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val preview = if (LocalLookProvision.current === LookProvision.NONE) PreviewLook.found else null
    if (preview == null) {
        ThemePreview(theme, dark) { Bridged(interfaceText, content) }
    } else {
        preview.Provide(dark, reduceMotion) { ThemePreview(theme, dark) { Bridged(interfaceText, content) } }
    }
}

@Composable
private fun Bridged(interfaceText: String?, content: @Composable () -> Unit) =
    if (interfaceText == null) content() else ProvideInterfaceText(interfaceText, content)
