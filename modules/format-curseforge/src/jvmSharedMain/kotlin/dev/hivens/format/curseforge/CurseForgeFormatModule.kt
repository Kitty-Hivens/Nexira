package dev.hivens.format.curseforge

import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.app.files.api.AppFiles
import dev.hivens.launch.api.LaunchApi
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.packs.api.PackFormat
import dev.hivens.packs.api.PackFormatContribution
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.PacksApi
import dev.hivens.packs.api.readingArchive
import dev.hivens.services.LevelServices
import dev.hivens.services.get
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.nio.file.Path
import java.util.zip.ZipFile

/** The export of a CurseForge pack as a file a pack is imported from. */
object CurseForgeFormatModule : CompiledModule {
    override val id: String = "nexira.format.curseforge"
    override val name: String = "curseforge.format.name"
    override val strings: ModuleStrings = ModuleStrings.resources(CurseForgeFormatModule::class.java, id)
    override val requires: Map<String, ApiVersion> = mapOf(PacksApi.ID to PacksApi.VERSION)
    // An export names its loader, which is found among those the launch has.
    override val uses: Map<String, ApiVersion> = mapOf(AppFilesApi.ID to AppFilesApi.VERSION, LaunchApi.ID to LaunchApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(CurseForgeFormat)
}

internal object CurseForgeFormat : PackFormatContribution {
    override val id: String = "curseforge"
    override val label: String = "curseforge.format.name"
    override val endings: List<String> = listOf("zip")

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    override fun open(services: LevelServices): PackFormat = Reader(
        CurseForgeZipInstaller(json, services.get<RuntimeProvisioner>(), services.get<PackRepository>(), AppFiles.found.folder),
    )

    /** Many archives have a `manifest.json` in them. The one of a pack names a version of Minecraft. */
    internal fun isExport(file: Path): Boolean {
        val text = readingArchive(file.fileName.toString()) {
            ZipFile(file.toFile()).use { zip -> zip.getEntry(CurseForgeZipInstaller.MANIFEST)?.let { zip.getInputStream(it).use { read -> read.readBytes().decodeToString() } } }
        } ?: return false
        return try {
            json.decodeFromString(CfManifest.serializer(), text).minecraft.version.isNotBlank()
        } catch (_: SerializationException) {
            false
        }
    }

    private class Reader(private val installer: CurseForgeZipInstaller) : PackFormat {
        override fun holds(file: Path): Boolean = isExport(file)

        override suspend fun install(file: Path, onReserveDir: (Path) -> Unit, progress: (current: Int, total: Int, filename: String) -> Unit): PackInstance =
            installer.install(file, onReserveDir, progress)
    }
}
