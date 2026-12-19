# no-local-network

Names on the local network answered as this machine, so a desktop launcher asks the local network nothing.

## Using it

Put it on the runtime class path of an assembly, `runtimeOnly(project(":artifacts:no-local-network"))`, and nothing else. It is an `InetAddressResolverProvider` named in `META-INF/services`, which the JDK takes in place of its own resolver for the whole process.

- A name under `.local`, which is multicast DNS, and a single label are answered with the loopback address, in the families the lookup allows, without asking anyone.
- `localhost`, an address written out and every other name go to the system's resolver as before, and so does every reverse lookup.

## Why

On macOS a process that reaches for the local network brings up the system's question whether it may find devices there. Xodus asks the runtime for `pid@hostname` as it locks a database, the JDK resolves the machine's own name for that, and on a Mac that name is a `.local` one, so every start asked.

Desktop only. A phone resolves through its system, and the game runs as a process of its own that this does not touch.
