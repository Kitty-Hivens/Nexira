# players

The players drawn with the kit. Each is a widget over the channel of `player-api`, so two of them on one surface show one playback.

## Use

Add `nexira.players` to the build and place its widgets:

| Kind                                                                              | What it is                                                                           |
|-----------------------------------------------------------------------------------|--------------------------------------------------------------------------------------|
| `home.new.player.cover`                                                           | The cover beside the words, the transport under them                                 |
| `home.new.player.readout`                                                         | The position and the length as the largest thing                                     |
| `home.new.player.seeded`                                                          | A card in the colours of the cover                                                   |
| `home.new.playback.mini`                                                          | The transport as one strip                                                           |
| `home.new.player.column`, `ground`, `record`, `tile`, `timeline`, `token`, `wave` | Desktop only. `column`, `ground`, `record` and `wave` draw the envelope of the track |

## Things to know

- **They play nothing.** What plays is whoever holds the channel. Without a module that answers `nexira.player` they draw nothing.
- **A cover is decoded through `raster-api`**, to 512 pixels at most. Without a provider the card has no picture.
- **A picked file with no path of its own**, as a phone gives, is copied under the launcher's data directory.
