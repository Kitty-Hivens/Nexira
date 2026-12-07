package dev.hivens.pictures

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.BlackholeDecoder
import coil3.request.CachePolicy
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

/**
 * Loads [url] onto the disk ahead of being drawn and decodes nothing: for a picture too
 * large to hold decoded on the chance that its screen is opened.
 */
@OptIn(ExperimentalCoilApi::class)
fun ImageLoader.keep(context: PlatformContext, url: String) {
    val _ = enqueue(
        ImageRequest.Builder(context)
            .data(url)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .decoderFactory(BlackholeDecoder.Factory())
            .build(),
    )
}
