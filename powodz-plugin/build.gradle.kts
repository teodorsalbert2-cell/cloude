plugins {
    java
}

group = "pl.powodz"
version = "2.0.0"

repositories {
    // Maven Central bywa przeciążony (429) – najpierw lustro Google z tymi samymi plikami.
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

// Wersja Minecrafta, pod którą budujemy: ./gradlew build -Pmc=1.21.11 (domyślnie 1.21.4, działa też na nowszych)
val mc = (findProperty("mc") as String?) ?: "1.21.4"

dependencies {
    compileOnly("io.papermc.paper:paper-api:$mc-R0.1-SNAPSHOT")
}

tasks.jar {
    archiveFileName.set("Powodz-${project.version}-mc$mc.jar")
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
    filesMatching("plugin.yml") {
        expand(props)
    }
}
