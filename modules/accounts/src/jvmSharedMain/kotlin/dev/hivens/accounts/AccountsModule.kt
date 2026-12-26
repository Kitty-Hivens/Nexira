package dev.hivens.accounts

import dev.hivens.accounts.sessions.api.AccountSessionsApi
import dev.hivens.accounts.sessions.api.LaunchSessions
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.accounts.provider.api.AccountProviderApi
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.HostGates
import dev.hivens.accounts.api.FaceChoice
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.accounts.provider.api.AccountProviderContribution
import dev.hivens.accounts.sessions.api.GameSessions
import dev.hivens.accounts.provider.api.NameAuthProvider
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translations
import dev.hivens.i18n.api.Translator
import dev.hivens.launch.api.CurrentLaunch
import dev.hivens.launch.api.LaunchApi
import dev.hivens.libvault.SecretVault
import dev.hivens.notices.api.NoticesApi
import dev.hivens.notices.api.NoticesKeys
import dev.hivens.services.LevelServices
import dev.hivens.services.Offer
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContributions
import dev.hivens.scope.command
import dev.hivens.services.find
import dev.hivens.scope.flowSource
import dev.hivens.services.get
import dev.hivens.scope.service
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * The accounts and sign-in module as the application carries it: compiled in.
 */
object AccountsModule : CompiledModule {
    override val id: String = AccountsApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(AccountsModule::class.java, AccountsApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(
        AccountsApi.ID to AccountsApi.VERSION,
        // What a module brings the accounts of a service by.
        AccountProviderApi.ID to AccountProviderApi.VERSION,
        // Who a game is played as.
        AccountSessionsApi.ID to AccountSessionsApi.VERSION,
    )

    // What the secrets are kept in, which the host hands only to a module that asks for it.
    override val requires: Map<String, ApiVersion> = mapOf(HostGates.SECRETS to ApiVersion(1, 0))

    // What went wrong with the session is posted where something keeps the notices, in the language the localization module answers.
    override val uses: Map<String, ApiVersion> = mapOf(
        NoticesApi.ID to NoticesApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        // Whether a game is up, while which nobody is asked about its session.
        LaunchApi.ID to LaunchApi.VERSION,
    )

    // Who a person can sign in with: each a module of its own, and none of them known here.
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(AccountProviderContribution::class.java)

    override val contributions: List<ModuleContribution> = listOf(AccountKeysContribution)

    private const val NAME = "accounts.name"
}

/**
 * Every key in [AccountKeys], answered over the accounts kept here and the providers the
 * modules brought, and the services behind them, one each for the app, and the sign-out
 * question, one for each window.
 *
 * A widget and any other module reach the accounts through the keys, which carry no
 * secret. What the secrets are kept in is opened by the host, a keyring being the system's.
 *
 * Every service that holds a token, a password or a provider is this module's alone, so a module that depends on the
 * accounts finds none of them. What a game is started as is handed under the gate the vault stands behind.
 */
object AccountKeysContribution : KeyContribution {
    override val id: String = "accounts.keys"
    override val label: String = "Accounts"

    /** What the palette shows a session as. */
    private val sample = SessionView(name = "Steve", uuid = "", providerKey = AccountKeys.OFFLINE, offline = true)

