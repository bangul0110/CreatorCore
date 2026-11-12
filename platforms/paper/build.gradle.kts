plugins {
    id("creatorcore.minecraft-jvm")
    id("creatorcore.publish")
}

dependencies {
    api(project(":core"))
    compileOnly(libs.paper.api)
    testImplementation(libs.paper.api)
}
