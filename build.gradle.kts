plugins {
    kotlin("jvm") version "2.5.0" apply false
    id("java")
}

subprojects {
    repositories {
        mavenCentral()
        maven("https://minecraft.net")
    }
}
