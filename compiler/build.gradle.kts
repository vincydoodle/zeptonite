plugins {
    kotlin("jvm")
}

dependencies {
    implementation(project(":sdk"))
    implementation("org.ow2.asm:asm:9.11.1")
    implementation("org.ow2.asm:asm-commons:9.11.1")
    implementation("at.yawk.lz4:lz4-java:1.15.0")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.yaml:snakeyaml:2.3")
}