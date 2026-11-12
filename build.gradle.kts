plugins {
    base
}

tasks.named("build") {
    dependsOn(":core:build", ":platforms:build", ":examples:build")
}
