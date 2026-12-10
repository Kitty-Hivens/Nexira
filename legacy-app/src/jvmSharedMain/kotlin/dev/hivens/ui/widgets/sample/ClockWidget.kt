package dev.hivens.ui.widgets.sample

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.LocalPlane
import dev.hivens.ui.widgets.AdaptiveWidget
import dev.hivens.ui.widgets.scaled
import dev.hivens.ui.theme.toWidgetColorOrNull
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropColor
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor

@Serializable
enum class ClockMode { Analog, Digital, Both }

@Serializable
data class ClockProps(
    @PropLabel("widget.home.new.clock.mode") val mode: ClockMode = ClockMode.Both,
    @PropLabel("widget.home.new.clock.format24h") val format24h: Boolean = true,
    @PropLabel("widget.home.new.clock.showSeconds") val showSeconds: Boolean = true,
    @PropLabel("widget.home.new.clock.title") val title: String = "",
    @PropLabel("widget.home.new.clock.faceSize") @PropRange(80.0, 200.0) val faceSize: Int = 140,
    @PropLabel("widget.home.new.clock.accent") @PropColor val accent: String = "",
)

// Analog + digital clock with a once-per-second second hand. Theme-aware: the dial
// is a card on the widget's plane, hands read the main ink, accent (second hand / hub)
// reads the accent prop or falls back to the theme's lead colour. Per-second tick recomposes
// only the Canvas + the digital time line; the surrounding card stays
// still.
@Widget(
    id = "home.new.clock",
    // The size the dial is drawn for, and how far it scales. These were the
    // reference passed to AdaptiveWidget plus its own 0.4 and 4 scale bounds,
    // which lived only in the body and so were a number the editor could not read.
    minWidth = 80, minHeight = 92,
    prefWidth = 200, prefHeight = 230,
    maxWidth = 800, maxHeight = 920,
    displayName = "widget.home.new.clock",
    propsClass = ClockProps::class,
)
@Composable
fun ClockWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Panel, borderWidthDp = 0f) {
    ClockWidgetBody(instance)
}

@Composable
private fun ClockWidgetBody(instance: WidgetInstance) {
    val p = instance.rememberProps<ClockProps>()
    val accent = p.accent.toWidgetColorOrNull()
    // Formatted in the launcher's language, not the machine's: the weekday and
    // month names below sit inside a Russian shell on an English Windows unless
    // the locale is passed, and the AM/PM marker has the same problem.
    val locale = nexiraStrings().locale
    val timeFormatter = remember(p.format24h, p.showSeconds, locale) {
        DateTimeFormatter.ofPattern(
            buildString {
                append(if (p.format24h) "HH:mm" else "hh:mm")
                if (p.showSeconds) append(":ss")
                if (!p.format24h) append(" a")
            },
            locale,
        )
    }
    val dateFormatter = remember(locale) { DateTimeFormatter.ofPattern("EEE, d MMM", locale) }

    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            // Tick once per second, aligned to the next second boundary so the
            // hand steps cleanly on the second (quartz-style) rather than
            // drifting or double-stepping. A continuous sweep would need
            // per-frame recomposition, which a background clock does not earn.
            delay((1000L - now.nano / 1_000_000L).milliseconds)
        }
    }

    AdaptiveWidget { scale ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp * scale, vertical = 14.dp * scale),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (p.title.isNotBlank()) {
                NxText(
                    text       = p.title,
                    style      = NxType.labelLarge.scaled(scale),
                    color      = NxInk.quiet,
                    fontWeight = FontWeight.Medium,
                    modifier   = Modifier.align(Alignment.Start),
                )
                Spacer(Modifier.height(10.dp * scale))
            }

            if (p.mode != ClockMode.Digital) {
                ClockFace(
                    time           = now,
                    showSeconds    = p.showSeconds,
                    accentOverride = accent,
                    modifier       = Modifier.size(p.faceSize.dp * scale),
                )
                Spacer(Modifier.height(10.dp * scale))
            }

            if (p.mode != ClockMode.Analog) {
                NxText(
                    text       = timeFormatter.format(now),
                    style      = NxType.titleLarge.scaled(scale),
                    color      = NxInk.main,
                    fontWeight = FontWeight.Light,
                )
                NxText(
                    text  = dateFormatter.format(now),
                    style = NxType.bodySmall.scaled(scale),
                    color = NxInk.quiet,
                )
            }
        }
    }
}

