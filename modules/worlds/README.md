# worlds

Reads the worlds and the server list of an installed pack. It answers [`worlds-api`](../worlds-api/README.md) and draws nothing.

## Putting it into an assembly

Require `nexira.worlds`. It needs the packs module, for which packs there are and when a game ends, and `AppFiles` on the class path, for where their folders are. [`worlds-nx`](../worlds-nx/README.md) draws what it reads.

## What to know

- **It only reads.** Nothing of a world or of the server list is ever written.
- **The game keeps a copy of each file** (`level.dat_old`, `servers.dat_old`), and it is read where the file itself is damaged or missing.
- **A folder with neither is no world** and is left out.
- **The format is `artifacts/nbt`**, which refuses a file that unpacks past 16 MB or nests without end.
