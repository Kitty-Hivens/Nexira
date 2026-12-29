# accounts-nx

The accounts drawn with the kit over [`accounts-api`](../accounts-api/README.md): the player's face on the rail, the card it opens, and the sign-in forms.

## Using it

Add `nexira.accounts.nx` to the build and place its widgets:

| Kind                       | What it draws                                                                                                                                                                      |
|----------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `accounts.menu`            | Who is playing, as their face. A press opens the card: the player as a figure, the other accounts with the chosen one of each provider starred, adding an account and signing out. |
| `account.twofactor.prompt` | The code a launch waits for, asked over the window. It belongs among the residents of a composition, and a document without it never asks.                                         |

What only one provider has of an account is a widget the document puts in its slot `extras`, SmartyCraft's balance say.

A page draws the same forms: `LoginPanel` for a provider that takes a password, `DeviceCodePanel` for one that gives a code, both handed the `ProviderView`, and `PlayerHead` for a face, whose skin `AskForSkins` asks for.

## What to know

- **Another part opens the card by `AccountKeys.ShowAccounts`, and on the form of one provider by `AccountKeys.ShowSignIn`.** The widget answers both while it is drawn, so a caller with no answer leads elsewhere.
- **The card opens in a window of any size.** A narrow one it fills from edge to edge, and in a low one the figure stands beside the lists.
- **A card closed over a sign-in opens again by itself** where the provider refuses or asks for a code.
- **A press on an account is `PlayAs`**: it becomes its provider's chosen one, and the others stay as they are.
- **Only the chosen account of a provider can be signed out of**, since that is the one the API removes.
- **The figure stands on the colours of its own skin** and covers its eyes while a password is typed. A player with no skin is shown in one of the game's own.
- **A sign-in is offered for the providers there is a form for**, SmartyCraft and Microsoft. Another provider is left out, whatever it takes.
- **A Microsoft account is always kept.** A licensed pack starts as the account the store has.
- **The face is drawn from 64 colours read off the skin** the wardrobe keeps, so it is sharp at any size. Without a skin it is the sign of a person.
