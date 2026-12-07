package dev.hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.Previewed

/**
 * Letter-monogram fallback for a missing icon: up to two initials from [name]'s words, in
 * whichever ink reads on [hue]. Fills its parent -- size it from the outside (a picture's
 * placeholder, an avatar Box).
 *
 * The plane is [pictureGround] unless a caller names one, which is the whole of what a
 * picture that is not there looks like: one step off the plane around it. A colour hashed
 * from the name put a saturated plate and a letter of its own behind every such thing, and
 * a wall of them read as a row of controls rather than as pictures that are missing.
 */
@Composable
fun InitialsAvatar(name: String, hue: Color = pictureGround, modifier: Modifier = Modifier) {
    val initials = name
        .split(' ', '-', '_')
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "?" }
    BoxWithConstraints(
        modifier         = modifier.fillMaxSize().background(hue),
        contentAlignment = Alignment.Center,
    ) {
        // Set from the plate rather than at one size: the same monogram stands in for a
        // twenty-eight point avatar and a ninety-six point mark, and a fixed size was
        // either clipped in the first or lost in the second.
        //
        // The floor is load-bearing. A plate measures to nothing for a frame wherever its
        // size arrives late, and a text drawn at no size at all is refused outright: Skia
        // takes a line height as a multiple of the size, and the one it was handed was a
        // division by zero.
        val edge = minOf(maxWidth, maxHeight).value
        NxText(
            text       = initials,
            color      = NxColor.on(hue),
            fontSize   = (edge * LETTER).coerceAtLeast(SMALLEST).sp,
            fontWeight = FontWeight.Bold,
            maxLines   = 1,
        )
    }
}

/** How much of the plate's short side a letter is set at. Two of them then fill about two thirds of it. */
private const val LETTER = 0.42f

/** Under this the letters are not read anyway, and a plate measured to nothing still draws something. */
private const val SMALLEST = 6f

@Preview
@Composable
private fun InitialsAvatarDarkPreview() = InitialsAvatars(dark = true)

@Preview
@Composable
private fun InitialsAvatarLightPreview() = InitialsAvatars(dark = false)

@Composable
private fun InitialsAvatars(dark: Boolean) {
    Previewed(dark = dark) {
        Row(
            modifier              = Modifier.width(500.dp).background(NxColor.page).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment     = Alignment.CenterVertically,
        ) {
            // Every size a mark is drawn at in this launcher, in one row: the corner is a share
            // of the side ([NxShapes.mark]) and the letters are a share of the plate, so the
            // small ones are not the large one shrunk and the large one is not the small one
            // blown up.
            for ((size, name) in MARKS) {
                Box(Modifier.size(size.dp).clip(NxShapes.mark)) { InitialsAvatar(name) }
            }
            Box(Modifier.size(28.dp).clip(CircleShape)) { InitialsAvatar("Iris") }
        }
    }
}

/** The sizes a mark is drawn at, smallest first, with a name of the right shape for each. */
private val MARKS = listOf(
    20 to "Ad",
    24 to "create-mod",
    30 to "Better End",
    36 to "Iris Shaders",
    40 to "Vanilla",
    56 to "",
    64 to "Sodium Extra",
    96 to "Fabric API",
)
