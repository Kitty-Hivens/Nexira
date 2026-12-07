package dev.hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage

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
    Box(modifier) {
        var drawn by remember(url) { mutableStateOf(false) }
        var attempt by remember(url) { mutableIntStateOf(0) }
        if (!drawn) placeholder()
        if (!url.isNullOrBlank()) {
            key(attempt) {
                AsyncImage(
                    model              = url,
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
 * The picture of something named: [url] where there is one, and the initials of [name] over
 * [hue] where there is not.
 *
 * What a picture that did not arrive leaves is the flat hue, never the initials. Initials say
 * the thing has no picture of its own, which is a fact about the thing; a fetch that failed is
 * a fact about this run, and drawing them the same left nobody able to tell the two apart.
 */
@Composable
fun Picture(url: String?, name: String, hue: Color, modifier: Modifier = Modifier) {
    Picture(url, modifier) {
        if (url.isNullOrBlank()) InitialsAvatar(name, hue) else Box(Modifier.matchParentSize().background(hue))
    }
}
