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

Then put it into `AuthProviderRegistry`, and the last two into `AppearancesByProvider` and `SkinUploaders` under the same key. The launcher does all of that in `engine/client-launcher`, in `Modules.kt`.

## Who a game is played as

`GameSessions` is what a launch asks, once, and the [`accounts`](../../modules/accounts/README.md) module answers:

```kotlin
when (val answer = sessions.open(need.provider, pack.displayName)) {
    is SessionAnswer.Ready -> start(answer.session)
    is SessionAnswer.Failed -> startOffline(answer.name)   // cause: refused, not reached, or neither
    SessionAnswer.NoAccount -> askToSignIn(need.provider)
    SessionAnswer.NoProvider -> startOffline(shown.playerName)
    SessionAnswer.GivenUp -> Unit                          // the person was asked for a code and changed their mind
}
```

It takes as long as the person does, and cancelling it takes the question away.

## What to know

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
