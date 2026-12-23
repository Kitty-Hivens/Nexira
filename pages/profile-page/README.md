# profile-page

The page of the player's accounts, by provider: the account with its skin, its balance where SmartyCraft has one, and the way in where there is none.

## Using it

It is there in a build that carries `nexira.profile.page`, and `PagesKeys.Show` with `ProfilePage.Screen` opens it. On the desktop the rail opens the card of [`accounts-nx`](../../modules/accounts-nx/README.md) in its place, and this page is what a window under 640 dp shows.

| Kind                      | What it draws                                                                    |
|---------------------------|----------------------------------------------------------------------------------|
| `screen.profile`          | The page, with the slots `nav`, `skin`, `account` and `signin`.                  |
| `profile.nav`             | The providers to choose from, and which of them the launcher shows.              |
| `profile.skin.section`    | The player's skin in 3D with its upload.                                         |
| `profile.account.section` | The SmartyCraft account, or its sign-in.                                         |
| `profile.signin`          | The Microsoft account, or its sign-in.                                           |
| `profile.balance`         | The balance of the SmartyCraft account that is playing, for a slot of any other. |

## What to know

- **The sign-in forms are `accounts-nx`'s**, so the page and the card sign in alike.
- **What only one provider has stands in that provider's own section**, never in what all accounts share.
- **`profile.balance` draws nothing for an account of another provider**, so it can stand in a slot unconditionally.
