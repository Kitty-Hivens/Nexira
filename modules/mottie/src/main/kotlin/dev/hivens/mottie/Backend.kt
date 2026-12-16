package dev.hivens.mottie

import coil3.ImageLoader
import coil3.PlatformContext
import dev.hivens.accounts.AccountsHost
import dev.hivens.accounts.AccountsModule
import dev.hivens.auth.AccountAppearances
import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.auth.OfflineAuthProvider
import dev.hivens.auth.SkinUploaders
import dev.hivens.catalogue.CatalogueModule
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.security.SslBypassStore
import dev.hivens.http.HttpClientProvider
import dev.hivens.launch.LaunchModule
import dev.hivens.launcher.PackInstaller
import dev.hivens.launcher.SettingsService
import dev.hivens.launcher.XodusPackRepository
import dev.hivens.launcher.cache.CacheFactory
import dev.hivens.launcher.di.DirectHttp
import dev.hivens.launcher.di.auth
import dev.hivens.launcher.di.cache
import dev.hivens.launcher.di.desktop.desktopHost
import dev.hivens.launcher.di.mirror
import dev.hivens.launcher.di.network
import dev.hivens.launcher.di.runtime
import dev.hivens.launcher.modrinth.ModrinthClient
import dev.hivens.launcher.mrpack.MrpackInstaller
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launcher.smrt.ModStraySweep
import dev.hivens.launcher.smrt.SmrtPackClient
import dev.hivens.launcher.update.ApplyJournal
import dev.hivens.launcher.update.PackSnapshotService
import dev.hivens.launcher.update.PackUpdateService
import dev.hivens.module.api.HostGates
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
import kotlinx.coroutines.launch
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
    return BroughtUp(
        modules = listOf(AccountsModule, WardrobeModule, CatalogueModule, MirrorSourceModule, ModrinthSourceModule, LaunchModule),
        data = paths.dataDir,
        claimable = setOf("skins", "skin-cache"),
        offered = listOf(
            ISettingsService::class, OfflineAuthProvider::class, WardrobeHost::class,
            // What the catalogue and its sources stand on: the two clients, the packs there are, and the work a source does to its own.
            PlatformPaths::class, CacheFactory::class, IPackRepository::class, SmrtPackClient::class, ModrinthClient::class,
            PackInstaller::class, MrpackInstaller::class, PackUpdateService::class, PackSnapshotService::class, ApplyJournal::class, ModStraySweep::class,
        ),
        underGates = mapOf(
            HostGates.SECRETS to listOf(
                AccountStore::class, AuthProvider::class, AuthProviderRegistry::class, SslBypassStore::class,
                HttpClientProvider::class, SkinUploaders::class, AccountAppearances::class, AccountsHost::class,
            ),
        ),
    ) { scope ->
        single { scope }
        network()
        auth()
        cache()
        runtime()
        mirror()
        desktopHost()
        single<AccountsHost> { Troubles }
        single<IPackRepository> { XodusPackRepository(paths.dataDir.resolve("db"), paths.dataDir.resolve(XodusPackRepository.LEGACY_FILE), get()) }
        single { Pictures(pictureLoader(PlatformContext.INSTANCE, paths.dataDir.resolve("cache").resolve("images"), get<DirectHttp>().client, PictureRechecks(scope))) }
        single<SettingsStores> { settingsIn(paths.dataDir, scope) }
        single<ISettingsService> { SettingsService(get(), get<Path>().resolve(SettingsService.FILE)) }
        single<WardrobeHost> {
            object : WardrobeHost {
                override val libraries = paths.librariesDir
                override val retiredClients = paths.clientsDir
            }
        }
    }
}

/** The modules' own settings in [data], the same files Andromeda keeps them in. Written behind the thread that draws, in order. */
internal fun settingsIn(data: Path, scope: CoroutineScope): SettingsStores {
    val disk = Dispatchers.IO.limitedParallelism(1)
    return SettingsDomainFiles(data.resolve(SettingsDomainFiles.DIRECTORY), LegacySettings.None) { _, save -> scope.launch(disk) { save() } }
}

/** The loader of every picture off the network, under a name of its own among the services. */
class Pictures(val loader: ImageLoader)
