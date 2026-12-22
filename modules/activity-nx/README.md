# activity-nx

What the launcher is doing and what is selected, drawn with the kit over [`activity-api`](../activity-api/README.md).

## Using it

Name `nexira.activity.nx` in the document and place its widgets:

| Kind                     | What it draws                                                                             |
|--------------------------|-------------------------------------------------------------------------------------------|
| `appshell.activity.pill` | An object floating over the window: the work under way, or the selection and its actions. |
| `home.new.progress`      | A card that names the work running longest.                                               |

## What to know

- **One JVM jar for the desktop and the phone**, with no platform code and no `expect`. `scripts/android-links.py` tells what it calls and the phone lacks.
- **The object draws over the window, not in the slot it is placed in.** Its place in the document only says that it is there.
- **A selection takes the body**, and the work goes on beside it as one face. Escape drops the selection first.
- **A failure is said in the module's words.** The machine's reason stays in the log and the notice.
- **The kinds are named by saved documents** and do not change.
