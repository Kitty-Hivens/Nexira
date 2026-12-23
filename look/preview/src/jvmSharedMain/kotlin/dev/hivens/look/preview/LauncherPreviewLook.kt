package dev.hivens.look.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import dev.hivens.look.colour.api.Colour
import dev.hivens.look.feedback.api.Feedback
import dev.hivens.look.feedback.nx.nxFeedbackAnswers
import dev.hivens.look.icon.api.Icon
import dev.hivens.look.icon.google.rounded.googleRoundedIcons
import dev.hivens.look.motion.api.Motion
import dev.hivens.look.motion.nx.nxMotionAnswers
import dev.hivens.look.preview.api.PreviewLook
import dev.hivens.look.shape.api.Shape
import dev.hivens.look.shape.rounded.roundedShapeAnswers
import dev.hivens.look.stroke.api.Stroke
import dev.hivens.look.stroke.nx.nxStrokeAnswers
import dev.hivens.look.surface.api.Surface
import dev.hivens.look.surface.nx.nxSurfaceAnswers
import dev.hivens.look.timing.api.Timing
import dev.hivens.look.timing.nx.nxTimingAnswers
import dev.hivens.look.type.api.Type
import dev.hivens.look.type.nx.nxTypeAnswers
import dev.hivens.themes.api.colourAnswers

/**
 * Previews and tests draw as the launcher does before anyone chooses anything: as nx answers, with the
 * rounded corners and the icons of the library the launcher ships, in [NeutralTheme]. What draws one theme on purpose provides its
 * colours inside.
 */
class LauncherPreviewLook : PreviewLook {
    @Composable
    override fun Provide(dark: Boolean, reduceMotion: Boolean, content: @Composable () -> Unit) = CompositionLocalProvider(
        Colour.local provides remember(dark) { NeutralTheme.scheme(dark).colourAnswers() },
        Motion.local provides nxMotionAnswers(reduceMotion),
        Shape.local provides roundedShapeAnswers(),
        Stroke.local provides nxStrokeAnswers(),
        Surface.local provides nxSurfaceAnswers(),
        Timing.local provides nxTimingAnswers(),
        Feedback.local provides nxFeedbackAnswers(),
        Type.local provides nxTypeAnswers(),
        Icon.local provides googleRoundedIcons(),
        content = content,
    )
}
