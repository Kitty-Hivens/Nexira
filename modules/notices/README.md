# notices

The notices: the board they are posted on and the history of what was posted. It draws nothing. `notices-nx` draws both, and another surface can.

## Use

Add `nexira.notices` to the build. A module posts through `NoticesKeys.Board`:

```kotlin
app.find(NoticesKeys.Board)?.state?.value?.push(
    sourceKey = "pack-update:$id",
    sender = pack.displayName,
    iconUrl = null,
    severity = Severity.Info,
    kind = Kind.ActionRequired,
    title = strings.text("updateWaits"),
    actions = listOf(NotifAction(strings.text("openVersions"), NoticeCall(PackVersionsPage.OPEN_ID, id))),
)
```

## Things to know

- **A button is data.** `NoticeCall` holds the id of a command and the string it is run with, or null for a command that takes nothing. The surface that draws the notice runs it from where it stands, so a command of the composition, one that opens a page, is reached.
- **A command may be answered only while some widget is drawn**, and a person may have taken that widget out. `NoticeCall.otherwise` is what runs then.
- **A button with no call only takes the notice away.**
- **One source is one group.** A notice of the same `sourceKey` goes on top of the group, and a step of progress replaces the step before it.
- **The history is `notifications.json`** in the data directory, the last 200. Steps of progress are not written to it.
- **The body is redacted** before it is shown or kept.
