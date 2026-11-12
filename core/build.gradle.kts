plugins {
    id("creatorcore.jvm")
    id("creatorcore.publish")
}

dependencies {
    api(libs.adventure.minimessage)
    api(libs.org.json)
    implementation(libs.socketio.legacy)
}
