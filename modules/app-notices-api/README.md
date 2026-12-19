# app-notices-api

What the application ships from others and the licenses it is under, as a contract: the libraries of the assembly's class path, the fonts, icons and native libraries its modules carry, the texts of their licenses, and the application's own license. Answered by [`app-notices`](../app-notices/README.md).

```kotlin
val notices = AppNotices.found ?: return          // null: the assembly brought no provider
notices.shipped.libraries.forEach { library ->
    val name = notices.licenseName(library.license)  // "Apache License 2.0 / GNU LGPL 2.1 or later"
    val family = notices.family(library.license)     // what kind of terms, for words of your own
    val text = notices.text(library)                 // suspend: its own file, or the standard text
}
val gpl = notices.ownLicense()
```

| Name                     | What it is                                                                         |
|--------------------------|------------------------------------------------------------------------------------|
| `AppNoticesApi.ID`       | `nexira.app.notices`, what a manifest names it by.                                 |
| `AppNoticesApi.VERSION`  | The contract's version. A minor step only adds.                                    |
| `AppNotices.found`       | The provider on the class path, or null where the assembly brings none.            |
| `Shipped`                | The libraries, one a project, and the components the modules carry.                |
| `Library`, `Component`   | A name, an SPDX license expression, an address, and what ships of it.              |
| `LicenseFamily`          | The kind of terms a license sets, with `copyleft` for those that share alike.      |

The contract holds no words: what a family allows and asks is said by whoever shows it, in its own words.
