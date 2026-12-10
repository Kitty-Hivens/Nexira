package dev.hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk

/**
 * The picture at [url], cropped to fill, over [placeholder].
 *
 * The placeholder stands while the picture is on its way and stays where there is none to
 * come, so an address that no longer answers leaves no hole. It is let go once the picture
 * is drawn, since it would show through a picture with clear parts.
 *
 * A fetch that failed is asked for once more. The painter's failure is final for the
 * composition it happened in, so without that the placeholder stood until something else
 * made the card draw again, which from the outside looks like a drawing that never caught
 * up rather than a fetch that did not land.
 */
@Composable
fun Picture(
    url: String?,
    modifier: Modifier = Modifier,
    placeholder: @Composable BoxScope.() -> Unit,
) {
    PictureOf(url?.takeIf { it.isNotBlank() }, modifier, placeholder)
}

/**
 * The picture of something named: [url] where there is one, and the initials of [name] on the
 * plane of a picture that is not there where there is not.
 *
 * What a picture that did not arrive leaves is that plane, never the initials. Initials say the
 * thing has no picture of its own, which is a fact about the thing; a fetch that failed is a
 * fact about this run, and drawing them the same left nobody able to tell the two apart.
 */
@Composable
fun Picture(url: String?, name: String, modifier: Modifier = Modifier) {
    Picture(url, modifier) {
        if (url.isNullOrBlank()) InitialsAvatar(name) else Box(Modifier.matchParentSize().background(pictureGround))
    }
}

/**
 * The picture of something named whose [source] may be the bytes it carries inside itself, a mod
 * jar's own icon say, rather than an address. Filed in memory under [key].
 *
 * The loader files a decoded picture by the address it came from, and bytes have none, so an
 * array handed over bare is decoded again every time what draws it is composed anew. [key] is
 * what it is filed under instead, and it has to tell this picture from every other one the
 * launcher draws: the file it came out of does, the name of the thing holding it may not.
 *
 * Where the source IS an address it files itself, and [key] is left alone: two addresses under
 * one key would be one picture. Where [key] is null nothing is filed, which is a caller saying
 * it has no identity to offer and accepting the decode that follows every draw.
 */
@Composable
fun Picture(source: Any?, key: String?, name: String, modifier: Modifier = Modifier) {
    val context = LocalPlatformContext.current
    val model = remember(source, key, context) {
        when {
            source == null -> null
            source is String -> source.takeIf { it.isNotBlank() }
            key == null -> source
            else -> ImageRequest.Builder(context).data(source).memoryCacheKey(key).build()
        }
    }
    PictureOf(model, modifier) {
        if (model == null) InitialsAvatar(name) else Box(Modifier.matchParentSize().background(pictureGround))
    }
}

/** The one body of the three: [model] is whatever the loader is to be handed, already decided. */
@Composable
private fun PictureOf(
    model: Any?,
    modifier: Modifier,
    placeholder: @Composable BoxScope.() -> Unit,
) {
    Box(modifier) {
        var drawn by remember(model) { mutableStateOf(false) }
        var attempt by remember(model) { mutableIntStateOf(0) }
        if (!drawn) placeholder()
        if (model != null) {
            key(attempt) {
                AsyncImage(
                    model              = model,
                    contentDescription = null,
                    contentScale       = ContentScale.Crop,
                    modifier           = Modifier.matchParentSize(),
                    onSuccess          = { drawn = true },
                    onError            = { if (attempt == 0) attempt = 1 },
                )
            }
        }
    }
}

/**
 * The plane a picture stands on before it is there, and where it does not come: one step off the
 * plane it is drawn on, and nothing else.
 *
 * A colour hashed from the thing's own name put a different saturated plate behind every card
 * that was waiting for its picture, which reads as a control rather than as a picture that is
 * missing. Stable variety is worth having where a thing has to be told from its neighbours
 * ([NxColor.hashed]); a picture's own place is not that, since the picture is what tells it apart.
 */
val pictureGround: Color
    @Composable @ReadOnlyComposable
    get() = NxColor.wash(NxInk.quiet, 0.14f)
