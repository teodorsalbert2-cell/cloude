plugins {
    java
}

group = "pl.customstructures"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("paper-plugin.yml") {
        expand(props)
    }
}

// Datapack musi być w src/main/resources/custom_structures – bez niego jar nie ma sensu.
val checkDatapack by tasks.registering {
    val mcmeta = layout.projectDirectory.file("src/main/resources/custom_structures/pack.mcmeta")
    doLast {
        if (!mcmeta.asFile.exists()) {
            throw GradleException("Brak datapacka: ${mcmeta.asFile} (rozpakuj world/datapacks/custom_structures z mc_world_custom_structures.zip)")
        }
    }
}
tasks.processResources { dependsOn(checkDatapack) }
