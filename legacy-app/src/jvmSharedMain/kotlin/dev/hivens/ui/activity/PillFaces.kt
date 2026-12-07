package dev.hivens.ui.activity

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.InitialsAvatar
import dev.hivens.ui.nx.pictureGround
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.LocalPlane
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk

/**
 * One face of a subject stack, and the tile standing for the ones that did not
 * fit.
 *
 * Shared by both bodies of the activity surface on purpose. What the launcher is
 * doing and what the user has picked are different sentences, but they are drawn
 * by the same object, and a stack that looked subtly different between the two
 * would say they are two objects taking turns.
 *
 * [icon] is whatever the image loader can take: a URL for something fetched, or
 * the raw bytes a mod carries inside its own jar. Most content has the second
 * and no address at all, so a face typed to a URL showed initials for nearly
 * everything.
 *
 * Rounded squares rather than discs: at this size and overlap circles read as one
 * smear, while a square corner keeps each face a separate thing. The radius still
 * follows the form axis, so a square style squares these too.
 */
@Composable
internal fun StackFace(key: String, title: String, icon: Any?, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(faceCorner())
    // The ring takes the body colour, so overlapping faces stay separate objects
    // rather than merging into a single blob. It is also what keeps them apart now
    // that a face waiting for its picture is the kit's plane and not a colour of
    // its own: five saturated plates in a row read as five controls.
    val face = Modifier
        .size(FACE_SIZE)
        .clip(shape)
        .border(1.5.dp, bodyColour(), shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    // Not the kit's Picture: most content carries its picture as bytes inside its own jar
    // and has no address at all.
    if (icon == null) {
        Box(face) { InitialsAvatar(title) }
        return
    }
    SubcomposeAsyncImage(
        model = icon,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = face,
        loading = { Box(Modifier.fillMaxSize().background(pictureGround)) },
        error = { Box(Modifier.fillMaxSize().background(pictureGround)) },
    )
}

/** The tail of a stack: one more of the same object, counting the rest. */
@Composable
internal fun StackOverflow(count: Int) {
    val shape = RoundedCornerShape(faceCorner())
    NxSurface(
        kind          = SurfaceKind.Card,
        modifier      = Modifier.size(FACE_SIZE),
        shape         = shape,
        borderWidthDp = 1.5f,
        borderColor   = bodyColour(),
    ) {
        NxText(
            nexiraStrings().text("activityPillMore", count),
            style = NxType.labelSmall,
            fontWeight = FontWeight.Bold,
            color = NxInk.quiet,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/** The colour of the plane the stack is drawn on. */
@Composable
private fun bodyColour(): Color = LocalPlane.current?.color ?: NxColor.page

/** Capped so a face never rounds into a disc, and still squares under a square form. */
@Composable
private fun faceCorner(): Dp = 9.dp

/** Diameter of one face in a subject stack. */
internal val FACE_SIZE = 36.dp
