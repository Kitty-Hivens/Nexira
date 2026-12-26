# client-auth

What a sign-in provider is, and where accounts are kept. The providers stand beside it: [`client-auth-smartycraft`](../client-auth-smartycraft/README.md) and [`client-auth-microsoft`](../client-auth-microsoft/README.md). Everything above reads [`accounts-api`](../../modules/accounts-api/README.md) and never this.

## Writing a provider

Implement `AuthProvider`, and beside it whichever of these the service has:

| Interface                 | When                                                                                                       |
|---------------------------|------------------------------------------------------------------------------------------------------------|
| `AuthProvider`            | Always. The id, the name, what it can do, and a sign-in with a name and a password.                        |
| `DeviceCodeAuthProvider`  | It hands out a code to enter in a browser. `login` then throws.                                            |
| `NameAuthProvider`        | A name is enough for it, and it proves nothing.                                                            |
| `RefreshableAuthProvider` | It renews a session without asking the person.                                                             |
| `AccountAppearances`      | It knows what an account wears: the skin, the cape worn now, whether a cape is allowed, the capes it gave. |
| `SkinUploader`            | It takes a skin or a cape, or lets one of its own capes be chosen.                                         |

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

A module compiled into the launcher lists it among its `contributions`. A jar lists it in `META-INF/services/dev.hivens.auth.AccountProviderContribution`. Nothing else has to change: the [`accounts`](../../modules/accounts/README.md) module takes every one there is, and the sign-in screens, the launch and the wardrobe find the provider through it. Leave the module out of a build and the provider is gone from it.

## Who a game is played as

`GameSessions` is what a launch asks, once, and the [`accounts`](../../modules/accounts/README.md) module answers:

```kotlin
when (val answer = sessions.open(need?.provider, pack.displayName)) {
    is SessionAnswer.Ready -> start(answer.session, answer.terms)
    is SessionAnswer.Failed -> startOffline(answer.name)   // cause: refused, not reached, or neither
    is SessionAnswer.NoAccount -> askToSignIn(answer.provider)
    SessionAnswer.NoProvider -> startOffline(shown.playerName)
    SessionAnswer.GivenUp -> Unit                          // the person was asked for a code and changed their mind
}
```

Null for a provider asks for a licence of the game, whoever gives one. The call takes as long as the person does, and cancelling it takes the question away.

## What to know

- **`open` may answer null.** Do so where the build or its configuration has nothing to sign in with, and the provider is not offered.
- **`KeptSessions` holds the accounts of your provider and no other's**, tokens and all. Nothing else of the store is handed to you.
- **An id belongs to whoever brought it first**, and one a module compiled in brings is refused to every other. A provider whose `AuthProvider.id` is not the id it was brought under is left out.
- **`licensed` says that an account is a licence of the game.** A pack that names no provider is played as one of those. False by default.
- **`gameUserType` is what the game is told an account is**, its `--userType`. Leave `mojang` for a service that stands in for Mojang's, and name your own otherwise.
- **`gameTerms` is what a game is started with** for a session of yours to be accepted: JVM options, agents, the launcher's name. The launch applies them and knows no provider. The default is nothing.
- **A provider is a backend.** It speaks to its service and hands back values. It draws nothing and reads no picture: whether a skin has narrow arms comes to it in `upload`, and a wrong size is the service's to refuse.
- **`bare` is not the same as nothing known.** An account known to have no skin is drawn in a default one. Where the service did not answer, leave `bare` false.
- **`Permitted.Unknown` is an answer.** Give it rather than `No` when the service could not be asked.
- **`SessionData` is never serialised.** Its `toString` hides the secrets, and `CredentialsManager` keeps them in the vault.
- **A refresh tells its new token at once.** `RefreshableAuthProvider.refresh` hands the rotated refresh token to `rotated` before any step that can still fail, and a refusal only the person can answer is `RENEWAL_REFUSED`.
- **A failure quotes no answer.** The message of an `AuthException` ends in the log and on the screen, and an answer to a sign-in holds a token. Drop the decoder's exception as well: it quotes its input.
- **The second factor is of an account.** `markTwoFactor` and `clearTwoFactor` take whose it is, and leave the other accounts of the provider alone.
- **The first account of a provider is its active one.** `CredentialsManager` keeps that order, and `setActive` changes it.
- **An account outlives its provider.** Where the build has no such provider the account stays stored and fronts nothing, and it is back once the provider is.
