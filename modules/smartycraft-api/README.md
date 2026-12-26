# smartycraft-api

What only a SmartyCraft account has: the balance and the clan. An account of `accounts-api` carries neither, since no other provider has them.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:smartycraft-api"))
}
```

```kotlin
val standings = rememberScopedSource(SmartyCraftKeys.Standings).valueOrNull().orEmpty()

standings[account.uuid]?.let { BalanceCard(it.balance) }
```

| Key         | What it carries                                                                |
|-------------|--------------------------------------------------------------------------------|
| `Standings` | The balance and the clan of each account, by the player's uuid without dashes. |

## What to know

- **An absent account is not a balance of zero.** SmartyCraft says both only as it signs somebody in, and nothing is kept between runs. Draw nothing for it.
- **It is as old as the sign-in.** Money spent on the site since is not in it.
- **`SmartyCraftApi.PROVIDER` is the key of these accounts** in `accounts-api`. Compare `providerKey` with it before drawing any of this.
- **`SmartyCraftApi.TOP_UP_URL` is a page for the browser.** Open it with the system's command.

## What answers it

[`client-auth-smartycraft`](../../engine/client-auth-smartycraft/README.md). A module outside this tree names the API in its manifest as `nexira.smartycraft=1.1`.
