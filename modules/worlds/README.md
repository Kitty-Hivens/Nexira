# worlds

Reads the worlds and the server list of an installed pack, and asks a server who plays on it. It answers [`worlds-api`](../worlds-api/README.md) and draws nothing.

## Putting it into an assembly

Require `nexira.worlds`. It needs the packs module, for which packs there are and when a game ends, and `AppFiles` on the class path, for where their folders are. [`worlds-nx`](../worlds-nx/README.md) draws what it reads.

## What to know

- **It only reads.** Nothing of a world or of the server list is ever written.
- **The game keeps a copy of each file** (`level.dat_old`, `servers.dat_old`), and it is read where the file itself is damaged or missing.
- **A folder with neither is no world** and is left out.
- **A server is asked only when somebody fires `Ask`**, by the protocol the game fills its own list with, with no account and through no service in between. One is left alone for 20 seconds after its answer, eight are asked at a time, and one still waiting is dropped where the next question does not name it.
- **A domain's own record is followed** (`_minecraft._tcp`), as the game does, for a name with the game's own port. That needs `jdk.naming.dns` in the runtime. Where it is missing, a phone say, the server is asked at the address as it was typed.
- **What a server answers is a stranger's**: it is read to 1 MB and for 6 seconds after its name is found, and a line it puts among the players is left out.
- **The format is `artifacts/nbt`**, which refuses a file that unpacks past 16 MB or nests without end.
