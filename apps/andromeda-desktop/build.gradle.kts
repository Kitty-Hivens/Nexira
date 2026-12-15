plugins {
    alias(libs.plugins.kotlin.jvm)
    id("nexira.assembly")
}

// Andromeda as it is put together for a desktop. Its interface and what brings it up are still one project, :apps:legacy-app, which
// names its modules itself, so the list is one line. It grows as that project empties, and the packages people download
// are built there until it has.
assembly {
    application = "dev.hivens.ui.MainKt"
    budgets {
        register("home") {
            frames = 1.0
            processor = 10.0
            memory = 400
        }
    }
}

dependencies {
    runtimeOnly(project(":apps:legacy-app"))
}
