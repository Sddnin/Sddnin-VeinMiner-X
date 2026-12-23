plugins {
    java
}

group = "com.veinminer"
version = "1.1"

// Chọn bản Minecraft khi build:  gradle build -PmcVersion=26.4.1 -PjavaVersion=25
val mcVersion: String = (findProperty("mcVersion") as String?) ?: "26.3"
val javaVer: Int = ((findProperty("javaVersion") as String?) ?: "25").toInt()

// 26.4.1 -> "26.4", 1.21.11 -> "1.21"
val apiVersion: String = mcVersion.split(".").take(2).joinToString(".")

val paperApi: String =
    if (mcVersion.startsWith("1.")) "io.papermc.paper:paper-api:${mcVersion}-R0.1-SNAPSHOT"
    else "io.papermc.paper:paper-api:${mcVersion}.build.+"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") { name = "papermc" }
}

dependencies {
    compileOnly(paperApi)
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(javaVer))
}

tasks.jar {
    // VD: VeinMinerX-1.0-mc26.4.1.jar
    archiveFileName.set("VeinMinerX-${project.version}-mc${mcVersion}.jar")
}

tasks.processResources {
    inputs.property("version", project.version)
    inputs.property("apiVersion", apiVersion)
    inputs.property("mcVersion", mcVersion)
    filesMatching("plugin.yml") {
        expand(
            "version" to project.version,
            "apiVersion" to apiVersion,
            "mcVersion" to mcVersion
        )
    }
}
