plugins {
    kotlin("multiplatform") version "1.9.24"
    `maven-publish`
}

group = "com.github.Cortlandd"
version = file("../version.txt").readText().trim()
repositories { mavenCentral() }

kotlin {
    jvm()
    js(IR) { nodejs() }
    sourceSets {
        val engine = "../Engine/src/main/java"
        commonMain {
            kotlin.srcDir(engine)
            kotlin.exclude("**/GameJson.kt")
            dependencies { implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1") }
        }
        jvmMain {
            kotlin.srcDir(engine)
            kotlin.include("**/GameJson.kt")
            dependencies { implementation("com.google.code.gson:gson:2.11.0") }
        }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}

// Use the Node installation shared by developers and CI.
rootProject.plugins.withType<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsRootPlugin> {
    rootProject.the<org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsRootExtension>().download = false
}
