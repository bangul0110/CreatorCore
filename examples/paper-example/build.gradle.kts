import org.gradle.api.file.ArchiveOperations
import javax.inject.Inject

plugins {
    id("creatorcore.minecraft-jvm")
}

dependencies {
    implementation(project(":platforms:paper"))
    compileOnly(libs.paper.api)
}

val bundledRuntime = configurations.runtimeClasspath.get()
bundledRuntime.exclude(group = "net.kyori")
val archives = objects.newInstance<ExampleArchives>().operations

tasks.jar {
    val archiveOperations = archives
    dependsOn(bundledRuntime)
    manifest.attributes("Multi-Release" to "true")
    from(bundledRuntime.elements.map { files -> files.map { archiveOperations.zipTree(it.asFile) } }) {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        exclude("META-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
        exclude("module-info.class", "META-INF/versions/**/module-info.class")
    }
}

tasks.processResources {
    val properties = mapOf("version" to project.version.toString(), "minecraft" to libs.versions.minecraft.get())
    inputs.properties(properties)
    filesMatching("plugin.yml") { expand(properties) }
}

abstract class ExampleArchives {
    @get:Inject
    abstract val operations: ArchiveOperations
}
