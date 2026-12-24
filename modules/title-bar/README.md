# title-bar

The title bar a window draws for itself where it wears no frame of the system's: the widget `appshell.region.top`.

It has the slots `left`, `center` and `right`, a lane the window is dragged by, and the caption buttons.

## Things to know

- **It holds no window.** The buttons fire `WindowKeys.Minimize`, `Maximize` and `Close`, and the lane tells `WindowKeys.Frame` where it is. The window manager moves the window.
- **A button stands only for what the window allows**, `WindowState.allowed`. Close always stands.
- **A window with the system's frame, and a phone, get no buttons.** The slots are drawn all the same.
