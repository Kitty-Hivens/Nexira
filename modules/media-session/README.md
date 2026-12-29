# media-session

Shows what plays in the launcher to the desktop, and takes the desktop's media keys: MPRIS on Linux, the system's media controls on Windows and macOS, through libsound. A `PlayerRemote` of `player-api`.

## Use

Add `nexira.media.session` to the build. A machine with no session to join has none, and nothing else changes.

## Things to know

- **It appears with the first thing played**, not with the launcher, and goes when nothing is loaded.
- **It shows the channel**, whichever player holds it. A player beside the channel is not shown.
- **Covers are written as files**, since the desktop takes them by address. They lie in the module's own folder and only the last few are kept.
