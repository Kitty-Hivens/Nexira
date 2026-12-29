package dev.hivens.ui.pictures

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import dev.hivens.packs.api.PackKeys
import dev.hivens.pictures.keep
import dev.hivens.pictures.warm
import dev.hivens.pack.ui.kit.Dimens
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Has the covers of the installed packs loaded before a screen that draws them is opened:
 * the icons decoded, the banners on disk. After [afterStart], so it does not compete with
 * what the first screen draws itself, and again for a pack installed later.
 */
@Composable
internal fun WarmLibrary(afterStart: Duration = 1.seconds) {
    val library by rememberUpdatedState(rememberScopedSource(PackKeys.Library).valueOrNull())
    val context = LocalPlatformContext.current
    val icon = with(LocalDensity.current) { Dimens.packAvatar.roundToPx() }
    LaunchedEffect(context, icon) {
        delay(afterStart)
        val loader = SingletonImageLoader.get(context)
        val asked = HashSet<String>()
        snapshotFlow { library.orEmpty() }.collect { packs ->
            packs.forEach { pack ->
                pack.iconUrl?.takeIf { it.isNotBlank() && asked.add(it) }?.let { loader.warm(context, it, icon, icon) }
                pack.bannerUrl?.takeIf { it.isNotBlank() && asked.add(it) }?.let { loader.keep(context, it) }
            }
        }
    }
}
