plugins {
    id("creatorcore.minecraft-jvm")
}

dependencies {
    implementation(project(":platforms:velocity"))
    compileOnly(libs.velocity.api)
    annotationProcessor(libs.velocity.api)
}
