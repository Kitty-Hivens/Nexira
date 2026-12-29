# diagnostics

Writes crash reports and makes the diagnostic bundle. It answers [`diagnostics-api`](../diagnostics-api/README.md) and draws nothing.

## Putting it into an assembly

Put it on the class path, and `CrashReports.found` writes crashes to `crash-reports` in the data folder. That needs `app-files` and `app-information`, and nothing else.

For the bundle, bring `DiagnosticsModule` in as well. It takes `ISettingsService` from the services, for what recovery switched off, and uses the language module for the lines a person reads in an issue. Without one they are in English.

## What to know

- **Everything that leaves goes through `Scrub`**: secrets are redacted and the home folder is written as `~`. A new entry of the bundle gets that by itself, a new address has to ask for it.
- **The launcher sends nothing.** It writes a file and opens an address, and the person does the rest.
- **What led up to a crash comes from `artifacts/action-ring`.** Record an action there at its boundary, and name no account.
- **A crash's issue is in English**, since the crash can come before a language is known.
