# media

The video player. It answers `media-api` and brings three widgets: `media.video`, a video in place, `media.fullscreen`, the window's video over everything, and `home.new.video`, a player the person places and gives an address.

It draws and nothing else: the file is `video-fetch-api`'s, the picture and the sound `video-api`'s, the full screen the window's own.

## Keys over the window

| Key               | What it does                      |
|-------------------|-----------------------------------|
| Space, K          | plays and pauses                  |
| Left, Right       | ten seconds back and forward      |
| Home              | to the start                      |
| Up, Down, M       | louder, quieter, silent           |
| P, N              | the video before and after        |
| R                 | plays it over and over            |
| F, a double click | the full screen and back          |
| Escape            | leaves the full screen, or closes |
