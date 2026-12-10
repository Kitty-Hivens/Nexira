package dev.hivens.ui.nx

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxType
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
    // Set from the plate's own side, which is known where it is drawn: the same monogram stands
    // in for a twenty point mark in a list and a ninety-six point one at the top of a page, and
    // one size is clipped in the first or lost in the second. Measured in the draw rather than in
    // a layout of its own, since a plate that measured its letters by composing them again was a
    // subcomposition for every mark in a list of them.
    val measurer = rememberTextMeasurer()
    val ink = NxColor.on(hue)
    val style = NxType.titleLarge
    // A step heavier than this look's own title face, rather than one weight for every look. A
    // monogram holds a whole plate by itself, so a look set in a light face would leave it a
    // ghost, and naming a weight outright would draw the same letters whatever the look answers.
    val weight = FontWeight(((style.fontWeight ?: FontWeight.Normal).weight + STEP).coerceAtMost(FontWeight.Black.weight))
    Canvas(modifier.fillMaxSize().background(hue)) {
        val edge = minOf(size.width, size.height)
        if (edge <= 0f) return@Canvas
        val letters = measurer.measure(
            text = initials,
            style = style.copy(fontSize = (edge * LETTER).toSp(), fontWeight = weight, color = ink),
            maxLines = 1,
        )
        drawText(
            textLayoutResult = letters,
            topLeft = Offset((size.width - letters.size.width) / 2f, (size.height - letters.size.height) / 2f),
        )
    }
}

/** How much of the plate's own side a letter is set at. Two of them then fill about two thirds of it. */
private const val LETTER = 0.42f

/** How much heavier than the look's title face the letters are set. Three hundred is one step of the scale. */
private const val STEP = 300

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
