import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("creatorcore.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_25
        freeCompilerArgs.set(listOf("-Xjdk-release=25"))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
}
