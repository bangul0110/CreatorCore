plugins {
    alias(libs.plugins.loom)
    id("creatorcore.minecraft-jvm")
    id("creatorcore.publish")
}

loom {
    serverOnlyMinecraftJar()
}

dependencies {
    minecraft(libs.minecraft)
    implementation(libs.fabric.loader)
    implementation(libs.fabric.api)
    api(project(":core"))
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
