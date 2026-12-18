# client-auth

What a sign-in provider is, and where accounts are kept. The providers stand beside it: [`client-auth-smartycraft`](../client-auth-smartycraft/README.md), [`client-auth-microsoft`](../client-auth-microsoft/README.md) and [`client-auth-offline`](../client-auth-offline/README.md). Everything above reads [`accounts-api`](../../modules/accounts-api/README.md) and never this.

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

## What to know

- **A provider is a backend.** It speaks to its service and hands back values. It draws nothing and reads no picture: whether a skin has narrow arms comes to it in `upload`, and a wrong size is the service's to refuse.
- **`bare` is not the same as nothing known.** An account known to have no skin is drawn in a default one. Where the service did not answer, leave `bare` false.
- **`Permitted.Unknown` is an answer.** Give it rather than `No` when the service could not be asked.
- **`SessionData` is never serialised.** Its `toString` hides the secrets, and `CredentialsManager` keeps them in the vault.
- **The first account of a provider is its active one.** `CredentialsManager` keeps that order, and `setActive` changes it.
