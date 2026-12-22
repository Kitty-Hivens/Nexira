# activity

The list of what the launcher is doing. It answers [`activity-api`](../activity-api/README.md), knows no work of its own and draws nothing.

## Using it

Name `nexira.activity` in the document, or require it. An assembly without it has no list, and modules that tell of their work go on without one.

Bring work into the list with an `ActivitySource`, see the API. Draw it with [`activity-nx`](../activity-nx/README.md) or a widget of your own over `ActivityKeys.Feed`.

## What to know

- **`ActivityBoard` holds the rules** a surface that is always on screen needs: machine text is redacted, progress is published four times a second at most, a success leaves after four seconds, a failure stays until dismissed, and what ended is capped.
- **Work in progress is never dropped and cannot be dismissed**, or its cancel would go with it.
- **A module that leaves takes its work off the list.** A source that throws is not read again this session, and the log names it.
