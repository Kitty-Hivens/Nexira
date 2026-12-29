# account-provider-api

What a module that brings the accounts of a service compiles against, and nothing else: `nexira.accounts.provider` 1.0. All of it is one file, [`AccountProvider.kt`](src/main/kotlin/dev/hivens/accounts/provider/api/AccountProvider.kt), in the order a provider is written in. It names no service and does no work: [`accounts`](../accounts/README.md) takes what the modules bring. [`accounts-smartycraft`](../accounts-smartycraft/README.md) and [`accounts-microsoft`](../accounts-microsoft/README.md) are two that do.

A session carries tokens, so this is an API of its own. Who only shows who is signed in reads [`accounts-api`](../accounts-api/README.md).

## Writing a provider

Implement `AuthProvider`, and beside it whichever of these the service has:

| Interface                 | When                                                                                                                           |
|---------------------------|--------------------------------------------------------------------------------------------------------------------------------|
| `AuthProvider`            | Always. The id, the name, what it can do, and a sign-in with a name and a password.                                            |
| `DeviceCodeAuthProvider`  | It hands out a code to enter in a browser. `login` is then never called.                                                       |
| `NameAuthProvider`        | A name is enough for it, and it proves nothing.                                                                                |
| `RefreshableAuthProvider` | It renews a session without asking the person.                                                                                 |
| `AccountAppearances`      | It says what an account wears: the skin, the cape worn now, whether a cape is allowed, the capes it gave. From `accounts-api`. |
| `SkinUploader`            | It takes a skin or a cape, or lets one of its own capes be chosen.                                                             |

Then bring it in a module of its own, as an `AccountProviderContribution`:

```kotlin
object ExampleAccounts : AccountProviderContribution {
    override val id = "example.accounts"
    override val label = "example.name"
    override val provider = "example"  // what stored accounts and packs name it by, so it never changes
    override val rank = 30             // the lowest is offered first

    override fun open(services: LevelServices, kept: KeptSessions): AccountProvider {
        val http = services.get<HttpClientProvider>()
        return AccountProvider(ExampleAuthProvider(http), appearances = ExampleAppearances(http), skins = ExampleSkins(http))
    }
}
```

A module compiled into the launcher lists it among its `contributions` and names `AccountProviderApi` in `requires`. A jar lists it in `META-INF/services/dev.hivens.accounts.provider.api.AccountProviderContribution` and names `nexira.accounts.provider=1.0` in `Nexira-Module-Requires`. Nothing else has to change: the sign-in screens, the launch and the wardrobe find the provider through the accounts module. Leave the module out of a build and the provider is gone from it.

## What to know

- **`open` may answer null.** Do so where the build or its configuration has nothing to sign in with, and the provider is not offered.
- **`KeptSessions` holds the accounts of your provider and no other's**, tokens and all. Nothing else of the store is handed to you.
- **An id belongs to whoever brought it first**, and one a module compiled in brings is refused to every other. A provider whose `AuthProvider.id` is not the id it was brought under is left out.
- **`licensed` says that an account is a licence of the game.** A pack that names no provider is played as one of those, and it fronts the launcher where the person named nobody. `rank` decides only which form is offered first. False by default.
- **`gameUserType` is what the game is told an account is**, its `--userType`. Leave `mojang` for a service that stands in for Mojang's, and name your own otherwise.
- **`gameTerms` is what a game is started with** for a session of yours to be accepted: JVM options, agents, the launcher's name. An agent's jar is your module's to carry. For a service that stands in for Mojang's sessions there is one, with its jar: [`authlib-redirect`](../../artifacts/authlib-redirect/README.md). The launch applies them and knows no provider. The default is nothing.
- **`check` says whether a stored session still stands.** An account with a password is signed in anew at the start and for every launch, unless you answer `STANDS`. Answer it where a new sign-in ends the session before it or asks for a code. Ask your service something that changes nothing, and answer `CANNOT_TELL`, the default, to whatever is not certain. It is never asked while a game is running or starting.
- **What a person can adjust of your service is your module's.** Keep it in a settings domain and bring a section by [`settings-page-api`](../../pages/settings-page-api/README.md).
- **A refusal is an `AuthStatus`.** The launcher has the words. Where there is a page the person puts it right on, give its address in `page`.
- **A failure quotes no answer.** The message of an `AuthException` ends in the log, and an answer to a sign-in holds a token. Drop the decoder's exception as well: it quotes its input.
- **A provider is a backend.** It speaks to its service and hands back values. It draws nothing and reads no picture: whether a skin has narrow arms comes to it in `upload`, and a wrong size is the service's to refuse.
- **`bare` is not the same as nothing known.** An account known to have no skin is drawn in a default one. Where the service did not answer, leave `bare` false.
- **`Permitted.Unknown` is an answer.** Give it rather than `No` when the service could not be asked.
- **`SessionData` is never serialised**, and its `toString` hides the secrets. `uid` is yours to use for whatever your own calls are signed with.
- **A renewal tells its new token at once.** `refresh` hands the refresh token the service changed to `rotated` before any step that can still fail, and a refusal only the person can answer is `RENEWAL_REFUSED`.
- **`NameUuid` is the uuid the game makes of a name**, for a session with no token.
- **An account outlives its provider.** Where the build has no such provider the account stays stored and fronts nothing, and it is back once the provider is.
