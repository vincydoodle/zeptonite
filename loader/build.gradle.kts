@file:Suppress("UNCHECKED_CAST")
import groovy.json.JsonSlurper
import java.net.URI

plugins {
    id("com.gradleup.shadow") version "9.6.1"
    kotlin("jvm")
}

val mcDir = file("../minecraftdata/")
val mcVersion = "26.4"

dependencies {
    implementation("org.ow2.asm:asm:9.11.1")
    implementation("org.ow2.asm:asm-commons:9.11.1")
    implementation("io.github.classgraph:classgraph:4.8.201")
    compileOnly(fileTree("$mcDir/libraries") { include("**/*.jar") })
    compileOnly(files("$mcDir/versions/$mcVersion/$mcVersion.jar"))
}

kotlin {
    jvmToolchain(25)
}

tasks.shadowJar {
    archiveBaseName.set("zeptonite")
    archiveClassifier.set("")
    relocate("org.objectweb.asm", "dev.vincydoodle.zeptonite.shadow.asm")
    manifest {
        attributes(
            "Main-Class" to "dev.vincydoodle.zeptonite.Zeptonite",
            "Can-Redefine-Classes" to "true",
            "Can-Retransform-Classes" to "true"
        )
    }
}

tasks.register("downloadMinecraft") {
    group = "zeptonite"
    description = "Downloads and caches the Minecraft client jar, libraries, and assets"

    doLast {
        val slurper = JsonSlurper()
        fun fetchJson(url: String): Map<*, *> = slurper.parse(URI(url).toURL()) as Map<*, *>
        fun downloadIfMissing(url: String, dest: File, quiet: Boolean = false) {
            if (dest.exists()) return
            dest.parentFile.mkdirs()
            if (!quiet) println("[Zeptonite(BUILD)]: Downloading ${dest.name}...")
            URI(url).toURL().openStream().use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        }

        val manifestUrl = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
        val manifest = fetchJson(manifestUrl)
        val versions = manifest["versions"] as List<Map<*, *>>
        val targetEntry = versions.firstOrNull { it["id"] == mcVersion }
            ?: error("Minecraft version '$mcVersion' not found in Mojang manifest!")

        val versionJson = fetchJson(targetEntry["url"] as String)

        val downloads = versionJson["downloads"] as Map<*, *>
        val clientInfo = downloads["client"] as Map<*, *>
        downloadIfMissing(
            clientInfo["url"] as String,
            file("$mcDir/versions/$mcVersion/$mcVersion.jar")
        )

        val libraries = versionJson["libraries"] as List<Map<*, *>>
        for (lib in libraries) {
            val rules = lib["rules"] as? List<Map<*, *>>
            if (rules != null) {
                var allowed = false
                for (rule in rules) {
                    val os = rule["os"] as? Map<*, *>
                    if (os == null || os["name"] == "linux") {
                        allowed = (rule["action"] == "allow")
                    }
                }
                if (!allowed) continue
            }
            val libDownloads = lib["downloads"] as? Map<*, *>?: continue
            val artifact = libDownloads["artifact"] as? Map<*, *>?: continue
            val path = artifact["path"] as String
            downloadIfMissing(artifact["url"] as String, file("$mcDir/libraries/$path"))
        }

        val assetIndex = versionJson["assetIndex"] as Map<*, *>
        val assetId = assetIndex["id"] as String
        val indexFile = file("$mcDir/assets/indexes/$assetId.json")
        downloadIfMissing(assetIndex["url"] as String, indexFile)
        file("$mcDir/versions/$mcVersion/asset_index.txt").writeText(assetId)

        println("[Zeptonite(BUILD)]: Verifying/downloading asset objects...")
        val indexData = slurper.parse(indexFile) as Map<*, *>
        val objects = indexData["objects"] as Map<String, Map<*, *>>
        var downloadedCount = 0
        for ((_, info) in objects) {
            val hash = info["hash"] as String
            val prefix = hash.substring(0, 2)
            val objFile = file("$mcDir/assets/objects/$prefix/$hash")
            if (!objFile.exists()) {
                downloadIfMissing(
                    "https://resources.download.minecraft.net/$prefix/$hash",
                    objFile,
                    quiet = true
                )
                downloadedCount++
                if (downloadedCount % 250 == 0) {
                    println("[Zeptonite(BUILD)]: Downloaded $downloadedCount asset files...")
                }
            }
        }

        println("[Zeptonite(BUILD)]: Minecraft $mcVersion ready! (assetIndex = $assetId, new assets = $downloadedCount)")
    }
}

tasks.register<Delete>("clearMods") {
    group = "zeptonite"
    description = "Clears all files from the Minecraft mods directory"
    delete(fileTree("$mcDir/mods"))
}

tasks.register<JavaExec>("runClient") {
    description = "Runs the Minecraft client through Zeptonite"
    group = "zeptonite"
    val shadowTask = tasks.shadowJar
    dependsOn(shadowTask, "downloadMinecraft")
    dependsOn(shadowTask, "downloadMinecraft", "clearMods")

    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(25))
    })

    workingDir = mcDir.apply { mkdirs() }

    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf("-Xmx2G", "-Dzeptonite.color=true")
    })

    classpath = files(
        shadowTask.get().archiveFile,
        file("$mcDir/versions/$mcVersion/$mcVersion.jar"),
        fileTree("$mcDir/libraries") { include("**/*.jar") }
    )

    mainClass.set("dev.vincydoodle.zeptonite.Zeptonite")
    args(
        "--version", mcVersion,
        "--accessToken", "0",
        "--assetsDir", "$mcDir/assets",
        "--username", "zeptodev"
    )
    argumentProviders.add(CommandLineArgumentProvider {
        val savedIndex = file("$mcDir/versions/$mcVersion/asset_index.txt").readText().trim()
        listOf("--assetIndex", savedIndex)
    })
}
