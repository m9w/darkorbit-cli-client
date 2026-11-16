@file:Suppress("AvoidApplyPluginMethod", "UNCHECKED_CAST")

import groovy.json.JsonSlurper
import java.net.URI

group = "com.github.m9w"

plugins {
    kotlin("jvm") version "2.4.10"
    kotlin("plugin.serialization") version "2.4.10"
    id("org.gradle.application")
    id("io.ktor.plugin") version "3.2.1"
}

version = "1.0.0-Beta"

val ktorVersion = "3.2.0"
val kotlinVersion = "2.4.10"

application {
    applicationName = "darkorbit-cli-client"
    mainClass.set("com.github.m9w.MainKt")
}

System.setProperty("owner", System.getProperty("owner", group.toString().split(".").last()) + "/" + application.applicationName)
apply("sign.gradle.kts")

repositories {
    mavenCentral()
    maven { url = uri("https://jitpack.io") }
}

val repo = "https://api.github.com/repos/m9w/darkorbit-protocol/releases/latest"
val repoCacheVersion = "1.1.109"
val protocolVersion: String = try {
    var version = (JsonSlurper().parse(URI(repo).toURL()) as Map<String, String>)["tag_name"] ?: throw IllegalStateException("No tag_name exists")
    File("build.gradle.kts").run {
        readLines().joinToString("\r\n", postfix = "\r\n") { if (it.startsWith("val repoCacheVersion")) "val repoCacheVersion = \"$version\"" else it }
            .let(::writeText)
    }
    version
} catch (e: Exception) {
    e.printStackTrace()
    repoCacheVersion
}

dependencies {
    api("com.github.m9w:darkorbit-protocol:$protocolVersion")

    testImplementation(kotlin("test"))
    implementation("com.google.code.gson:gson:2.14.0")
    implementation("org.jetbrains.kotlin:kotlin-reflect:$kotlinVersion")
    runtimeOnly("org.jetbrains.kotlinx:kotlinx-serialization-core:1.11.0")
    implementation("io.netty:netty-buffer:4.2.20.Final")
    implementation("io.ktor:ktor-server-core-jvm:$ktorVersion")
    implementation("io.ktor:ktor-server-netty-jvm:$ktorVersion")
    implementation("io.ktor:ktor-serialization-gson:$ktorVersion")
    implementation("io.ktor:ktor-server-websockets:$ktorVersion")
    implementation("io.ktor:ktor-server-content-negotiation-jvm:$ktorVersion")
    implementation("org.jetbrains.kotlin:kotlin-scripting-jvm:$kotlinVersion")
    implementation("org.jetbrains.kotlin:kotlin-scripting-jvm-host:$kotlinVersion")
    implementation("org.jetbrains.kotlin:kotlin-scripting-common:$kotlinVersion")
    implementation("tools.jackson.dataformat:jackson-dataformat-yaml:3.2.1")
    implementation("org.jetbrains.kotlin:kotlin-scripting-ide-services:$kotlinVersion")
    runtimeOnly("tools.jackson.module:jackson-module-kotlin:3.2.1")
}

tasks.test {
    useJUnitPlatform()
}

kotlin {
    jvmToolchain(24)
}

tasks.processResources {
    from("${project.rootDir}/src/main/kotlin-scripting") {
        into("plugins")
    }
}

tasks.build {
    dependsOn("signPlugins")
}

tasks.jar {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    val cfg by configurations.creating {
        isCanBeResolved = true
        isCanBeConsumed = false
        extendsFrom(configurations["api"])
    }

    from(cfg.map { if (it.isDirectory) it else zipTree(it) })

    manifest {
        attributes["Main-Class"] = application.mainClass
    }
}
