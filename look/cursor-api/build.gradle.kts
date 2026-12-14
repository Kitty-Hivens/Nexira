plugins {
    id("nexira.look")
}

// The cursor axis of the look: the pointer over what a widget draws, asked by what it does there,
// pressed, refused, dragged, read or pulled by an edge, answered by a provider. A provider may leave a
// role alone, and the widget then leaves the pointer alone. When no provider is chosen for the axis the
// pointers are Compose's own and the platform's resize arrows. It knows no provider and no design
// system, only the manager's API it registers through.
// Its version is nexira.lookCursorApi in gradle.properties.
look {
    api()
}

kotlin.sourceSets.named("jvmSharedMain") {
    dependencies {
        api(project(":look:manager-api"))
        api(libs.compose.ui)
        implementation(libs.compose.runtime)
    }
}

// The desktop's arrows for pulling an edge, named by meaning so that the person's own cursor theme draws them. The
// shapes are the host's cursor contract and the pointer is Compose's, and the artifact that puts the two together is
// what this names. The phone answers the same axis with the pointer types Android has.
kotlin.sourceSets.named("jvmMain") {
    dependencies {
        implementation(project(":host:cursor-compose"))
    }
}
