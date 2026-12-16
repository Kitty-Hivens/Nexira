package dev.hivens.mottie

import dev.hivens.accounts.AccountsHost
import dev.hivens.accounts.AccountsModule
import dev.hivens.auth.AccountAppearances
import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.auth.OfflineAuthProvider
import dev.hivens.auth.SkinUploader
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.security.SslBypassStore
import dev.hivens.http.HttpClientProvider
import dev.hivens.launcher.SettingsService
import dev.hivens.launcher.di.auth
import dev.hivens.launcher.di.cache
import dev.hivens.launcher.di.desktop.desktopHost
import dev.hivens.launcher.di.network
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.module.api.HostGates
import dev.hivens.services.HostApi
import dev.hivens.wardrobe.WardrobeHost
import dev.hivens.wardrobe.WardrobeModule
import java.nio.file.Path

/**
 * The wardrobe and the accounts as they are in the launcher, over the launcher's own data on this machine
 * (`NEXIRA_DATA_DIR` names another folder), and nothing else of it: no packs, no launch, no document.
 *
 * Signing in and out is real, and so is putting a skin on. The start signs the stored account in, as every launcher does.
 */
@OptIn(HostApi::class)
fun backend(): BroughtUp {
    val paths = PlatformPaths.system()
    return BroughtUp(
        modules = listOf(AccountsModule, WardrobeModule),
        data = paths.dataDir,
        claimable = setOf("skins", "skin-cache"),
        offered = listOf(ISettingsService::class, OfflineAuthProvider::class, WardrobeHost::class),
        underGates = mapOf(
            HostGates.SECRETS to listOf(
                AccountStore::class, AuthProvider::class, AuthProviderRegistry::class, SslBypassStore::class,
                HttpClientProvider::class, SkinUploader::class, AccountAppearances::class, AccountsHost::class,
            ),
        ),
    ) { scope ->
        single { scope }
        network()
        auth()
        cache()
        desktopHost()
        single<AccountsHost> { Troubles }
        single<ISettingsService> { SettingsService(get(), get<Path>().resolve(SettingsService.FILE)) }
        single<WardrobeHost> {
            object : WardrobeHost {
                override val libraries = paths.librariesDir
                override val retiredClients = paths.clientsDir
            }
        }
    }
}
