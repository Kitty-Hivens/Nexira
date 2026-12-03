package dev.hivens.content.kit

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale

/**
 * Loads [url] into memory ahead of being drawn, at the size it will be drawn filling, so
 * whoever draws it finds it decoded.
 */
fun ImageLoader.warm(context: PlatformContext, url: String, width: Int, height: Int) {
    val _ = enqueue(
        ImageRequest.Builder(context)
            .data(url)
            .size(width, height)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .build(),
    )
}
