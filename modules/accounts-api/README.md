# accounts-api

Who the launcher is signed in as, the accounts it keeps, and everything a person does with them. Nothing here carries a secret: no token and no password ever comes back out.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:accounts-api"))
}
```

```kotlin
val session = rememberScopedSource(AccountKeys.Session).valueOrNull()
val playAs = rememberScopedCommand(AccountKeys.PlayAs)

accounts.forEach { account ->
    AccountRow(account.name) { playAs?.invoke(AccountRef(account.providerKey, account.accountId)) }
}
```

| Key                       | What it carries                                                                                   |
|---------------------------|---------------------------------------------------------------------------------------------------|
| `Session`                 | Signed in, signed out, or the start is still finding out.                                         |
| `Accounts`                | Every stored account. Null until the store has first answered.                                    |
| `Providers`               | What a person can sign in with in this build, and how: a password, a device code or a name alone. |
| `Remember`                | Whether a sign-in is kept.                                                                        |
| `KeptInFile`              | Whether what a sign-in keeps goes to a file of the launcher's and not to the system's keyring.    |
| `SignIns`                 | The sign-ins under way or failed, by provider. The device code is here.                           |
| `SecondFactor`            | A launch waiting for a code.                                                                      |
| `SkinUploads`, `Removals` | How the latest upload and the latest removal ended, by provider.                                  |
| `SignOutAsked`            | Whether this window is asking about signing out.                                                  |

| Command                                               | What it does                                                                             |
|-------------------------------------------------------|------------------------------------------------------------------------------------------|
| `SignInPassword`, `SignInDeviceCode`, `SignInOffline` | Signs in with a provider, by the way its `kind` names. Read the progress from `SignIns`. |
| `SignInCode`, `CancelSignIn`                          | Answers the second factor of a sign-in, or gives the sign-in up.                         |
| `PlayAs`                                              | Makes an account its provider's active one and plays as it.                              |
| `RemoveAccount`, `SignOut`                            | Forgets one account, or all of them. At once, so ask first.                              |
| `AskSignOut`, `AnswerSignOut`                         | Asks that question in the window, and answers it.                                        |
| `ShowAccounts`                                        | Shows the accounts in this window. Unanswered where nothing draws them.                  |
| `ShowSignIn`                                          | Shows the sign-in with one provider there. `toPlayWith` finds the one a game needs.      |
| `UploadSkin`                                          | Puts a skin or a cape on an account.                                                     |
| `ChooseCape`                                          | Wears a cape the service itself gave, or takes it off.                                   |
| `SetRemember`                                         | Changes `Remember`.                                                                      |
| `AnswerSecondFactor`, `DismissSecondFactor`           | Answers the code a launch waits for, or gives the launch up.                             |

## What to know

- **Name no provider in a screen.** Draw a form for each of `Providers` by its `kind`, `PASSWORD` or `DEVICE_CODE`, and pass its `key` on. A service nobody had heard of when the screen was written is then signed in with as well.
- **One provider has one active account, out of any number.** It is the first of its provider in `Accounts`, and it is the one meant wherever a command names a provider alone. A sign-in that is kept makes its account the active one, and once that is removed, the one before it is active again.
- **Say where a sign-in goes.** Where `KeptInFile` is true, the form tells it before the person signs in, one that asks for no password as well.
- **`AccountAppearances` is a service and no key**: how an account of any provider looks, asked of its own service, for whoever draws players.
- **A command answers nothing.** Give an upload or a removal a `ticket` and look for the same one in the source. `outcomeOf` waits for it.
- **A failure is a word, not a sentence.** Choose your own text by `code`. `detail` and `message` are the service's own words, shown beside it.
- **A refused sign-in has a code for each reason a person can act on**, `SignInError.WRONG_PASSWORD` say. `message` is worth showing only beside `REJECTED`, `FAILED` and a code you do not know.
- **`SkinUpload.slim` is yours to say.** Read it off the picture: a provider sends the file and does not look into it. A skin from the wardrobe has it in `LookView.slim`.
- **Only what every service has belongs here.** A balance or a change of name is one provider's own business and has its place on that provider's page.

## What answers it

[`accounts`](../accounts/README.md). A module outside this tree names the API in its manifest as `nexira.accounts=6.0`.
