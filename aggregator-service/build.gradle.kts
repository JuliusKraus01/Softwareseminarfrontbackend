plugins {
  kotlin("js")
  kotlin("plugin.serialization")
}

group = "org.fim.aggregator"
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

dependencies {
  implementation(npm("express", "4.19.2"))
  implementation(npm("body-parser", "1.20.2"))
  implementation(npm("cors", "2.8.5"))
}
