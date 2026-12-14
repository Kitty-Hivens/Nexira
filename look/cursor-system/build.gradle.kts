plugins {
    id("nexira.look")
}

// The system's own pointers as a provider of the cursor axis: a role becomes a meaning of the host's cursor
// contract, and the desktop draws it from the theme the person chose. On Android the pointer types, which
// are the same meanings under another name. It brings no picture of its own and knows no theme. It has no
// settings and no keys. Compiled into the application, and brought in by the look manager when the person's choice
// names system for cursor, or a provider that stands on it.
kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":kernel:module-api"))
        api(project(":kernel:module-model"))
        implementation(project(":look:cursor-api"))
        implementation(libs.compose.runtime)
        implementation(libs.compose.ui)
    }
}

kotlin.sourceSets.named("jvmMain") {
    dependencies {
        // The pointer that names a shape of the host's cursor contract, which is what the desktop's roles answer with.
        implementation(project(":host:cursor-compose"))
    }
}
