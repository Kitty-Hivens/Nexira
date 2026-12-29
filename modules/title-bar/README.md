# title-bar

The title bar a window draws for itself where it wears no frame of the system's: the widget `appshell.region.top`.

It has the slots `left`, `center` and `right`, a lane the window is dragged by, and the caption buttons.

## Things to know

- **It works on the window it is drawn in**, `HostSystemKeys.Window`. The buttons ask that of it, and the lane tells `Window.frame` where it is. The window manager moves the window.
- **At its left edge stands the application's mark**, `AppInformation.mark`, in the lead colour, or a crescent moon for an application that has none.
- **Close is a request**, `Window.requestClose()`, so the main window may hide to the tray instead.
- **A button stands only for what the window allows**, `WindowState.allows`. Close always stands.
- **A window with the system's frame, one in full screen, and a phone, get no buttons.** The slots are drawn all the same.
