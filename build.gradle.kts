import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

plugins {
    java
    kotlin("jvm") version "2.4.0"
    kotlin("plugin.serialization") version "2.4.0"
    // Only needed for panels drawn with Compose (see ExampleComposeFisher).
    kotlin("plugin.compose") version "2.4.0"
}

group = "com.example"
version = "1.0.0"

repositories {
    // com.projectx is excluded from the public repositories so it can only ever come from the
    // release repository below - the same guarantee the exclusiveContent block used to give.
    mavenCentral { content { excludeGroup("com.projectx") } }
    // Compose's androidx runtime libraries are published here.
    google { content { excludeGroup("com.projectx") } }
    // The script API is published as GitHub release assets, not to Maven Central. The ivy
    // descriptor is what lets the IDE find the -sources jar next to the jar: with artifact-only
    // metadata Gradle has nothing to read and never looks for sources. Releases published before
    // the descriptors existed have none, so artifact() keeps those resolving exactly as before.
    ivy {
        name = "Project X script API"
        url = uri("https://github.com/iEasyScript/script-api/releases/download")
        patternLayout {
            ivy("v[revision]/ivy-[module]-[revision].xml")
            artifact("v[revision]/[artifact]-[revision](-[classifier]).[ext]")
        }
        metadataSources {
            ivyDescriptor()
            artifact()
        }
        content { includeGroup("com.projectx") }
    }
}

kotlin {
    jvmToolchain(25)
}

// "latest" (the default) builds against the newest script API release; set a number such as 1.57.0 in
// gradle.properties to pin one. The last version found is remembered, so an offline build still works.
val projectxApi: String = run {
    val wanted = providers.gradleProperty("projectxApiVersion").getOrElse("latest")
    if (wanted != "latest") return@run wanted
    val remembered = layout.projectDirectory.file(".gradle/projectx-api-version").asFile
    val latest = if (gradle.startParameter.isOffline) null else newestScriptApi()
    latest?.also { remembered.parentFile.mkdirs(); remembered.writeText(it) }
        ?: remembered.takeIf { it.isFile }?.readText()?.trim()
        ?: error("Could not reach GitHub to find the newest script API. Set projectxApiVersion to a version in gradle.properties.")
}
logger.lifecycle("Building against Project X script API $projectxApi")

fun newestScriptApi(): String? = try {
    val connection = URI("https://github.com/iEasyScript/script-api/releases/latest").toURL().openConnection() as HttpURLConnection
    connection.instanceFollowRedirects = false
    connection.requestMethod = "HEAD"
    connection.connectTimeout = 5_000
    connection.readTimeout = 5_000
    connection.getHeaderField("Location")?.substringAfterLast("/tag/v", "")?.takeIf { it.isNotEmpty() }
} catch (e: IOException) {
    null
}

dependencies {
    // compileOnly: the engine already has these classes loaded, so they must not be bundled.
    compileOnly("com.projectx:projectx-engine-api:$projectxApi")
    compileOnly("com.projectx:projectx-core:$projectxApi")
    // The engine ships Compose, so like the API it is compileOnly. Keep the version in step with the API's release notes.
    compileOnly("org.jetbrains.compose.desktop:desktop:1.12.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")

    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

// Your own builds go in scripts/dev, apart from the store's installs; the engine lists them under Scripts > Local.
tasks.register<Copy>("installScripts") {
    dependsOn("jar")
    from(layout.buildDirectory.dir("libs")) { include("*.jar") }
    into(providers.systemProperty("user.home").map { "$it/.projectx/scripts/dev" })
}
