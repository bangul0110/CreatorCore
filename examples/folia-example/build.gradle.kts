plugins {
    id("creatorcore.minecraft-jvm")
}

dependencies {
    implementation(project(":platforms:paper"))
    compileOnly(libs.folia.api)
}

tasks.processResources {
    val properties = mapOf("version" to project.version.toString(), "minecraft" to libs.versions.minecraft.get())
    inputs.properties(properties)
    filesMatching("plugin.yml") { expand(properties) }
}
