# accounts

Answers [`accounts-api`](../accounts-api/README.md): signs in, signs the stored account in at the start, keeps which account is active and sends skins. It draws nothing.

## Putting it into an assembly

Bring `AccountsModule` in like any other compiled module. It needs `nexira.host.auth`, and takes these from the services:

| Name                                 | Why                                                                                               |
|--------------------------------------|---------------------------------------------------------------------------------------------------|
| `AccountStore`                       | Required. Where the accounts and their secrets are kept.                                          |
| `AuthProvider`                       | Required. The provider that takes a password.                                                     |
| `AuthProviderRegistry`               | Required. Every provider of the build. One that refreshes its sessions is refreshed at the start. |
| `NameAuthProvider`                   | Optional, in the registry. Playing under a name.                                                  |
| `SkinUploaders`                      | Required for skins. What dresses the accounts of each provider.                                   |
| `ISettingsService`                   | Required. The person's choices.                                                                   |
| `AccountsHost`                       | Optional. Says out loud what went wrong. Without it that goes to the log only.                    |

The providers are in [`client-auth`](../../engine/client-auth/README.md).

## What to know

- **The start signs in when `Session` is first read.** A launcher that never reads it lists the accounts and is signed in as nobody.
- **Uploads go one at a time per provider.** A second one asked while the first is under way is dropped.
- **A launch signs its account in anew.** `LaunchSignIn` answers `GameSessions`: one login for each launch, and the code asked for through `AccountKeys.SecondFactor`.
- **Tokens leave only through `LaunchSessions` and `GameSessions`.** Neither is part of the API, so only code that compiles against this module or the engine can name them.
