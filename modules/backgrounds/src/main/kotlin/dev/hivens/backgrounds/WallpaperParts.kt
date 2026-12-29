package dev.hivens.backgrounds

import dev.hivens.background.api.WallpaperMedia
import dev.hivens.background.api.WallpaperSway
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel
import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Path

/** What the wallpaper is drawn with: what reads files, and what the modules brought for it. */
internal class WallpaperParts(folder: Path?, val media: StateFlow<List<WallpaperMedia>>, val sways: StateFlow<List<WallpaperSway>>) {
    val reader = WallpaperReader(folder, { media.value })
}

/** The module's own, for its widgets alone. */
internal val WallpaperPartsKey: SourceKey<WallpaperParts> = SourceKey("backgrounds.parts", ScopeLevel.App)
