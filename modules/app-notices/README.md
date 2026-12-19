# app-notices

The answer to [`app-notices-api`](../app-notices-api/README.md) that reads what the assembly's build wrote: `META-INF/nexira/third-party.json` among the assembly's resources, which `ThirdPartyTask` writes from the assembly's own runtime class path (see the architecture page). It keeps the standard texts of the licenses it knows (Apache-2.0, MIT, BSD-2-Clause, BSD-3-Clause, EPL-2.0, LGPL-2.1, LGPL-3.0, GPL-2.0, zlib), and its build copies the repository's `LICENSE` in as the application's own.

Bring it in by putting it on the assembly's class path: the contract finds it as a service of `AppNotices`. It needs no other module.

Where the assembly's build wrote nothing, a run without the assembly's resources, it answers that nothing is shipped, and the application's own license is still there.
