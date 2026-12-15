plugins {
    java
}

// The bootstrapper, the same for every assembly. No dependency, and none may be added: what it would bring stands beside
// the modules' own copy of it. See Boot.
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}
