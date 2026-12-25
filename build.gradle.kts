@file:Suppress("AvoidApplyPluginMethod", "UNCHECKED_CAST")

import java.net.URI

group = "com.github.m9w"

plugins {
    kotlin("jvm") version "2.4.10"
    kotlin("plugin.serialization") version "2.4.10"
    id("org.gradle.application")
    id("io.ktor.plugin") version "3.2.1"
    `maven-publish`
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

val repo = "m9w:darkorbit-protocol"
val repoCacheVersion = "1.1.120" 
val protocolVersion: String = URI("https://img.shields.io/github/v/release/${repo.replace(':', '/')}").runCatching {
    toURL().readText().substringAfter("<title>").substringBefore("</title>").substring(10).also { v ->
        File("build.gradle.kts").runCatching { readLines().joinToString("\r\n", postfix = "\r\n") { if (it.startsWith("val repoCacheVersion")) """val repoCacheVersion = "$v" """ else it }.let(::writeText) }
    }
}.getOrElse {
    it.printStackTrace()
    repoCacheVersion
}

dependencies {
    api("com.github.$repo:$protocolVersion") {
        isTransitive = true
    }

    testImplementation(kotlin("test"))
    implementation("com.google.code.gson:gson:2.14.0")
    implementation("org.jetbrains.kotlin:kotlin-reflect:$kotlinVersion")
    runtimeOnly("org.jetbrains.kotlinx:kotlinx-serialization-core:1.11.0")
    implementation("io.netty:netty-buffer:4.2.22.Final")
    implementation("org.lz4:lz4-java:1.8.0")
    implementation("io.ktor:ktor-server-core-jvm:$ktorVersion")
    implementation("io.ktor:ktor-server-netty-jvm:$ktorVersion")
    implementation("io.ktor:ktor-serialization-gson:$ktorVersion")
    implementation("io.ktor:ktor-server-websockets:$ktorVersion")
    implementation("io.ktor:ktor-server-content-negotiation-jvm:$ktorVersion")
    implementation("org.jetbrains.kotlin:kotlin-scripting-jvm:$kotlinVersion")
    implementation("org.jetbrains.kotlin:kotlin-scripting-jvm-host:$kotlinVersion")
    implementation("org.jetbrains.kotlin:kotlin-scripting-common:$kotlinVersion")
    implementation("tools.jackson.dataformat:jackson-dataformat-yaml:3.2.2")
    implementation("org.jetbrains.kotlin:kotlin-scripting-ide-services:$kotlinVersion")
    runtimeOnly("tools.jackson.module:jackson-module-kotlin:3.2.1")

    implementation("com.formdev:flatlaf:3.4")
    implementation("com.formdev:flatlaf-extras:3.4")
}

tasks.test {
    useJUnitPlatform()
}

tasks.run {
    jvmArgs("-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005")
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

publishing {
    publications {
        create<MavenPublication>("mavenKotlin") {
            from(components["java"])
        }
    }
}
