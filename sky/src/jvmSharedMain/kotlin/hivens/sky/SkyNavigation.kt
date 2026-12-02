package hivens.sky

import hivens.look.motion.api.Motion
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import hivens.background.api.LedgeBoard
import hivens.look.cursor.api.CursorRole
import hivens.look.cursor.api.cursor
import hivens.look.sound.api.SoundRole
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.seconds

/**
 * The sky as the launcher's navigation, laid over the village: by night [places] are stars in constellations, by day
 * floating islands, and either way a press on one calls [onOpen] with its id. [words] answers the keys of [SkyWords]
 * in the person's language. Where [ledges] is given, the sky marks its panels and islands on it for the village's
 * snow to settle on. While [still], nothing twinkles or drifts.
 */
@Composable
fun SkyNavigation(
    places: List<SkyPlace>,
    onOpen: (String) -> Unit,
    words: (String) -> String,
    modifier: Modifier = Modifier,
    ledges: LedgeBoard? = null,
    still: Boolean = false,
    clock: () -> LocalDateTime = LocalDateTime::now,
) {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        var last = -1L
        while (true) withFrameNanos { now ->
            // Thirty steps a second, as the scene under it takes.
            if (last >= 0 && now - last < 30_000_000L) return@withFrameNanos
            if (last >= 0) time.floatValue += ((now - last) / 1e9f).coerceAtMost(0.1f)
            last = now
        }
    }
    var moment by remember { mutableStateOf(clock()) }
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        while (true) {
            delay(30.seconds)
            moment = clock()
        }
    }
    val hands = remember { SkyHands() }
    var hand by remember { mutableStateOf(false) }
    // A star or an island that can be pressed answers the pointer coming onto it, and the press, with the look's sounds.
    HoverSound(hand)
    val press by soundOf(SoundRole.Press)
    val open: (String) -> Unit = { id ->
        press(0f)
        onOpen(id)
    }
    Crossfade(
        SkyClock.night(moment),
        animationSpec = Motion.lookChange ?: Motion.fade,
        label = "sky",
        modifier = modifier
            .skyPointer(move = { hands.move(it) }, press = { hands.press(it) }, release = { hands.release(it) })
            .then(if (hand) Modifier.cursor(CursorRole.Pressable) else Modifier),
    ) { night ->
        if (night) NightSky(places, words, ledges, open, time, hands, { hand = it })
        else DayIslands(places, ledges, open, time, SkyClock.winter(moment), SkyClock.sunShare(moment), hands, { hand = it })
    }
}

/** The sky's reading of the clock, the one the village's light keeps: day from six to eight, winter from December to February. */
internal object SkyClock {
    fun night(now: LocalDateTime): Boolean = now.hour < 6 || now.hour >= 20

    fun winter(now: LocalDateTime): Boolean = now.monthValue == 12 || now.monthValue <= 2

    /** Where the sun stands across the sky, as a share of the width, by the same path the village's sun takes. */
    fun sunShare(now: LocalDateTime): Float {
        val hour = now.hour + now.minute / 60f
        return 0.08f + 0.84f * ((hour - 6f) / 14f).coerceIn(0f, 1f)
    }
}
