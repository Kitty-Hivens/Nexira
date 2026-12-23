package dev.hivens.pack.ui.kit

import androidx.compose.runtime.Composable
import dev.hivens.packs.api.PackArt
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackKeys
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

/**
 * The pictures of a pack, for a surface that holds its record: the ones the packs module keeps on its `PackView`. The
 * ones captured at install stand in until the library lists the pack.
 */
@Composable
fun rememberPackArt(instance: PackInstance): PackArt {
    val pack = rememberScopedSource(PackKeys.Library).valueOrNull()?.firstOrNull { it.id == instance.id }
    return if (pack == null) PackArt(instance.iconUrl, instance.bannerUrl) else PackArt(pack.iconUrl, pack.bannerUrl)
}
