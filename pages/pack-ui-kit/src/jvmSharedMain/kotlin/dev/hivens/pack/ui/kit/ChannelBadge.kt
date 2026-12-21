package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

/**
 * A pack build's channel accent: release green, beta blue, alpha yellow, from stable to bleeding-edge, so the colour
 * carries the ranking the channel does.
 *
 * The launcher's own channels read the same three words, and anything that colours a launcher version takes these
 * three for them rather than a second scale. Beta was blue in one place and yellow in the version picker, alpha
 * yellow in one and red in the other, and only Release agreeing is why nobody noticed. The tiers past alpha that only
 * the launcher has are in [ChannelHeat].
 */
@Composable
fun channelColor(channel: VersionChannel): Color = when (channel) {
    VersionChannel.Release -> NxColor.status(Status.Success)
    VersionChannel.Beta    -> NxColor.status(Status.Info)
    VersionChannel.Alpha   -> NxColor.status(Status.Warning)
}

/** The colours past alpha on the same scale, for the tiers only the launcher's own builds have. */
object ChannelHeat {
    /** A build from the stable branch's source, past alpha-yellow on the heat scale. */
    val Git: Color = Color(0xFFE8743B)

    /** A nightly, the rawest tier, hotter than a source build. */
    val Nightly: Color = Color(0xFFB56BFF)
}
