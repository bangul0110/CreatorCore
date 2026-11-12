plugins {
    alias(libs.plugins.loom)
    id("creatorcore.minecraft-jvm")
}

loom {
    serverOnlyMinecraftJar()
}

dependencies {
    minecraft(libs.minecraft)
    implementation(libs.fabric.loader)
    implementation(libs.fabric.api)
    implementation(project(":platforms:fabric"))
}

tasks.processResources {
    val properties = mapOf(
        "version" to project.version.toString(),
        "minecraft" to libs.versions.minecraft.get(),
        "loader" to libs.versions.fabric.loader.get(),
    )
    inputs.properties(properties)
    filesMatching("fabric.mod.json") { expand(properties) }
}
