# video-fetch-ytdlp

Fetches a video from the page of a video service with yt-dlp, as a `VideoFetcher` of `video-fetch-api`. It takes the yt-dlp on the PATH, or fetches the release build for this machine once into `tools` under the data directory. For a desktop only, since an app on a phone may not run a program it downloaded.

It reads the page once and takes two files from it, the picture in the quality it is asked for and the sound in two channels. Joining them needs ffmpeg on the PATH. Without it only the files that hold both are offered, and on YouTube that is one, in 360p. The whole video is fetched before it plays.

The configuration of yt-dlp you have on the machine is read, so cookies and a proxy named there work. A picture or a sound it asks for in place of the video is not taken.
