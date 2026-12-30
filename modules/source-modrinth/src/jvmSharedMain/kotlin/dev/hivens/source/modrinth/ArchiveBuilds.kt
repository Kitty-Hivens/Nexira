package dev.hivens.source.modrinth

import dev.hivens.catalogue.api.VersionChannel
import dev.hivens.launcher.content.ModUpdateChannel
import dev.hivens.launcher.content.publishedAt
import dev.hivens.launcher.instance.effectiveChannel
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.PackInstance

/** Newest first by the moment of publishing, whatever order the source answered in. */
internal fun List<ArchiveBuild>.newestFirst(): List<ArchiveBuild> = sortedByDescending { publishedAt(it.datePublished) }

/**
 * The build [instance] is on, or null where it cannot be told. The recorded key is the build itself, so one the source
 * lists no longer is not looked for under its number: what else has that number is another build.
 */
internal fun List<ArchiveBuild>.installedOn(instance: PackInstance): ArchiveBuild? {
    instance.installedBuildKey?.let { key -> return firstOrNull { it.id == key } }
    return numberedAs(instance.installedVersion).filter { it.fits(instance.cachedManifest) }.singleOrNull()
}

/** The builds [instance] may be on: the one it is on, or all of its number where that cannot be told. */
internal fun List<ArchiveBuild>.maybeInstalledOn(instance: PackInstance): List<ArchiveBuild> =
    installedOn(instance)?.let(::listOf) ?: numberedAs(instance.installedVersion)

/**
 * The build [target] asks for, by its id or else by its number. Of several with that number it is the one [instance] is
 * on, or one made for what it runs, before any other.
 */
internal fun List<ArchiveBuild>.picked(target: String, instance: PackInstance): ArchiveBuild? {
    firstOrNull { it.id == target }?.let { return it }
    val numbered = numberedAs(target)
    val installed = installedOn(instance)
    return numbered.firstOrNull { it == installed } ?: numbered.firstOrNull { it.fits(instance.cachedManifest) } ?: numbered.firstOrNull()
}

/**
 * The build [instance] moves to when nobody picks one: the newest its channel offers, by the rule its mods are updated by. A
 * pack may publish one number for several loaders, and then it is the one made for what [instance] runs, whichever of them
 * came last. A number that brings another Minecraft version is told by its loader alone.
 */
internal fun List<ArchiveBuild>.followedBy(instance: PackInstance): ArchiveBuild? {
    val installed = maybeInstalledOn(instance).maxOfOrNull { it.channel }
    val newest = effectiveChannel(ModUpdateChannel.Release, installed?.wire).newestOf(this, { it.channel }, { it.datePublished }) ?: return null
    val alike = newestFirst().numberedAs(newest.versionNumber).filter { it.channel == newest.channel }
    return alike.firstOrNull { it.fits(instance.cachedManifest) } ?: alike.firstOrNull { it.runsLoaderOf(instance.cachedManifest) } ?: newest
}

/** The Minecraft version the build has for a pack on [installed]: that pack's own where the build lists it. */
internal fun ArchiveBuild.minecraftFor(installed: CachedManifestSnapshot?): String? =
    gameVersions.firstOrNull { it == installed?.minecraftVersion } ?: gameVersions.firstOrNull()

/** The loader the build has for a pack on [installed], as [minecraftFor] has the version. Null for bare Minecraft. */
internal fun ArchiveBuild.loaderFor(installed: CachedManifestSnapshot?): String? =
    loaders.firstOrNull { it.equals(installed?.loaderName, ignoreCase = true) } ?: loaders.firstOrNull()

internal const val NO_LOADER = "vanilla"

private val ArchiveBuild.channel: VersionChannel get() = VersionChannel.of(versionType, versionNumber)

private fun List<ArchiveBuild>.numberedAs(number: String?): List<ArchiveBuild> = filter { it.versionNumber == number }

private fun ArchiveBuild.fits(installed: CachedManifestSnapshot?): Boolean = installed == null ||
    ((minecraftFor(installed) ?: installed.minecraftVersion) == installed.minecraftVersion && runsLoaderOf(installed))

private fun ArchiveBuild.runsLoaderOf(installed: CachedManifestSnapshot?): Boolean = installed == null ||
    (loaderFor(installed) ?: NO_LOADER).equals(installed.loaderName, ignoreCase = true)
