# video-fetch-ytdlp

Fetches a video from the page of a video service with yt-dlp, as a `VideoFetcher` of `video-fetch-api`. It takes the yt-dlp on the PATH, or fetches the release build for this machine once into `tools` under the data directory. For a desktop only, since an app on a phone may not run a program it downloaded.

The file is one with picture and sound together, up to 720 lines tall: joining the two needs ffmpeg, and the whole file is fetched before it plays.
