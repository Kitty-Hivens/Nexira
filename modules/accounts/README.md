# accounts

Answers [`accounts-api`](../accounts-api/README.md): keeps the accounts, signs in, signs the stored account in at the start, keeps which account is active and sends skins. It answers [`account-sessions-api`](../account-sessions-api/README.md) as well, which a launch reads, and takes what is brought by [`account-provider-api`](../account-provider-api/README.md). It draws nothing.

## Putting it into an assembly

Bring `AccountsModule` in like any other compiled module. It takes these from the services:

| Name               | Why                                                                                                                |
|--------------------|--------------------------------------------------------------------------------------------------------------------|
| `SecretVault`      | Required, under `nexira.host.auth`. What the secrets are kept in. The host opens it, a keyring being the system's. |
| `HostFiles`        | Required. `credentials.json`, the list of the accounts, which the module claims.                                   |
| `CurrentLaunch`    | From [`launch-api`](../../engine/launch-api/README.md), where the build has a launch. Whether a game is up.        |
| `ISettingsService` | Required. The person's choices.                                                                                    |

What went wrong is posted on the notices' board, in the module's own words, and goes to the log only where nothing keeps notices.

Who a person can sign in with is not a service. Each provider is a module of its own that carries an `AccountProviderContribution` ([`account-provider-api`](../account-provider-api/README.md) shows how to write one), and this module takes every one the host has. A build without any lists no providers and still starts.

## What to know

- **Providers come and go with their modules**, while the launcher runs. `AccountKeys.Providers` follows, and a stored account whose provider is absent stays stored and fronts nothing.
- **The start signs in when `Session` is first read.** A launcher that never reads it lists the accounts and is signed in as nobody.
- **A refused account passes the start on.** Where the account in front was refused, or has nothing to sign in with, the start goes with the account of the next provider. The refused one stays stored, and stays the one the person chose. With no network nobody was refused, so the account in front stays.
- **Uploads go one at a time per provider.** A second one asked while the first is under way is dropped.
- **A session is asked about before it is replaced.** `SessionChecks` asks the provider (`AuthProvider.check`) at the start and for a launch. One that stands is gone with, and any other answer, or none within ten seconds, ends in a sign-in.
- **Nobody is asked while a game is running or starting.** The session is then gone with as it is: the check could land in the middle of the game's own join, and a sign-in would end the session it is played with. `CurrentLaunch` does not say whose game it is, so any game counts.
- **A launch makes one sign-in at most.** `LaunchSignIn` answers `GameSessions`, and the code is asked for through `AccountKeys.SecondFactor`. The start never signs in an account that has a second factor.
- **A launch renews what can be renewed.** The session of a `RefreshableAuthProvider` is renewed when its token would not last four hours more, since nothing renews the one a running game was given. `SessionRenewals` does it for the launch and for the start, one at a time. In offline mode nobody is asked.
- **A sign-in that is not kept is who plays**, before the stored account of the same provider. `SessionStore.signedIn` answers by the provider the sign-in was made with and never by a name.
- **Tokens leave only through `LaunchSessions` and `GameSessions`**, which are handed under `nexira.host.auth`. Every other service that holds one is offered to this module alone, so a module that depends on the accounts finds none.
- **The secrets are in the vault and never in `credentials.json`.** `CredentialsManager` keeps both. Where the vault is a file of the launcher's, `AccountKeys.KeptInFile` says so.
- **The second factor is of an account.** `markTwoFactor` and `clearTwoFactor` take whose it is, and leave the other accounts of the provider alone.
- **The first account of a provider is its active one.** `CredentialsManager` keeps that order, and `setActive` changes it.
- **There is no active account across providers.** A launch plays as the active account of the provider its pack needs. The launcher itself shows the account `PlayAs` was last asked for, and where nobody was chosen, or that account or its provider is gone, a licence first and then the order the providers are offered in.
