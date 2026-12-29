# pages

The page a composition shows, and the widget `pages.host` that draws it. The keys are in [`pages-api`](../pages-api/README.md).

## Use

Add `nexira.pages` to the build and place the host where the pages go. The shipped document holds it in the centre:

```json
{ "kind": "pages.host", "instance_id": "pages" }
```

The screens come from the modules. A screen somebody arranged stands in the host's slot named by the screen's id, and any other is drawn by the widget its module named.

## Things to know

- **It keeps no stack.** What was shown before is the history module's, which is told of every page and brings an older one back. With none only the page shown is kept.
- **A screen shown over the page leaves that page drawn under it.** `PagesKeys.Shown` is the screen on top, `PagesKeys.Standing` the page under it. The host draws both, and the frame around it is arranged by the second.
- **An overlay come back to stands on the page it was opened from**, not on a page opened out of it. That page is read from the history, where the build has one.
- **What an overlay rewrites is its own.** The page under it keeps the values it had.
- **A page whose screen goes away gives way to the start**. Under an overlay it leaves nothing there.
- **A page comes after the press was answered.** One nobody has been to is made some frames later, since making it holds the thread that draws, and of pages asked for while another arrives only the last is made.
- **A page being left keeps the size it had**, whatever stands beside the next one, and is cut at the room there is. Laid out for that room it would hold the press for longer than the next page takes to make.