    override fun declare(keys: ModuleKeys) {
        keys.files(CredentialsManager.FILE)
        keys.service<AccountStore>(ScopeLevel.App, Offer.Owner) { context ->
            val services = context.services
            CredentialsManager(services.get<HostFiles>().claimed(CredentialsManager.FILE), services.get<SecretVault>()) { provider ->
                // At every question, since the providers come and go, and are opened with what this store keeps for them.
                services.get<AuthProviderRegistry>().faceOrderOf(provider)
            }
        }
        keys.service(ScopeLevel.App, Offer.Owner) { context ->
            // A host that hands over no contributions has no providers, and nobody signs in.
            val contributions = context.services.find<TakenContributions>()
            val shelf = AccountShelf(
                taken      = contributions?.all ?: MutableStateFlow(emptyList()),
                keptOf     = { provider, accountId -> context.services.get<AccountStore>().loadSession(provider, accountId) },
                compiledIn = contributions?.compiledIn.orEmpty(),
            )
            AuthProviderRegistry(shelf::providers)
        }
        keys.service<AccountAppearances>(ScopeLevel.App) { context -> context.services.get<AuthProviderRegistry>() }
        keys.service(ScopeLevel.App, Offer.Owner) { context ->
            val services = context.services
            AccountDirectory(
                accounts = services.get<AccountStore>(),
                settings = services.get<ISettingsService>(),
                save     = services.get<HostFiles>()::write,
                scope    = context.coroutineScope,
            )
        }
        keys.service(ScopeLevel.App, Offer.Owner) { context -> AccountNotices { context.services.words() } }
        keys.service(ScopeLevel.App, Offer.Owner) { context -> SessionRenewals(context.services.get<AuthProviderRegistry>()) }
        keys.service(ScopeLevel.App, Offer.Owner) { context ->
            // Found at every question, since the launch can be loaded again.
            SessionChecks { context.services.find<CurrentLaunch>()?.view?.value }
        }
        // Made the first time something reads the session, which starts the startup
        // sign-in, and closed with the app's services, which stops it.
        keys.service(ScopeLevel.App, Offer.Owner) { context ->
            val services = context.services
            SessionStore(
                accounts          = services.get<AccountStore>(),
                settings          = services.get<ISettingsService>(),
                registry          = services.get<AuthProviderRegistry>(),
                renewals          = services.get<SessionRenewals>(),
                troubles          = services.get<AccountNotices>(),
                parent            = context.coroutineScope,
                accountsChanged   = services.get<AccountDirectory>()::refresh,
                checks            = services.get<SessionChecks>(),
            )
        }
        keys.service<LaunchSessions>(ScopeLevel.App, Offer.Under(HostGates.SECRETS)) { context -> context.services.get<SessionStore>() }
        keys.service(ScopeLevel.App, Offer.Owner) { context ->
            val services = context.services
            SignIns(
                registry     = services.get<AuthProviderRegistry>(),
                accounts     = services.get<AccountStore>(),
                settings     = services.get<ISettingsService>(),
                session      = services.get<SessionStore>(),
                directory    = services.get<AccountDirectory>(),
                scope        = context.coroutineScope,
            )
        }
        keys.service(ScopeLevel.App, Offer.Owner) { context ->
            val services = context.services
            val store = services.get<SessionStore>()
            val settings = services.get<ISettingsService>()
            LaunchSignIn(
                accounts        = services.get<AccountStore>(),
                registry        = services.get<AuthProviderRegistry>(),
                renewals        = services.get<SessionRenewals>(),
                signedIn        = store::signedIn,
                offline         = { settings.getSettings().isOfflineMode },
                renewed         = store::renewed,
                accountsChanged = services.get<AccountDirectory>()::refresh,
                checks          = services.get<SessionChecks>(),
            )
        }
        keys.service<GameSessions>(ScopeLevel.App, Offer.Under(HostGates.SECRETS)) { context -> context.services.get<LaunchSignIn>() }
        keys.service(ScopeLevel.App, Offer.Owner) { context ->
            val services = context.services
            SkinUploads(
                uploader = services.get<AuthProviderRegistry>()::skinsOf,
                accounts = services.get<AccountStore>(),
                signedIn = { provider -> services.get<SessionStore>().signedIn(provider)?.session },
                scope    = context.coroutineScope,
            )
        }

        keys.service(ScopeLevel.Window, Offer.Owner) { context ->
            val store = context.services.get<SessionStore>()
            SignOutQuestion(store.state, context.coroutineScope) { val _ = store.signOut() }
        }

        keys.source(AccountKeys.Session, sample = { SessionState.SignedIn(sample) }) { app ->
            app.find(NoticesKeys.Board)?.state?.value?.let(app.services.get<AccountNotices>()::postOn)
            flowSource(app.services.get<SessionStore>().state)
        }
        keys.source(AccountKeys.Accounts, sample = { emptyList() }) { app -> flowSource(app.services.get<AccountDirectory>().list) }
        keys.source(AccountKeys.Providers, sample = { emptyList() }) { app ->
            // Asked again whenever a module that brings one comes or goes.
            val registry = app.services.get<AuthProviderRegistry>()
            val brought = app.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
            flowSource(brought.map { providersOf(registry) }.stateIn(app.coroutineScope, SharingStarted.Eagerly, providersOf(registry)))
        }
        keys.source(AccountKeys.Face, sample = { FaceChoice() }) { app -> flowSource(app.services.get<AccountDirectory>().face) }
        keys.source(AccountKeys.Remember, sample = { true }) { app -> flowSource(app.services.get<AccountDirectory>().remember) }
        keys.source(AccountKeys.KeptInFile, sample = { false }) { app ->
            val store = app.services.get<AccountStore>()
            val inFile = MutableStateFlow(false)
            app.coroutineScope.launch(Dispatchers.IO) { inFile.value = store.keepsInFile }
            flowSource(inFile)
        }
        keys.source(AccountKeys.SignIns, sample = { emptyMap() }) { app -> flowSource(app.services.get<SignIns>().flows) }
        keys.source(AccountKeys.SecondFactor, sample = { null }) { app -> flowSource(app.services.get<LaunchSignIn>().question) }
        keys.source(AccountKeys.SkinUploads, sample = { emptyMap() }) { app -> flowSource(app.services.get<SkinUploads>().uploads) }
        keys.source(AccountKeys.Removals, sample = { emptyMap() }) { app -> flowSource(app.services.get<AccountDirectory>().removals) }

        keys.command(AccountKeys.SignInPassword) { app -> command(app.services.get<SignIns>()::password) }
        keys.command(AccountKeys.SignInDeviceCode) { app -> command(app.services.get<SignIns>()::deviceCode) }
        keys.command(AccountKeys.SignInOffline) { app -> command(app.services.get<SignIns>()::offline) }
        keys.command(AccountKeys.SignInCode) { app -> command(app.services.get<SignIns>()::code) }
        keys.command(AccountKeys.CancelSignIn) { app -> command(app.services.get<SignIns>()::cancel) }
        keys.command(AccountKeys.SignOut) { app ->
            val store = app.services.get<SessionStore>()
            command { val _ = store.signOut() }
        }
        keys.command(AccountKeys.RemoveAccount) { app ->
            val directory = app.services.get<AccountDirectory>()
            val store = app.services.get<SessionStore>()
            command { request -> directory.remove(request, store) }
        }
        keys.command(AccountKeys.SetFace) { app ->
            val directory = app.services.get<AccountDirectory>()
            val store = app.services.get<SessionStore>()
            command { choice -> directory.setFace(choice, store) }
        }
        keys.command(AccountKeys.PlayAs) { app ->
            val directory = app.services.get<AccountDirectory>()
            val store = app.services.get<SessionStore>()
            command { account -> directory.playAs(account, store) }
        }
        keys.command(AccountKeys.SetRemember) { app -> command(app.services.get<AccountDirectory>()::setRemember) }
        keys.command(AccountKeys.AnswerSecondFactor) { app -> command(app.services.get<LaunchSignIn>()::answer) }
        keys.command(AccountKeys.DismissSecondFactor) { app ->
            val asking = app.services.get<LaunchSignIn>()
            command { asking.dismiss() }
        }
        keys.command(AccountKeys.UploadSkin) { app -> command(app.services.get<SkinUploads>()::upload) }
        keys.command(AccountKeys.ChooseCape) { app -> command(app.services.get<SkinUploads>()::choose) }

        keys.source(AccountKeys.SignOutAsked, sample = { false }) { window -> flowSource(window.services.get<SignOutQuestion>().asked) }
        keys.command(AccountKeys.AskSignOut) { window ->
            val question = window.services.get<SignOutQuestion>()
            command { question.ask() }
        }
        // Answered by whatever draws the accounts in the window.
        keys.owned(AccountKeys.ShowAccounts)
        keys.command(AccountKeys.AnswerSignOut) { window -> command(window.services.get<SignOutQuestion>()::answer) }
    }
}

/** The module's own words as they are now, or their keys where no localization module is brought in or it could not be made. */
private fun LevelServices.words(): Strings {
    val translations = try {
        find<Translations>()
    } catch (e: Exception) {
        log.warn("The localized strings could not be had, so the notices show their keys", e)
        null
    }
    return (translations?.current?.value ?: Translator.KEYS).strings(AccountsApi.ID)
}

private val log = LoggerFactory.getLogger("AccountsModule")

/** The providers of [registry] as a widget reads them, by what each can do, the one a name is enough for last. */
internal fun providersOf(registry: AuthProviderRegistry): List<ProviderView> =
    registry.all
        .sortedBy { it is NameAuthProvider }
        .map { provider ->
            ProviderView(
                key          = provider.id,
                name         = provider.displayName,
                kind         = when {
                    provider is NameAuthProvider -> ProviderView.OFFLINE
                    provider.capabilities.supportsDeviceCode -> ProviderView.DEVICE_CODE
                    else -> ProviderView.PASSWORD
                },
                secondFactor = provider.capabilities.supports2FA,
                registerUrl  = provider.registerUrl,
            )
        }
