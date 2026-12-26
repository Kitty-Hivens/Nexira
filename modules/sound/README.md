# sound

Mixes every module's clips into one stream and answers `sound-api`.

## Use

Add `nexira.sound` to the build. `SoundOut.found` finds it. A module that draws with the kit needs nothing more, since the components play the look's sounds themselves.

## Things to know

- **Off until it is turned on**, in `settings/sound.json`. While it is off no clip is made and no stream is opened.
- **Silent while a game runs**, and half as loud under music.
- **The stream opens with the first sound** and stops after a second of nothing. It is a row of its own in the desktop's mixer.
- **A stream that is gone is opened again**, at once or, where none can be had, ten seconds later. A loop goes on in the new one.
