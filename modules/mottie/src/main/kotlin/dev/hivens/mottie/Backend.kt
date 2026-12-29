package dev.hivens.mottie

import coil3.ImageLoader
import coil3.PlatformContext
import dev.hivens.accounts.AccountsModule
import dev.hivens.accounts.provider.api.AccountProviderContribution
import dev.hivens.catalogue.CatalogueModule
import dev.hivens.packs.api.PackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.http.HttpClientProvider
import dev.hivens.i18n.I18nModule
import dev.hivens.launch.GameHost
import dev.hivens.launch.LaunchModule
import dev.hivens.launch.LaunchStates
import dev.hivens.launch.LeftGame
import dev.hivens.launcher.LegacySettingsThroughService
import dev.hivens.launcher.PackInstaller
import dev.hivens.launcher.SettingsService
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.launcher.di.cache
import dev.hivens.launcher.di.desktop.desktopHost
import dev.hivens.launcher.di.mirror
import dev.hivens.launcher.di.network
import dev.hivens.launcher.di.runtime
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.mrpack.MrpackInstaller
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.pack.content.ModRoster
import dev.hivens.launcher.smrt.SmrtPackClient
import dev.hivens.pack.apply.ApplyJournal
import dev.hivens.pack.apply.PackSnapshotService
import dev.hivens.launcher.update.PackUpdateService
import dev.hivens.libvault.SecretVault
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostGates
import dev.hivens.module.api.TakenWords
import dev.hivens.modules.declared.DeclaredModules
import dev.hivens.notices.NoticesModule
import dev.hivens.pictures.PictureRechecks
import dev.hivens.pictures.pictureLoader
import dev.hivens.services.HostApi
import dev.hivens.services.SettingsStores
import dev.hivens.settings.files.LegacySettings
import dev.hivens.settings.files.SettingsDomainFiles
import dev.hivens.source.mirror.MirrorSourceModule
import dev.hivens.source.modrinth.ModrinthSourceModule
import dev.hivens.wardrobe.WardrobeHost
import dev.hivens.wardrobe.WardrobeModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import okhttp3.Call
import java.nio.file.Path

/**
 * The catalogue, the wardrobe and the accounts as they are in the launcher, over the launcher's own data on this machine
 * (`NEXIRA_DATA_DIR` names another folder) and its engine. Nothing of the engine is made before something asks for it.
 *
 * Signing in and out is real, and so is putting a skin on. The start signs the stored account in, as every launcher does.
 */
@OptIn(HostApi::class)
fun backend(): BroughtUp {
    val paths = PlatformPaths.system()
    // The notices and the language are what the accounts say what went wrong through.
    val modules = listOf(NoticesModule, I18nModule, AccountsModule, WardrobeModule, CatalogueModule, MirrorSourceModule, ModrinthSourceModule, LaunchModule) + accountProviders()
    return BroughtUp(
        modules = modules,
        data = paths.dataDir,
        claimable = setOf("skins", "skin-cache", "server-config.json", "msa-config.json", "credentials.json", NoticesModule.HISTORY_FILE, I18nModule.TRANSLATIONS_DIR),
        offered = listOf(
            ISettingsService::class, WardrobeHost::class, TakenWords::class,
            // What the catalogue and its sources stand on: the two clients, the packs there are, and the work a source does to its own.
            PlatformPaths::class, CacheFactory::class, PackRepository::class, SmrtPackClient::class, ModrinthClient::class,
            // Whether a game is up, which nobody asks about the session of.
            LaunchStates::class,
            HttpClientProvider::class, PackInstaller::class, MrpackInstaller::class, PackUpdateService::class, PackSnapshotService::class, ApplyJournal::class, ModRoster::class,
        ),
        underGates = mapOf(
            HostGates.SECRETS to listOf(
                SecretVault::class,
            ),
        ),
    ) { scope ->
        single { scope }
        network()
        cache()
        runtime()
        mirror()
        desktopHost()
        single<LaunchStates> { LeftGame(paths.dataDir, scope, get<GameHost>()::find) }
        single<TakenWords> { WordsOf(modules) }
        single<PackRepository> { PackRepository.found }
        single { Pictures(pictureLoader(PlatformContext.INSTANCE, paths.dataDir.resolve("cache").resolve("images"), get<Call.Factory>(), PictureRechecks(scope))) }
        // The launcher's own settings file is on this folder too, and holds what was chosen before a module kept it.
        single<SettingsStores> { settingsIn(paths.dataDir, scope, LegacySettingsThroughService(get<Path>().resolve(SettingsService.FILE), get(), get())) }
        single<ISettingsService> { SettingsService(get(), get<Path>().resolve(SettingsService.FILE)) }
        single<WardrobeHost> {
            object : WardrobeHost {
                override val libraries = paths.librariesDir
                override val retiredClients = paths.clientsDir
            }
        }
    }
}

/** What [modules] ship to be read, for the language module. None comes or goes here. */
private class WordsOf(modules: List<CompiledModule>) : TakenWords {
    override val all = MutableStateFlow(modules.associate { it.id to it.strings })
}

/** Who a person can sign in with: every module of the build that brings a provider, which is the assembly's to choose. */
private fun accountProviders(): List<CompiledModule> =
    DeclaredModules.of().filter { module -> module.contributions.any { it is AccountProviderContribution } }

/** The modules' own settings in [data], the same files Andromeda keeps them in, over the [former] one. Written behind the thread that draws, in order. */
internal fun settingsIn(data: Path, scope: CoroutineScope, former: LegacySettings = LegacySettings.None): SettingsStores {
    val disk = Dispatchers.IO.limitedParallelism(1)
    return SettingsDomainFiles(data.resolve(SettingsDomainFiles.DIRECTORY), former) { _, save -> scope.launch(disk) { save() } }
}

/** The loader of every picture off the network, under a name of its own among the services. */
class Pictures(val loader: ImageLoader)
