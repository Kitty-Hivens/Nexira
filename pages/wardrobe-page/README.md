# wardrobe-page

The wardrobe page in the nx look: the figure in 3D with its poses, the library of skins and capes, and the buttons that put a look on the account that is playing. It answers [`wardrobe-page-api`](../wardrobe-page-api/README.md) and draws what [`wardrobe`](../../modules/wardrobe/README.md) keeps, through the keys of [`wardrobe-api`](../../modules/wardrobe-api/README.md) alone.

## Opening it

From any module that names `wardrobe-page-api` and `pages-api`:

```kotlin
val show = rememberScopedCommand(PagesKeys.Show)
show?.invoke(Show(WardrobePage.Screen))
```

Where the page is not brought in, the screen is not there and nothing opens.

## Putting it into an assembly

Bring `WardrobePageModule` in like any other compiled module. It contributes the screen `wardrobe` to the pages and the widget `screen.wardrobe` that draws it.

| Name                  | Why                                                                                |
|-----------------------|------------------------------------------------------------------------------------|
| `nexira.wardrobe`     | Required. The skins, the capes and putting one on are all the wardrobe module's.   |
| `nexira.pages`        | Required. The page is one of the pages.                                            |
| nx and the UI layers  | Required. What it draws with.                                                      |
| `nexira.accounts`     | Used where it is there. With nobody signed in the page says so and dresses nobody. |
| history, words, looks | Used where they are there: the way back, the page's words, the look of the kit.    |

## What it shows of capes

The cape section follows what the account's service says, and only a positive finding hides it:

| The service says                        | The page shows                                                                 |
|-----------------------------------------|--------------------------------------------------------------------------------|
| a cape may be set                       | the capes, the upload tile, and the button that puts one on                    |
| nothing known                           | the same, with the hint, since a cape offered wrongly costs one refused upload |
| it gives the capes itself               | its capes to choose between or take off, and nothing to upload                 |
| a cape may not be set, and none is worn | no cape section                                                                |
| a cape may not be set, and one is worn  | the cape worn, with no upload tile and no button to change it                  |

The last row is SmartyCraft's clan cape: it stays on the account after the player leaves the clan, while setting one is the leader's alone.

## For another page

`SkinHero(player)` draws a player's skin in 3D, asked of the wardrobe and redrawn when it changes there, with a spinner until it is known and a silhouette where there is none. The profile page uses it.
