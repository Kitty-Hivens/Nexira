# accounts-smartycraft

SmartyCraft accounts behind the contracts of [`account-provider-api`](../account-provider-api/README.md). It speaks to a bridge, and the bridge speaks to SmartyCraft. A build has it where the module is on its class path, `runtimeOnly(project(":modules:accounts-smartycraft"))`, and nothing else names it.

| Class                     | What it does                                                                                                                                                    |
|---------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `SmartyCraftAuthProvider` | Signs in with a name and a password, and carries a second factor through.                                                                                       |
| `SmartyCraftAppearances`  | Says where a player's skin is and whether the account may wear a cape.                                                                                          |
| `SmartyCraftSkinUpload`   | Puts a skin or a cape on.                                                                                                                                       |
| `SmartyCraftNews`         | The news of the site, which the module brings as a channel.                                                                                                     |
| `SmartyCraftModule`       | Brings all of it: the accounts as an `AccountProviderContribution`, the news as a channel, and the answer to [`smartycraft-api`](../smartycraft-api/README.md). |
| `SmartyCraftGameTerms`    | What a game is started with to join their servers, the [agent](../accounts-smartycraft-agent/README.md) in this module's resources among it.                    |
| `BridgeConfig`            | Where the bridge is, from `server-config.json` of the data folder.                                                                                              |

## What to know

- **A second factor is an exception, not a failure.** `login` throws `TwoFactorRequiredException`, and its `continuation` goes back into `completeTwoFactor` untouched.
- **Do not sign in again behind a person's back.** A new sign-in retires the session before it, the one they just unlocked with a code included. `SessionData.twoFactor` says so.
- **Uploads are signed with `SessionData.uid`.** It is the bridge's ticket, and as much a secret as the token.
- **The balance and the clan come with a sign-in only.** `SmartyCraftStandings` keeps the last answer in memory, and `SmartyCraftKeys.Standings` hands it to the modules.
- **The two switches of the settings are here.** `SmartyCraftSettingsDomain` keeps them in `settings/smartycraft.json`, took them over from `settings.json`, and still writes them there for an older build. `SmartyCraftSection` brings them to the settings page.
- **A player is known by name.** There is no asking by uuid here.
