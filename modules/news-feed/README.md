# news-feed

The widget of a news channel for a rail, `appshell.rightrail.compactnews`, over [`news-api`](../news-api/README.md).

## Using it

Add `nexira.news.feed` to the build and place the widget. It needs `nexira.news`, which comes in with it, and shows whatever channels the other modules bring.

| Property      | What it does                                                                                                          |
|---------------|-----------------------------------------------------------------------------------------------------------------------|
| `maxItems`    | How many entries, 0 for all of them, loaded as the reader scrolls.                                                    |
| `showTitle`   | The channel's name, and the list to pick another from.                                                                |
| `imageSource` | The small picture of an entry or the full one.                                                                        |
| `channel`     | The channel the widget starts on, by its id. Empty is the first there is. Written in the document, not in the editor. |

## What to know

- **A person picks the channel on the widget itself**, under its title, and the choice is kept with that widget.
- **An entry about an installed pack opens the pack's page**, any other its address, and one with neither is text.
- **`CompactNewsFeed` is the same rail without the document**, handed a channel and what to do with a request.
