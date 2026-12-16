@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTextApi::class)

package dev.hivens.mottie

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.platform.Typeface
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Properties
import kotlinx.coroutines.flow.drop
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontVariation as SkiaVariation

/** The launcher's words, in Russian. */
object Words {
    private val table = Properties().apply { resource("mottie/words.properties").reader().use(::load) }
    operator fun get(key: String): String = table.getProperty(key) ?: key
}

/** Whether the light scheme is on, for the switch in the corner. */
val LocalLight = staticCompositionLocalOf<MutableState<Boolean>> { error("outside of Mottie") }

/** Material as Google ships it: its own two schemes, its expressive motion, and Roboto Flex. [black] makes the dark one black. */
@Composable
fun MottieTheme(startLight: Boolean, onLight: (Boolean) -> Unit = {}, black: Boolean = false, scale: Float = 1f, content: @Composable () -> Unit) {
    val light = remember { mutableStateOf(startLight) }
    LaunchedEffect(light) { snapshotFlow { light.value }.drop(1).collect { onLight(it) } }
    CompositionLocalProvider(LocalLight provides light) {
        MaterialExpressiveTheme(
            colorScheme = remember(light.value, black) { if (light.value) expressiveLightColorScheme() else if (black) blackColorScheme() else darkColorScheme() },
            motionScheme = MotionScheme.expressive(),
            typography = remember { Typography().inRoboto() },
        ) {
            Surface(color = MaterialTheme.colorScheme.surface) { Scaled(scale, content) }
        }
    }
}

/** Draws [content] larger or smaller, and no larger than leaves a page the room it is laid out for. */
@Composable
private fun Scaled(scale: Float, content: @Composable () -> Unit) = BoxWithConstraints {
    val density = LocalDensity.current
    val most = (maxWidth / LEAST_WIDTH).coerceAtLeast(1f)
    CompositionLocalProvider(LocalDensity provides Density(density.density * scale.coerceAtMost(most), density.fontScale), content)
}

/** The narrowest a page is laid out for, which is the least the window can be. */
private val LEAST_WIDTH = 760.dp

/** The dark scheme on black. The planes over it keep the distance they have from each other. */
internal fun blackColorScheme(): ColorScheme = darkColorScheme(
    background = Color.Black, surface = Color.Black, surfaceDim = Color.Black, surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0D0C10), surfaceContainer = Color(0xFF131217), surfaceContainerHigh = Color(0xFF1B1A20), surfaceContainerHighest = Color(0xFF26242B),
)

/**
 * A colour of the scheme that moves to the next when what it says changes, and is there at once when the scheme does.
 * The whole interface changes its scheme in one frame, and a colour on its way there would be seen lagging behind.
 */
@Composable
fun animateInScheme(colour: Color, spec: AnimationSpec<Color> = spring()): State<Color> =
    key(MaterialTheme.colorScheme) { animateColorAsState(colour, spec) }

private val Roboto = FontFamily(
    listOf("regular" to FontWeight.Normal, "medium" to FontWeight.Medium, "bold" to FontWeight.Bold).map { (name, weight) ->
        Font("roboto-flex-$name", resource("composeResources/dev.hivens.look.type.nx.generated.resources/font/roboto_flex_$name.ttf").readBytes(), weight)
    },
)

private fun Typography.inRoboto(): Typography {
    fun TextStyle.r(weight: FontWeight? = null) = copy(fontFamily = Roboto, fontWeight = weight ?: fontWeight)
    return copy(
        displayLarge = displayLarge.r(FontWeight.Bold), displayMedium = displayMedium.r(FontWeight.Bold), displaySmall = displaySmall.r(FontWeight.Bold),
        headlineLarge = headlineLarge.r(FontWeight.Bold), headlineMedium = headlineMedium.r(FontWeight.Bold), headlineSmall = headlineSmall.r(FontWeight.Bold),
        titleLarge = titleLarge.r(FontWeight.Bold), titleMedium = titleMedium.r(), titleSmall = titleSmall.r(),
        bodyLarge = bodyLarge.r(), bodyMedium = bodyMedium.r(), bodySmall = bodySmall.r(),
        labelLarge = labelLarge.r(), labelMedium = labelMedium.r(), labelSmall = labelSmall.r(),
    )
}

private const val SYMBOLS = "dev/hivens/look/icon/google/rounded"

private val symbolNames: Map<String, String> by lazy {
    resource("$SYMBOLS/names.tsv").reader().useLines { lines ->
        lines.associate { it.substringBefore('\t') to String(Character.toChars(it.substringAfter('\t').trim().toInt(16))) }
    }
}

/**
 * The icon font, read once. It is ten megabytes, and read the way Compose reads a font it would be held whole for each
 * of the two fillings, in the heap and in Skia both. A filling is a light copy of this one face.
 */
private val symbolFace by lazy {
    requireNotNull(FontMgr.default.makeFromData(Data.makeFromBytes(resource("$SYMBOLS/material_symbols_rounded.ttf").use { it.readBytes() }))) { "the icon font does not load" }
}

private fun symbols(filled: Boolean) = FontFamily(Typeface(symbolFace.makeClone(SkiaVariation("FILL", if (filled) 1f else 0f)), "symbols-$filled"))

private val outlined by lazy { symbols(filled = false) }
private val filled by lazy { symbols(filled = true) }

/** An icon of Material Symbols by its [name], its em in the middle of the room it is given. */
@Composable
fun Icon(name: String, size: Dp = 24.dp, fill: Boolean = true, tint: Color = LocalContentColor.current) {
    val measurer = rememberTextMeasurer()
    val glyph = symbolNames[name].orEmpty()
    Canvas(Modifier.size(size)) {
        val style = TextStyle(
            fontFamily = if (fill) filled else outlined, fontSize = this.size.minDimension.toSp(),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        )
        val drawn = measurer.measure(glyph, style)
        // By the em and not by the line: the line keeps room under its baseline that an icon has no use for, and an
        // icon laid out by it sat below the middle.
        val em = this.size.minDimension
        drawText(drawn, tint, Offset((this.size.width - drawn.size.width) / 2f, (this.size.height + em) / 2f - drawn.firstBaseline))
    }
}

private fun resource(path: String) = requireNotNull(Words::class.java.classLoader.getResourceAsStream(path)) { "$path is not on the class path" }
