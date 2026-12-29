# accounts-microsoft

Microsoft accounts behind the contracts of [`account-provider-api`](../account-provider-api/README.md), as a module: `nexira.microsoft`. A build has them where the module is on its class path, `runtimeOnly(project(":modules:accounts-microsoft"))`, and nothing else names it.

| Class             | What it does                                                                                                                |
|-------------------|-----------------------------------------------------------------------------------------------------------------------------|
| `MsaAuthProvider` | Signs in with a device code, goes through Xbox Live to the Minecraft services, and renews a session from its refresh token. |
| `MsaWardrobe`     | Reads the skin and the capes of an account, puts a skin on, wears one of its capes or takes it off.                         |
| `MicrosoftModule` | Brings the two above to the [`accounts`](../accounts/README.md) module as an `AccountProviderContribution`.                 |
| `MsaConfig`       | Which application it signs in as.                                                                                           |
| `MsaFlow`         | How that application does it: through Azure, or through `login.live.com` for one from before Azure.                         |

It signs in as the application of Minecraft's own launcher, the way Modrinth App does. `msa-config.json` in the data folder, or `NEXIRA_MSA_CLIENT_ID`, names another: `{"clientId": "..."}`. A blank one takes Microsoft away.

Without the launcher:

```kotlin
val provider = MsaAuthProvider(http, clientId)
val wardrobe = MsaWardrobe(http, sessionOf = { uuid -> storedSession(uuid) })
```

## What to know

- **Give it the strict client.** A Microsoft token must not go over a connection whose certificate was not checked.
- **The client id has to be let into** the Minecraft services. One Microsoft has not approved gets through its own page and is refused at `login_with_xbox`.
- **A session is renewed as the application that got it.** With another client id a kept account has to be signed in once more.
- **The access token says when it runs out**, and `expiresAt` reads it off the token. One it cannot read answers null.
- **An account of Microsoft is a licence** (`licensed`), so a pack that names no provider is played as one.
- **There are two places to read a look from.** With a live token the Minecraft services tell everything, the capes among it. Without one the session server tells what is worn now, and nothing about the capes.
- **Capes are given, never uploaded.** `upload` with `cape` is refused. `chooseCape` takes the id from `OwnedCape`.
- **It does not look into a skin.** The arms are told to it, and what is wrong with a picture is the service's answer, handed on in `detail`.