@Composable
private fun ClockFace(
    time: LocalDateTime,
    showSeconds: Boolean,
    accentOverride: Color?,
    modifier: Modifier = Modifier,
) {
    // Read before the dial's own plane is entered: the rim fades toward what holds it.
    val holder = LocalPlane.current?.color ?: NxColor.page

    NxSurface(
        kind          = SurfaceKind.Card,
        modifier      = modifier,
        shape         = CircleShape,
        // The rim is drawn on the canvas, so the surface's own hairline would double it.
        borderWidthDp = 0f,
    ) {
        val dialColor   = LocalPlane.current?.color ?: holder
        val rimColor    = NxColor.wash(NxInk.line, 0.50f)
        val markerColor = NxColor.wash(NxInk.quiet, 0.75f)
        val hourColor   = NxInk.main
        val minuteColor = NxInk.main
        val secondColor = accentOverride ?: NxColor.lead()

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(dialColor, lerp(dialColor, holder, 0.15f)),
                    ),
                ),
        ) {
            val radius = min(size.width, size.height) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Rim
            drawCircle(color = rimColor, radius = radius - 1f, center = center, style = Stroke(width = 2f))

            // Hour markers: long at 12/3/6/9, short elsewhere
            for (i in 0 until 12) {
                val angle = i * 30.0
                val isMajor = i % 3 == 0
                val outer = radius - 6f
                val inner = if (isMajor) radius - 18f else radius - 12f
                val rad = Math.toRadians(angle - 90)
                val sx = center.x + cos(rad).toFloat() * outer
                val sy = center.y + sin(rad).toFloat() * outer
                val ex = center.x + cos(rad).toFloat() * inner
                val ey = center.y + sin(rad).toFloat() * inner
                drawLine(
                    color       = markerColor,
                    start       = Offset(sx, sy),
                    end         = Offset(ex, ey),
                    strokeWidth = if (isMajor) 2.5f else 1.5f,
                    cap         = StrokeCap.Round,
                )
            }

            val hour   = (time.hour % 12) + time.minute / 60f
            val minute = time.minute + time.second / 60f
            val second = time.second + time.nano / 1_000_000_000f

            // Hour hand
            rotate(degrees = hour * 30f - 90f, pivot = center) {
                drawLine(
                    color       = hourColor,
                    start       = center,
                    end         = Offset(center.x + radius * 0.50f, center.y),
                    strokeWidth = 5f,
                    cap         = StrokeCap.Round,
                )
            }
            // Minute hand
            rotate(degrees = minute * 6f - 90f, pivot = center) {
                drawLine(
                    color       = minuteColor,
                    start       = center,
                    end         = Offset(center.x + radius * 0.72f, center.y),
                    strokeWidth = 3.5f,
                    cap         = StrokeCap.Round,
                )
            }
            // Second hand (counter-weighted) -- only when the showSeconds
            // prop is on.
            if (showSeconds) {
                rotate(degrees = second * 6f - 90f, pivot = center) {
                    drawLine(
                        color       = secondColor,
                        start       = Offset(center.x - radius * 0.12f, center.y),
                        end         = Offset(center.x + radius * 0.82f, center.y),
                        strokeWidth = 1.5f,
                        cap         = StrokeCap.Round,
                    )
                }
            }

            // Hub
            drawCircle(color = secondColor, radius = 4.5f, center = center)
            drawCircle(color = dialColor,   radius = 2.0f, center = center)
        }
    }
}
