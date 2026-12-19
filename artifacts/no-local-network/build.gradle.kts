plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Names on the local network answered as this machine, so the launcher never asks the local network anything.
//
// The launcher has no business there, and on macOS a process that reaches for it, an mDNS lookup of a `.local` name
// among it, brings up the system's question whether it may find devices on local networks. Xodus asks the runtime for
// `pid@hostname` as it locks a database, the JDK resolves the machine's own name for that, and on a Mac the name is a
// `.local` one, so every start asked. A resolver on the class path answers such names with the loopback address and
// hands every other name to the system's own.
//
// The whole process takes it, so every desktop assembly carries it. Desktop only: an Android process resolves through
// the system, and the game, a process of its own, is not touched.
dependencies {
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(25)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
