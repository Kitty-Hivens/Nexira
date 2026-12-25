# video-fetch

Answers `video-fetch-api`. It keeps the videos in `video-cache` under the data directory, up to 600 MB with the longest unwatched deleted first, and fetches those that are files at their address. Every other address goes to the first `VideoFetcher` a module brings that takes it.
