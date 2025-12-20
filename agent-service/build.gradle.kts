plugins {
  kotlin("js")
  kotlin("plugin.serialization")
}

group = "org.fim.agent"
version = "0.1.0"

repositories {
  mavenCentral()
}

kotlin {
  js(IR) {
    binaries.executable()
    nodejs()
  }
  sourceSets {
    val main by getting {
      dependencies {
        implementation(kotlin("stdlib"))
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1")
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
        implementation(project(":wallet"))
      }
    }
    val test by getting {
      dependencies {
        implementation(kotlin("test"))
      }
    }
  }
}

// npm deps for express-based HTTP server
rootProject.plugins.withType<com.github.gradle.node.NodePlugin> {
  // ensure node plugin is available when running Kotlin/JS; Kotlin/JS already manages Node, but
  // this is harmless and keeps alignment with root node setup if present.
}

dependencies {
  // npm dependencies are declared via Gradle's npm() helper
  implementation(npm("express", "4.19.2"))
  implementation(npm("body-parser", "1.20.2"))
  implementation(npm("cors", "2.8.5"))
}
