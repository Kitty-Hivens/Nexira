package dev.hivens.launcher.platform

import dev.hivens.app.files.api.AppFiles
import java.nio.file.Path

/**
 * What the engine keeps in the launcher's folder [dataDir], which [AppFiles] answers. Each of these belongs to the part
 * that keeps it, and goes from here as that part becomes a module of its own.
 */
class PlatformPaths(val dataDir: Path) {
    val logsDir: Path get() = dataDir.resolve("logs")
    val crashDir: Path get() = dataDir.resolve("crash-reports")
    val skinCacheDir: Path get() = dataDir.resolve("skin-cache")

    /**
     * What the retired server path wrote. Nothing fills it any more. The default skins still read it, so somebody
     * upgrading keeps them until a pack is installed.
     */
    val clientsDir: Path get() = dataDir.resolve("clients")

    /**
     * Shared canonical-runtime roots, deliberately OUTSIDE any single instance so libraries (maven layout) and game
     * assets (vanilla `indexes/` + content-addressed `objects/`) dedupe across every pack of the same Minecraft version
     * instead of being re-downloaded per instance. Populated from official Mojang/Forge CDNs.
     */
    val librariesDir: Path get() = dataDir.resolve("libraries")
    val assetsDir: Path get() = dataDir.resolve("assets")

    companion object {
        /** The folder as it is now, which a move finished at start changes. */
        fun system(): PlatformPaths = PlatformPaths(AppFiles.found.folder)
    }
}
