# notices-nx

The notices drawn with the kit: the stack of live ones over the window and the history of what was posted.

## Use

Add `nexira.notices.nx` to the build and place its widgets:

| Kind                    | What it is                                                                            |
|-------------------------|---------------------------------------------------------------------------------------|
| `notifications.stack`   | The live notices, newest on top. A resident of the composition, over the whole window |
| `notifications.history` | What was posted, with the switch not to be disturbed                                  |

What keeps the notices is `notices`, or any other module that answers `nexira.notices`.

## Things to know

- **A button runs from where the stack stands**, so a command of the composition is reached. One nothing answers is logged.
- **Not to be disturbed is this module's setting**, `settings/notices.nx.json`. The notices are posted and kept all the same, and age out unseen.
- **A swipe begins after the touch slop**, for a mouse as for a finger, so a press that moved a little is still a press.
