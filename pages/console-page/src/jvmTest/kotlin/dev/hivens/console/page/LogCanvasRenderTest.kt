package dev.hivens.console.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import dev.hivens.console.api.LogEntry
import dev.hivens.console.api.LogType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * End-to-end proof that the canvas virtualizes: rendering a 5000-line buffer into a
 * small viewport must measure only ~a viewport of lines, not the whole buffer.
 */
@Tag("integration")
class LogCanvasRenderTest {

    private val palette = ConsolePalette(
        textPrimary = Color.White, textSecondary = Color.Gray,
        severityInfo = Color.White, severityWarn = Color.Yellow, severityError = Color.Red,
        divider = Color.DarkGray, searchMatch = Color.Black, searchMatchBg = Color.Yellow,
    )

    private fun bigBuffer(n: Int) = (0 until n).map { i ->
        val type = when (i % 20) { 7 -> LogType.WARN; 13 -> LogType.ERROR; else -> LogType.INFO }
        LogEntry("[Render thread/INFO] loaded chunk ($i) with entities and a fairly long tail t=$i", type, "12:00:00")
    }

    private fun renderAndCountMeasured(scrollTo: Float?): Long = rendered(scrollTo).cache.measuredCount

    private fun rendered(scrollTo: Float?, width: Int = 900): LogCanvasState {
        val models = buildLineModels(
            all = bigBuffer(5000),
            filterInfo = true, filterWarn = true, filterError = true,
            searchAsFilter = false, rawQuery = "", regexMode = false, regexCompiled = null,
            showTimestamps = false,
        )
        var stateRef: LogCanvasState? = null
        val scene = TestScene(width = width, height = HEIGHT, density = Density(1f)) {
            val state = rememberLogCanvasState().also { stateRef = it }
            if (scrollTo != null) state.scroll.scrollTo(scrollTo)
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                LogCanvas(
                    state = state,
                    lines = models,
                    selection = LogSelection(),
                    palette = palette,
                    baseStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color.White),
                    wrap = false,
                    showGutter = true,
                    warnColor = Color.Yellow,
                    errorColor = Color.Red,
                    selectionColor = Color(0x33FFFFFF),
                    startPadPx = START_PAD,
                    topPadPx = TOP_PAD,
                    gutterWidthPx = 3f,
                )
            }
        }
        try {
            var f = 0L
            repeat(6) { scene.render(f).close(); f += 16_000_000L }
        } finally {
            scene.close()
        }
        return stateRef!!
    }

    @Test
    fun onlyMeasuresAViewportNotTheWholeBuffer() {
        val measured = renderAndCountMeasured(scrollTo = null)
        // 400px viewport at ~12sp mono => a few dozen lines. Must be nowhere near 5000.
        assertTrue(measured in 12..300, "expected ~a viewport of lines measured, got $measured of 5000")
    }

    @Test
    fun scrollingMeasuresOnlyTheNewlyVisibleLines() {
        // Jump into the middle; still only a bounded number of lines should measure.
        val measured = renderAndCountMeasured(scrollTo = 40_000f)
        assertTrue(measured in 12..300, "expected a bounded measure count after scroll, got $measured of 5000")
    }

    @Test
    fun theLastLineIsWholeAtTheEndOfTheLog() {
        val state = rendered(scrollTo = null)
        val foot = TOP_PAD + state.heightIndex.totalHeight - state.scroll.offsetPx
        assertTrue(foot <= HEIGHT - TOP_PAD, "the last line ends at $foot of $HEIGHT")
    }

    @Test
    fun theEndOfTheLongestLineIsReachedWithTheRoomAfterItThatIsBeforeIt() {
        val state = rendered(scrollTo = null, width = 300)
        assertTrue(state.maxLineWidthPx > 300, "the lines fit: ${state.maxLineWidthPx}")
        val end = START_PAD + state.maxLineWidthPx - state.maxHOffset(300)
        assertEquals(300 - START_PAD, end)
        val bar = state.horizontalScrollbarAdapter { 300 }
        assertEquals(state.maxHOffset(300).toDouble(), bar.contentSize - bar.viewportSize)
    }

    /** The lines are built behind the drawing, so the ones before a switch are drawn for a moment after it. */
    @Test
    fun whatALineIsShownWithIsTakenFromTheLinesThatCarryIt() {
        val entries = bigBuffer(10)
        fun built(times: Boolean) = buildLineModels(
            all = entries,
            filterInfo = true, filterWarn = true, filterError = true,
            searchAsFilter = false, rawQuery = "", regexMode = false, regexCompiled = null,
            showTimestamps = times,
        )
        var lines by mutableStateOf(built(times = false))
        var drawnAgain by mutableIntStateOf(0)
        var stateRef: LogCanvasState? = null
        val baseStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color.White)
        val scene = TestScene(width = 900, height = HEIGHT, density = Density(1f)) {
            val state = rememberLogCanvasState().also { stateRef = it }
            Box(Modifier.fillMaxSize().background(if (drawnAgain % 2 == 0) Color.Black else Color.DarkGray)) {
                LogCanvas(
                    state = state, lines = lines, selection = LogSelection(), palette = palette, baseStyle = baseStyle,
                    wrap = false, showGutter = true, warnColor = Color.Yellow, errorColor = Color.Red,
                    selectionColor = Color(0x33FFFFFF), startPadPx = START_PAD, topPadPx = TOP_PAD, gutterWidthPx = 3f,
                )
            }
        }
        try {
            var f = 0L
            fun frames() = repeat(4) { scene.render(f).close(); f += 16_000_000L }
            fun shown(): String {
                val style = LineStyle(palette, baseStyle, wrap = false, widthPx = 900 - START_PAD.toInt())
                return stateRef!!.cache.layoutFor(lines.lines.first(), style).layoutInput.text.text
            }
            frames()
            assertTrue(shown().startsWith("[Render thread"), shown())
            // The switch is pressed and everything is drawn again, the lines of before with it.
            drawnAgain++
            frames()
            lines = built(times = true)
            frames()
            assertTrue(shown().startsWith("[12:00:00] "), "the line is drawn as '${shown()}'")
            lines = built(times = false)
            frames()
            assertTrue(shown().startsWith("[Render thread"), "the line is drawn as '${shown()}'")
        } finally {
            scene.close()
        }
    }

    private companion object {
        const val START_PAD = 10f
        const val HEIGHT = 400
        const val TOP_PAD = 12f
    }
}
