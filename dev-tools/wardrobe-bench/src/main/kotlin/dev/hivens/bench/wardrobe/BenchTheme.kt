@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalTextApi::class)

package dev.hivens.bench.wardrobe

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Properties

/** The bench's words, in Russian. */
object Words {
    private val table = Properties().apply { resource("bench/words.properties").reader().use(::load) }
    operator fun get(key: String): String = table.getProperty(key) ?: key
}

/** Whether the light scheme is on, for the switch in the corner. */
val LocalLight = staticCompositionLocalOf<MutableState<Boolean>> { error("outside the bench") }

/** Material as Google ships it: its own two schemes, its expressive motion, and Roboto Flex. */
@Composable
fun BenchTheme(startLight: Boolean, content: @Composable () -> Unit) {
    val light = remember { mutableStateOf(startLight) }
    CompositionLocalProvider(LocalLight provides light) {
        MaterialExpressiveTheme(
            colorScheme = if (light.value) expressiveLightColorScheme() else darkColorScheme(),
            motionScheme = MotionScheme.expressive(),
            typography = remember { Typography().inRoboto() },
        ) {
            Surface(color = animateColorAsState(MaterialTheme.colorScheme.surface).value, content = content)
        }
    }
}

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

private fun symbols(filled: Boolean) = FontFamily(
    Font(
        "symbols-$filled", resource("$SYMBOLS/material_symbols_rounded.ttf").readBytes(),
        variationSettings = FontVariation.Settings(FontVariation.Setting("FILL", if (filled) 1f else 0f)),
    ),
)

private val outlined by lazy { symbols(filled = false) }
private val filled by lazy { symbols(filled = true) }

/** An icon of Material Symbols by its [name]. */
@Composable
fun Icon(name: String, size: Dp = 24.dp, fill: Boolean = true, tint: Color = LocalContentColor.current) {
    val sp = with(LocalDensity.current) { size.toSp() }
    Text(
        symbolNames[name].orEmpty(), Modifier.size(size), color = tint, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
        style = TextStyle(
            fontFamily = if (fill) filled else outlined, fontSize = sp, lineHeight = sp,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        ),
    )
}

private fun resource(path: String) = requireNotNull(Words::class.java.classLoader.getResourceAsStream(path)) { "$path is not on the class path" }
