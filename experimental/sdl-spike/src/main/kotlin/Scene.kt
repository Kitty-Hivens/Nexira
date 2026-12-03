import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import kotlin.random.Random

const val W = 2560
const val H = 1368
private val random = Random(3)
private val seeds = List(900) { Triple(random.nextFloat(), random.nextFloat(), 40f + random.nextFloat() * 120f) }

/** The same load for both hosts: a full-window gradient and 900 falling points, redrawn from [time]. */
@Composable
fun BenchScene(time: () -> Float) {
    Canvas(Modifier.fillMaxSize()) {
        val t = time()
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0A1030), Color(0xFF30406A))))
        val points = seeds.map { (x, y, v) -> Offset(x * size.width, (y * size.height + t * v) % size.height) }
        drawPoints(points, PointMode.Points, Color.White, strokeWidth = 6f, cap = StrokeCap.Square)
    }
}
