# news

The news channels of every module, with the pages loaded of each. It answers [`news-api`](../news-api/README.md), has no channel of its own and draws nothing.

## Using it

Require `nexira.news`. Bring channels with modules that contribute a `NewsSource`: [`news-curated`](../news-curated/README.md), [`news-syndication`](../news-syndication/README.md), and SmartyCraft's own module. Draw them with [`news-feed`](../news-feed/README.md) or a widget of your own.

## What to know

- **`NewsBoard` holds the rules**: one load per channel at a time, an entry listed once however often it comes, and a walk that ends on a page with nothing new.
- **What is loaded lives in memory** and counts as recent for as long as the source says, ten minutes unless it says otherwise. A fallback is never recent.
- **Channels are listed in the order their modules load.** The first module to bring an id keeps it, and the log names the second.
- **A module that leaves takes its channel with it**, and one loaded again starts its channel over.
