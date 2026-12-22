# news-curated

A news channel with nothing behind it: a pool of lines that ships with the module. No request and nothing to set up.

## Using it

Name `nexira.news.curated` in the document. The channel is `curated`.

A person's own pool stands in for the one that ships: `news-curated.txt` in the data directory, one entry a line, blank lines and `#` comments skipped. It is read each time the channel is opened, so an edit shows without a restart.

## What to know

- **An entry is a line.** No date, no picture, nowhere to open.
- **The pool is in `src/main/resources/news/curated.txt`**, with the rules for a line that belongs in it. It is in Russian only.
