# news-packs

A news channel of the packs a person has: the newest build of each, with the first words of its changelog.

## Using it

Name `nexira.news.packs` in the document. The channel is `packs`. It needs the packs and the catalogue modules.

## What to know

- **It asks the source each pack came from**, for the ten packs played last, at most once an hour. A source that does not answer leaves its packs out.
- **`NewsItem.packId` names the pack**, so a surface opens its page and draws its own picture.
- **Two copies of one pack are one entry**, about the copy played last. A pack of the person's own has no news.
