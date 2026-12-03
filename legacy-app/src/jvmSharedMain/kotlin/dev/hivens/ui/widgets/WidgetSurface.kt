package dev.hivens.ui.widgets

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.PolygonShape
import dev.hivens.ui.surface.SmoothedRectShape
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.surface.defaultOpacity
import dev.hivens.widget.api.WidgetSurfaceRenderer
import dev.hivens.widget.model.FillSource
import dev.hivens.widget.model.SurfaceShape
import dev.hivens.widget.model.SurfaceSpec
import dev.hivens.widget.model.parseFill
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.PlateOutline
import dev.hivens.ui.theme.plateOutline
import dev.hivens.ui.theme.plateSurface

/**
 * Paints a widget's own surface: the seven values of a [SurfaceSpec], rendered by the
 * library surface rather than by a second mechanism beside it.
 *
 * This is the one place the persisted description meets the renderer. It was two
 * places, and neither described a whole plane: the kernel's backing drew a glass card
 * with its own corner and its own opacity, while a widget that wanted a card of its own
 * drew one directly. Turning the backing up therefore added a second plane behind the
 * first rather than changing the one on screen, which is the shape of "the knob moves
 * something other than what I am looking at".
 *
 * A field the spec leaves empty takes what the look answers for a widget's plate: the
 * shape axis's corners ([plateOutline]) and the surface axis's opacity and edge
 * ([plateSurface]). A value the spec names is drawn as named. The shadow and the blur
 * are the widget's own, and none where it names none.
 *
 * Padding is NOT here. It moved to [dev.hivens.widget.model.Placement.padding] and is
 * applied by the slot wrapper as an outer inset, so it reserves space around the
 * widget rather than shrinking the plane, and so a widget that paints its own plane
 * (which never reaches this function) gets spacing too.
 */
@Composable
fun WidgetSurface(spec: SurfaceSpec, content: @Composable () -> Unit) {
    val fill = parseFill(spec.fill)
    val plate = plateSurface
    NxSurface(
        kind = fill.kind(),
        shape = spec.shape.toShape(plateOutline),
        opacity = spec.opacity ?: plate.opacity,
        // None where the widget names none, never the kind's. A widget asking only for
        // a translucent plate once got the chrome's 18dp of frosted glass it never
        // requested, under the whole home surface, because an empty radius fell
        // through to the plane's kind.
        blurDp = spec.blurDp ?: 0f,
        // The plate's edge, never the kind's, for the same reason.
        borderWidthDp = spec.border.widthDp ?: plate.edgeDp,
        borderColor = borderColor(spec),
        shadowDp = spec.shadowDp ?: 0f,
        fillColor = (fill as? FillSource.Literal)?.let { Color(it.argb) },
    ) { content() }
}

/** How the launcher draws a widget's plane, [WidgetSurface], as the kernel asks for it. */
object WidgetSurfaces : WidgetSurfaceRenderer {
    @Composable
    override fun invoke(surface: SurfaceSpec, content: @Composable () -> Unit) = WidgetSurface(surface, content)

    /** The plate's opacity, or else the kind's the fill names. */
    @Composable
    override fun defaultOpacity(surface: SurfaceSpec): Float = plateSurface.opacity ?: parseFill(surface.fill).kind().defaultOpacity()
}

/**
 * Which surface a fill names. A literal colour still passes a kind, because the kind
 * still decides the step its content reads against and the edge and shadow it gets.
 */
private fun FillSource.kind(): SurfaceKind = when (this) {
    is FillSource.Named -> when (name) {
        "field" -> SurfaceKind.Field
        "panel" -> SurfaceKind.Panel
        "popup" -> SurfaceKind.Popup
        "chrome" -> SurfaceKind.Chrome
        else -> SurfaceKind.Card
    }
    // A widget's own plane is an item sitting in its slot, so a card is what an
    // unnamed one is.
    else -> SurfaceKind.Card
}

/** The hairline's colour, when the spec names one. Null lets the bevel derive its own. */
@Composable
private fun borderColor(spec: SurfaceSpec): Color? {
    val opacity = spec.border.opacity
    val base = when (val source = parseFill(spec.border.color)) {
        is FillSource.Literal -> Color(source.argb)
        is FillSource.Named -> NxInk.line
        FillSource.Inherit -> if (opacity != null) NxInk.line else return null
    }
    return if (opacity != null) base.copy(alpha = opacity.coerceIn(0f, 1f)) else base
}

/**
 * The outline a shape record describes, each field it leaves unsaid answered by the
 * look's [plate] outline.
 *
 * Blank and "round" both take the per-corner values, which fall back to the plate's
 * corner one field at a time. That is what lets a plane be square on one side
 * and rounded on the other without a second set of fields. A kind this does not answer
 * lands on the same rounded shape rather than on a rectangle, because an unknown kind is
 * a newer file being read by an older build and the rounded shape is the safer guess.
 *
 * A smoothing, named or the plate's, switches the rounded rect to a squircle. It is a
 * different curve, not a different radius, so it needs an outline `RoundedCornerShape`
 * cannot cut, which is why smoothing sat in the record unread until the shapes library
 * arrived with it. Zero keeps the cheaper shape. A star's points and depth and a
 * polygon's sides are what makes each one, so they stay this function's own.
 */
private fun SurfaceShape.toShape(plate: PlateOutline): Shape {
    val fallback = plate.corner.value
    val smooth = smoothing ?: plate.smoothing
    return when (kind.trim().lowercase()) {
        "circle" -> CircleShape
        "pill" -> RoundedCornerShape(percent = 50)
        "rect" -> RoundedCornerShape(0.dp)
        "star" -> PolygonShape(
            points = points ?: 5,
            innerRadius = innerRadius ?: 0.5f,
            rounding = pointRounding ?: plate.pointRounding,
            smoothing = smooth,
        )
        "polygon" -> PolygonShape(
            points = points ?: 6,
            innerRadius = 1f,
            rounding = pointRounding ?: plate.pointRounding,
            smoothing = smooth,
        )
        else -> if (smooth > 0f) {
            SmoothedRectShape(
                topStartDp = corners.topStart(fallback),
                topEndDp = corners.topEnd(fallback),
                bottomEndDp = corners.bottomEnd(fallback),
                bottomStartDp = corners.bottomStart(fallback),
                smoothing = smooth,
            )
        } else {
            RoundedCornerShape(
                topStart = corners.topStart(fallback).dp,
                topEnd = corners.topEnd(fallback).dp,
                bottomEnd = corners.bottomEnd(fallback).dp,
                bottomStart = corners.bottomStart(fallback).dp,
            )
        }
    }
}
