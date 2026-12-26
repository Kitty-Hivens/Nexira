# profile-page

The page of the player's accounts, by provider: the account with its skin, its balance where SmartyCraft has one, and the way in where there is none.

## Using it

It is there in a build that carries `nexira.profile.page`, and `PagesKeys.Show` with `ProfilePage.Screen` opens it. The rail opens the card of [`accounts-nx`](../../modules/accounts-nx/README.md) in its place, so this page is for a layout that names it.

| Kind                      | What it draws                                                                    |
|---------------------------|----------------------------------------------------------------------------------|
| `screen.profile`          | The page, with the slots `nav`, `skin`, `account` and `signin`.                  |
| `profile.nav`             | The providers to choose from, and which account of the one shown plays.          |
| `profile.skin.section`    | The player's skin in 3D with its upload.                                         |
| `profile.account.section` | The account of the provider shown.                                               |
| `profile.signin`          | The sign-in of the provider shown, while nobody is signed in with it.            |
| `profile.balance`         | The balance of the SmartyCraft account that is playing, for a slot of any other. |

## What to know

- **It names no provider.** `profile.nav` lists those of the build, and the other widgets draw the one chosen there.
- **The sign-in forms are `accounts-nx`'s**, so the page and the card sign in alike.
- **A provider with several accounts has them listed under the providers**, and a press is `AccountKeys.PlayAs`. With one there is nothing to choose, and nothing is listed.
- **What only one provider has stands in that provider's own section**, never in what all accounts share.
- **`profile.balance` draws nothing for an account of another provider**, so it can stand in a slot unconditionally.
