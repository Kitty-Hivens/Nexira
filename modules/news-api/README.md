# news-api

The news channels there are, with what is loaded of each, and how a module brings a channel.

## Using it

```kotlin
dependencies {
    implementation(project(":modules:news-api"))
}
```

Show a channel:

```kotlin
val channels by rememberSource(NewsKeys.Channels)
val ask = rememberCommand(NewsKeys.Ask)

LaunchedEffect(id) { ask(NewsRequest.Open(id)) }
channels.first { it.id == id }.items.forEach { Row(it) }
```

Bring one: contribute a `NewsSource`.

```kotlin
object ForumNews : NewsSource {
    override val id = "forum"
    override val label = "forum.news"
    override fun open(services: LevelServices) = object : NewsFeed {
        override suspend fun page(page: Int) = NewsPage(readPage(page), hasMore = page < last)
    }
}
```

| Key        | What it carries                                                                            |
|------------|--------------------------------------------------------------------------------------------|
| `Channels` | Every channel, in the order the modules bring them, with its loaded entries and its state. |
| `Ask`      | Loads a channel's first page, its next one or everything again, or names its address.      |

## What to know

- **Nothing is loaded until somebody asks.** `Open` as the channel comes on show, `More` at the end of what is loaded, `Reload` for a retry. `Open` does nothing while what is loaded is recent.
- **A channel is one for the application.** Two widgets on it show the same entries and load them once.
- **A failed page keeps what was loaded before it.** `state` says it failed, and asking the same again is safe.
- **An entry with a `packId` is about an installed pack**: open its page rather than `url`. One with neither opens nowhere, draw it as text.
- **A channel with an `address` waits for the person to name one.** `configured` tells it from an empty channel.
- **`page` throws when it cannot be read.** The log names the channel. An empty page means the channel has nothing.
- **`open` asks the network for nothing**, so a channel nobody opens costs nothing.

## What answers it

The [`news`](../news/README.md) module. A module outside this tree names the API in its manifest as `nexira.news=4.0`.
