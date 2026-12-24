# player-api

What is playing in the application, the commands that drive it, and what a module implements to be one of the things that play.

## Use

```kotlin
val now = rememberScopedSource(PlayerKeys.Now).valueOrNull()
val run = rememberScopedCommand(PlayerKeys.Do)

Button(enabled = run != null) { run?.invoke(PlayerCommand.Toggle) }
```

To play something of your own, contribute a `PlayerContribution`. Take the channel with `claim.take()`, let it go with `claim.drop()`, and make no sound after `hold(false)`.

To show the channel somewhere outside the launcher, contribute a `PlayerRemote`: it is handed what plays and the command that drives it.

`Track.tagged` names a track by the tags of its file, and `fileTrack` by the name of the file until they are read.

## Things to know

- **One player holds the channel**: the latest to take it. When it lets go, the one before has it back and is not started.
- **A player that never asks** plays beside the channel, and nothing here touches it.
- **`Open` goes to the player that opens files**, whoever holds the channel.
- **Ask `can` before you draw a control.** A command the player cannot carry out does nothing.
