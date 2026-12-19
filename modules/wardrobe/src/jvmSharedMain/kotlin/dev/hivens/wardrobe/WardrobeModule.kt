package dev.hivens.wardrobe

import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.auth.AccountAppearances
import dev.hivens.auth.AccountName
import dev.hivens.http.HttpClientProvider
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.HostGates
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.find
import dev.hivens.services.get
import dev.hivens.wardrobe.api.WardrobeApi
import dev.hivens.wardrobe.api.WardrobeKeys
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlin.io.path.readBytes

/** The wardrobe as the application carries it: compiled in, and brought in by a document that names [WardrobeApi.ID]. */
object WardrobeModule : CompiledModule {
    override val id: String = WardrobeApi.ID
    override val name: String = "wardrobe.name"
    override val strings: ModuleStrings = ModuleStrings.resources(WardrobeModule::class.java, WardrobeApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(WardrobeApi.ID to WardrobeApi.VERSION)

    // The channel the skins are read over, which follows the certificate the person let through.
    override val requires: Map<String, ApiVersion> = mapOf(HostGates.SECRETS to ApiVersion(1, 0))

    // Whom it dresses. Without the accounts the skins are there to look at.
    override val uses: Map<String, ApiVersion> = mapOf(AccountsApi.ID to AccountsApi.VERSION)

    override val contributions: List<ModuleContribution> = listOf(WardrobeKeysContribution)
}

/** Every key in [WardrobeKeys], answered over one [Wardrobe] for the app. */
internal object WardrobeKeysContribution : KeyContribution {
    override val id: String = "wardrobe.keys"
    override val label: String = "Wardrobe"

    /** The library and what is kept of the network, under the names a build from before this module reads them by. */
    private const val LIBRARY = "skins"
    private const val CACHE = "skin-cache"

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        isLenient = true
        encodeDefaults = true
        coerceInputValues = true
    }

    override fun declare(keys: ModuleKeys) {
        keys.files(LIBRARY, CACHE)
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            PlayerSkins(
                http = services.get<HttpClientProvider>(),
                folder = services.get<HostFiles>().claimed(CACHE),
                textureOf = { player, again -> services.find<AccountAppearances>()?.of(AccountName(player.provider, player.name, player.uuid), again)?.skinUrl },
            )
        }
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            val files = services.get<HostFiles>()
            val host = services.find<WardrobeHost>()
            val players = services.get<PlayerSkins>()
            Wardrobe(
                library = SkinLibrary(files.claimed(LIBRARY), json),
                standard = {
                    host?.let {
                        val skins = StandardSkins(it.libraries, files.claimed(CACHE).resolve("defaults"), it.retiredClients)
                        skins.list().ifEmpty { skins.fetched { url -> players.picture(url, "default_${url.takeLast(16)}.png")?.readBytes() } }
                    }.orEmpty()
                },
                players = players,
                appearances = services.find<AccountAppearances>(),
                scope = context.coroutineScope,
            )
        }

        keys.source(WardrobeKeys.Wardrobe, sample = { null }) { app -> flowSource(app.wardrobe().view) }
        keys.source(WardrobeKeys.Wearing, sample = { null }) { app -> flowSource(app.wardrobe().wearing) }
        keys.source(WardrobeKeys.Added, sample = { null }) { app -> flowSource(app.wardrobe().added) }
        keys.source(WardrobeKeys.Players, sample = { emptyMap() }) { app -> flowSource(app.services.get<PlayerSkins>().views) }
        keys.command(WardrobeKeys.Wear) { app -> command(app.wardrobe()::wear) }
        keys.command(WardrobeKeys.TakeOffCape) { app ->
            val wardrobe = app.wardrobe()
            command { wardrobe.takeOffCape() }
        }
        keys.command(WardrobeKeys.Add) { app -> command(app.wardrobe()::add) }
        keys.command(WardrobeKeys.Rename) { app -> command(app.wardrobe()::rename) }
        keys.command(WardrobeKeys.Remove) { app -> command(app.wardrobe()::remove) }
        keys.command(WardrobeKeys.AskPlayer) { app ->
            val players = app.services.get<PlayerSkins>()
            command { asked -> app.coroutineScope.launch { val _ = players.find(asked.player, asked.again) } }
        }
    }

    /** The app's wardrobe with the accounts handed to it. Another module's keys are read where a key is made, and a service maker sees none. */
    private fun LevelContext.wardrobe(): Wardrobe = services.get<Wardrobe>().also { wardrobe ->
        val session = find(AccountKeys.Session)?.state
        val uploads = find(AccountKeys.SkinUploads)?.state
        val upload = findCommand(AccountKeys.UploadSkin)
        val choose = findCommand(AccountKeys.ChooseCape)
        if (session != null && uploads != null && upload != null && choose != null) wardrobe.meet(Dressing(session, upload::run, choose::run, uploads))
    }
}
