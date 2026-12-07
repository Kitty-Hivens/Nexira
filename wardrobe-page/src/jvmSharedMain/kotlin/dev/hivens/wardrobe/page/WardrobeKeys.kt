package dev.hivens.wardrobe.page

import androidx.compose.runtime.Composable
import dev.hivens.http.HttpClientProvider
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.services.get
import dev.hivens.wardrobe.page.skins.DefaultSkinProvider
import dev.hivens.wardrobe.page.skins.SkinLibrary
import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.wardrobe.page.skins.SkinManager
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.service
import dev.hivens.scope.valueOrNull
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json

/**
 * What the wardrobe is made from: the player skins with their cache, the library of skins and capes kept on disk, the
 * default skins read out of a client the launcher has, whether a cape is permitted, and the app's scope, which an
 * apply outlives the page on.
 */
class WardrobeSkins internal constructor(
    val skins: SkinManager,
    val library: SkinLibrary,
    val defaults: DefaultSkinProvider,
    val appearances: AccountAppearances,
    val appScope: CoroutineScope,
)

/** The wardrobe's own key to what it is made from. This module declares and answers it, and no API names it. */
internal val WardrobeSkinsSource: SourceKey<WardrobeSkins> = SourceKey("wardrobe.page.skins")

/** What the wardrobe is made from, or null where this module is not brought in. */
@Composable
internal fun wardrobeSkins(): WardrobeSkins? = rememberScopedSource(WardrobeSkinsSource).valueOrNull()

/**
 * The skins as services of the app, made from what the host offers under its engine and sign-in APIs: the SmartyCraft
 * channel the skins and the player pages are read over, and where the launcher keeps its files. A module that depends
 * on the wardrobe's API sees them, the profile page among them. The wardrobe reads them through [WardrobeSkinsSource].
 */
internal object WardrobeKeys : KeyContribution {
    override val id: String = "wardrobe.page.keys"
    override val label: String = "Wardrobe"

    // The library's index as the launcher wrote it before the wardrobe was a module of its own.
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            SkinManager(
                clientProvider = services.get<HttpClientProvider>(),
                paths = services.get<PlatformPaths>(),
                // Where a texture is comes from whoever holds the account, which is also what
                // carries it for a player whose provider does not route to that account's service.
                textureOf = { nick -> services.get<AccountAppearances>().of(nick).skinUrl },
            )
        }
        keys.service(ScopeLevel.App) { context -> SkinLibrary(context.services.get<PlatformPaths>().dataDir.resolve("skins"), json) }
        keys.service(ScopeLevel.App) { context ->
            val paths = context.services.get<PlatformPaths>()
            DefaultSkinProvider(
                librariesDir     = paths.librariesDir,
                cacheDir         = paths.skinCacheDir.resolve("defaults"),
                legacyClientsDir = paths.clientsDir,
            )
        }
        keys.source(WardrobeSkinsSource) { app ->
            val services = app.services
            flowSource(MutableStateFlow(WardrobeSkins(services.get(), services.get(), services.get(), services.get(), app.coroutineScope)))
        }
    }
}
