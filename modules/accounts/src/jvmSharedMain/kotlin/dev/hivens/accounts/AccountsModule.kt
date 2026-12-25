package dev.hivens.accounts

import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.module.api.HostGates
import dev.hivens.accounts.api.FaceChoice
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthProvider
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.auth.GameSessions
import dev.hivens.auth.NameAuthProvider
import dev.hivens.auth.RefreshableAuthProvider
import dev.hivens.auth.SkinUploaders
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.command
import dev.hivens.services.find
import dev.hivens.scope.flowSource
import dev.hivens.services.get
import dev.hivens.scope.service
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The accounts and sign-in module as the application carries it: compiled in.
 */
object AccountsModule : CompiledModule {
    override val id: String = AccountsApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(AccountsModule::class.java, AccountsApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(AccountsApi.ID to AccountsApi.VERSION)

    // The sign-in machinery and the credentials it keeps, which the host hands only to a module that asks for them.
    override val requires: Map<String, ApiVersion> = mapOf(HostGates.SECRETS to ApiVersion(1, 0))

    override val contributions: List<ModuleContribution> = listOf(AccountKeysContribution)

    private const val NAME = "accounts.name"
}

/**
 * Every key in [AccountKeys], answered over the launcher's credential store and its
 * sign-in providers, and the services behind them, one each for the app, and the
 * sign-out question, one for each window.
 *
 * A widget and any other module reach the accounts through the keys, which carry no
 * secret. The services stand on the engine's credential store and sign-in providers,
 * which the host offers for now: they move into this module's own keeping next, with
 * the session's tokens out of every other module's reach by type.
 */
object AccountKeysContribution : KeyContribution {
    override val id: String = "accounts.keys"
    override val label: String = "Accounts"

    /** What the palette shows a session as. */
    private val sample = SessionView(name = "Steve", uuid = "", providerKey = AccountKeys.OFFLINE, offline = true)

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            AccountDirectory(
                accounts = services.get<AccountStore>(),
                settings = services.get<ISettingsService>(),
                host     = services.accountsHost(),
                scope    = context.coroutineScope,
            )
        }
        keys.service(ScopeLevel.App) { context -> SessionRenewals(context.services.get<AuthProviderRegistry>()) }
        // Made the first time something reads the session, which starts the startup
        // sign-in, and closed with the app's services, which stops it.
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            SessionStore(
                accounts          = services.get<AccountStore>(),
                settings          = services.get<ISettingsService>(),
                auth              = services.get<AuthProvider>(),
                // Present only where the build carries a provider that refreshes its
                // sessions, so the startup sign-in refreshes such an account exactly then.
                refreshable       = services.get<AuthProviderRegistry>().all.filterIsInstance<RefreshableAuthProvider>().firstOrNull(),
                byName            = services.get<AuthProviderRegistry>().byName,
                renewals          = services.get<SessionRenewals>(),
                host              = services.accountsHost(),
                parent            = context.coroutineScope,
                accountsChanged   = services.get<AccountDirectory>()::refresh,
            )
        }
        keys.service<LaunchSessions>(ScopeLevel.App) { context -> context.services.get<SessionStore>() }
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            SignIns(
                registry     = services.get<AuthProviderRegistry>(),
                password     = services.get<AuthProvider>(),
                accounts     = services.get<AccountStore>(),
                settings     = services.get<ISettingsService>(),
                session      = services.get<SessionStore>(),
                directory    = services.get<AccountDirectory>(),
                scope        = context.coroutineScope,
            )
        }
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            val store = services.get<SessionStore>()
            val settings = services.get<ISettingsService>()
            LaunchSignIn(
                accounts        = services.get<AccountStore>(),
                registry        = services.get<AuthProviderRegistry>(),
                renewals        = services.get<SessionRenewals>(),
                signedIn        = store::signedIn,
                reuses          = { settings.getSettings().experimentalReuseSession },
                offline         = { settings.getSettings().isOfflineMode },
                renewed         = store::renewed,
                accountsChanged = services.get<AccountDirectory>()::refresh,
            )
        }
        keys.service<GameSessions>(ScopeLevel.App) { context -> context.services.get<LaunchSignIn>() }
        keys.service(ScopeLevel.App) { context ->
            val services = context.services
            SkinUploads(
                uploader = services.get<SkinUploaders>()::of,
                accounts = services.get<AccountStore>(),
                signedIn = { provider -> services.get<SessionStore>().signedIn(provider)?.session },
                scope    = context.coroutineScope,
            )
        }

        keys.service(ScopeLevel.Window) { context ->
            val store = context.services.get<SessionStore>()
            SignOutQuestion(store.state, context.coroutineScope) { val _ = store.signOut() }
        }

        keys.source(AccountKeys.Session, sample = { SessionState.SignedIn(sample) }) { app ->
            flowSource(app.services.get<SessionStore>().state)
        }
        keys.source(AccountKeys.Accounts, sample = { emptyList() }) { app -> flowSource(app.services.get<AccountDirectory>().list) }
        keys.source(AccountKeys.Providers, sample = { emptyList() }) { app -> flowSource(MutableStateFlow(providersOf(app.services))) }
        keys.source(AccountKeys.Face, sample = { FaceChoice() }) { app -> flowSource(app.services.get<AccountDirectory>().face) }
        keys.source(AccountKeys.Remember, sample = { true }) { app -> flowSource(app.services.get<AccountDirectory>().remember) }
        keys.source(AccountKeys.SignIns, sample = { emptyMap() }) { app -> flowSource(app.services.get<SignIns>().flows) }
        keys.source(AccountKeys.SecondFactor, sample = { null }) { app -> flowSource(app.services.get<LaunchSignIn>().question) }
        keys.source(AccountKeys.SkinUploads, sample = { emptyMap() }) { app -> flowSource(app.services.get<SkinUploads>().uploads) }
        keys.source(AccountKeys.Removals, sample = { emptyMap() }) { app -> flowSource(app.services.get<AccountDirectory>().removals) }

        // The per-provider sign-in keys are declared by their ids, since a declaration
        // runs before the provider registry can be read. Each goes to the provider of
        // its key, found in the registry, and fails as unavailable where there is none.
        keys.command(AccountKeys.SignInSmartyCraft) { app ->
            val signIns = app.services.get<SignIns>()
            command { request -> signIns.password(AccountKeys.SMARTYCRAFT, request) }
        }
        keys.command(AccountKeys.SignInMicrosoft) { app ->
            val signIns = app.services.get<SignIns>()
            command { request -> signIns.deviceCode(request, AccountKeys.MICROSOFT) }
        }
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

/** The host's [AccountsHost], or one that only logs where the host provides none. */
private fun LevelServices.accountsHost(): AccountsHost = find<AccountsHost>() ?: LoggingAccountsHost

/**
 * The providers this build signs in with: the one that takes a password, and every one
 * the registry carries, by what each can do, the one a name is enough for last. Fixed
 * for the run, since the registry is.
 */
internal fun providersOf(services: LevelServices): List<ProviderView> {
    val password = services.find<AuthProvider>()
    val registered = services.find<AuthProviderRegistry>()?.all.orEmpty()
    return (listOfNotNull(password) + registered)
        .distinctBy { it.id }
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
}
