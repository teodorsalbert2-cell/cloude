plugins {
    java
}

group = "pl.customstructures"
version = "1.12.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

// Wersja Minecrafta, pod którą budujemy: ./gradlew build -Pmc=1.21.11 (domyślnie 1.21.4, działa też na nowszych)
val mc = (findProperty("mc") as String?) ?: "1.21.4"

dependencies {
    compileOnly("io.papermc.paper:paper-api:$mc-R0.1-SNAPSHOT")
}

tasks.jar {
    archiveFileName.set("CustomStructures-${project.version}-mc$mc.jar")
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
    val props = mapOf("version" to project.version, "apiVersion" to mc)
    inputs.properties(props)
    filesMatching("paper-plugin.yml") {
        expand(props)
    }
}

// Datapack w src/main/resources/custom_structures zostanie wbudowany w jar.
// Bez niego plugin wczyta datapack z plugins/CustomStructures/ (folder albo zip).
val checkDatapack by tasks.registering {
    val mcmeta = layout.projectDirectory.file("src/main/resources/custom_structures/pack.mcmeta")
    doLast {
        if (!mcmeta.asFile.exists()) {
            logger.warn("UWAGA: brak wbudowanego datapacka (${mcmeta.asFile}). Jar wczyta go z plugins/CustomStructures/.")
        }
    }
}
tasks.processResources { dependsOn(checkDatapack) }
