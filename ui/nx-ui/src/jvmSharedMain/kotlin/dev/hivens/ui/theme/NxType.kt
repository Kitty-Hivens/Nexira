package dev.hivens.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import dev.hivens.look.type.api.TextRole
import dev.hivens.look.type.api.Type

/**
 * The kit's text roles: each a size, line height and tracking of the kit's own, drawn in the face the type axis answers
 * for its role (display, heading, title, body, label), asked where the text is drawn and set by nothing around it. A
 * face's weight and style replace the role's where the face gives one. Where the interface's own words leave the
 * interface face, every role is drawn in the face that covers them ([ProvideInterfaceText]).
 *
 * The sizes are Material 3's type scale, kept as numbers the kit owns, so a component reads them the same with or
 * without anything of Material around it.
 */
object NxType {
    val displayLarge: TextStyle @Composable get() = role(TextRole.Display, Scale.displayLarge)
    val displayMedium: TextStyle @Composable get() = role(TextRole.Display, Scale.displayMedium)
    val displaySmall: TextStyle @Composable get() = role(TextRole.Display, Scale.displaySmall)
    val headlineLarge: TextStyle @Composable get() = role(TextRole.Heading, Scale.headlineLarge)
    val headlineMedium: TextStyle @Composable get() = role(TextRole.Heading, Scale.headlineMedium)
    val headlineSmall: TextStyle @Composable get() = role(TextRole.Heading, Scale.headlineSmall)
    val titleLarge: TextStyle @Composable get() = role(TextRole.Title, Scale.titleLarge)
    val titleMedium: TextStyle @Composable get() = role(TextRole.Title, Scale.titleMedium)
    val titleSmall: TextStyle @Composable get() = role(TextRole.Title, Scale.titleSmall)
    val bodyLarge: TextStyle @Composable get() = role(TextRole.Body, Scale.bodyLarge)
    val bodyMedium: TextStyle @Composable get() = role(TextRole.Body, Scale.bodyMedium)
    val bodySmall: TextStyle @Composable get() = role(TextRole.Body, Scale.bodySmall)
    val labelLarge: TextStyle @Composable get() = role(TextRole.Label, Scale.labelLarge)
    val labelMedium: TextStyle @Composable get() = role(TextRole.Label, Scale.labelMedium)
    val labelSmall: TextStyle @Composable get() = role(TextRole.Label, Scale.labelSmall)

    /** The look's monospace family, for code, hashes and the console. */
    val mono: FontFamily @Composable get() = Type.mono.family()
}

/** The sizes of the roles, read once off Material 3's scale and held here. */
private val Scale = Typography()

/** [metrics] drawn in the face the type axis answers for [role], or the one the interface's words need. */
@Composable
private fun role(role: TextRole, metrics: TextStyle): TextStyle {
    val face = Type.face(role)
    val family = familyForText(LocalInterfaceText.current) ?: face.family()
    return remember(metrics, face, family) {
        metrics.copy(fontFamily = family, fontWeight = face.weight ?: metrics.fontWeight, fontStyle = face.style ?: metrics.fontStyle)
    }
}

/** The sample of the interface's own words [ProvideInterfaceText] gave, empty outside any. */
internal val LocalInterfaceText = compositionLocalOf { "" }

/**
 * A sample of the interface's own words for [content]: where the type axis has a face of its own for their script,
 * every text role is drawn in it, which is the only way a language the interface face cannot cover stays inside the
 * look rather than borrowing whatever fonts the system happens to have. A preview inside it keeps the same sample.
 */
@Composable
fun ProvideInterfaceText(text: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalInterfaceText provides text, content = content)
}
