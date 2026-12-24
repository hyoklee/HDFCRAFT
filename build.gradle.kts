// HDFCRAFT world generator plugin for the Glowstone server
// (https://github.com/GlowstoneMC/Glowstone).

plugins {
    java
}

group = "hdfcraft"
version = "0.0.1"

// The Glowstone API (Glowkit) of the latest Glowstone release, 2021.8.0 for
// Minecraft 1.12.2. The dev branch (Minecraft 1.19) cannot load plugins yet:
// its GlowUnsafeValues.processClass() is a stub that empties every class.
val glowkitVersion = "1.12.2-R6.0-SNAPSHOT"
val netcdfJar = file("netcdfAll-5.11.1.jar")

repositories {
    maven("https://repo.glowstone.net/repository/maven-public/")
    maven("https://repo.glowstone.net/repository/snapshots/")
    mavenCentral()
}

// The Glowstone API is a snapshot that no longer changes. Do not ask its
// repository for a newer one on every build; the repository is often slow.
configurations.all {
    resolutionStrategy.cacheChangingModulesFor(365, "days")
}

dependencies {
    // Only the Bukkit classes are needed; some of the transitive dependencies
    // of this old snapshot are no longer published.
    compileOnly("net.glowstone:glowkit:$glowkitVersion") { isTransitive = false }
    implementation(files(netcdfJar))

    testImplementation("net.glowstone:glowkit:$glowkitVersion") { isTransitive = false }
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-Xlint:-options")
}

// Glowstone 2021.8.0 runs on Java 8 and later.
tasks.compileJava {
    options.release.set(8)
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    archiveBaseName.set("hdfcraft")
    // Bundle netCDF-Java so that the plugin is a single jar.
    from(zipTree(netcdfJar)) {
        exclude("META-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA",
                "module-info.class", "META-INF/versions/**")
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.test {
    useJUnitPlatform()
}
