# news-syndication

A news channel read from an RSS or Atom address the person names. No address ships with it.

## Using it

Name `nexira.news.syndication` in the document. The channel is `syndication`, and it waits until its address is set, with `NewsRequest.SetAddress` or in the launcher's settings. The address is kept in the settings domain `news.syndication`.

## What to know

- **One GET, to the host the person named and to no other**, and none while there is no address. Only http and https, up to 2 MB.
- **Links and pictures are dropped as the document is parsed.** Nobody vetted the address, so its entries are text and nothing they name is fetched.
- **An answer with no entries is a failure**, since it means the address is not a feed.
- **The parser resolves no DTD and no external entity.**
