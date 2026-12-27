package dev.vincydoodle.zeptonite

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.vincydoodle.zeptonite.ZptGlobals.putError
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.jar.JarFile
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries

object ModDetection {
    @JvmStatic
    fun findZeptoniteMods(modsDir: Path): List<File> {
        if (!modsDir.isDirectory()) return emptyList()

        return modsDir.listDirectoryEntries("*.jar").mapNotNull { jarPath ->
            if (hasModMetadata(jarPath)) jarPath.toFile() else null
        }
    }

    @JvmStatic
    private fun hasModMetadata(jarPath: Path): Boolean {
        return try {
            JarFile(jarPath.toFile()).use { jar ->
                val entry = jar.getJarEntry("zeptonite.mod.json")
                entry != null && !entry.isDirectory
            }
        } catch (e: IOException) {
            zptout.putError("Failed to read JAR: $jarPath - ${e.message}")
            false
        }
    }

    @JvmStatic
    private fun JsonObject.getStringOrNull(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString

    @JvmStatic
    private fun JsonObject.getStringArray(key: String): List<String> =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray?.map { it.asString } ?: emptyList()

    @JvmStatic
    private fun JsonObject.getObjectOrEmpty(key: String): JsonObject =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject?: JsonObject()

    data class ModMetadata(
        val schemaVersion: Int,
        val name: String,
        val id: String,
        val entryPoint: String,
        val version: String,
        val authors: List<String> = emptyList(),
        val description: String = "",
        val dependencies: Map<String, String> = emptyMap(),
        val environment: String = "*",
        val license: String = "All Rights Reserved",
        val icon: String? = null,
        val entanglements: List<String> = emptyList(),
        val jarFile: File
    )

    @JvmStatic
    fun readModMetadata(jarFile: File) {
        val metadata: JsonObject
        JarFile(jarFile).use { jar ->
            val jarEntry = jar.getJarEntry("zeptonite.mod.json") ?: return
            val rawMetadata = jar.getInputStream(jarEntry).bufferedReader().use { it.readText() }
            metadata = JsonParser.parseString(rawMetadata).asJsonObject
        }

        val schemaVersion = metadata.get("schema_version")?.takeIf { it.isJsonPrimitive }?.asInt?: 1
        if (schemaVersion != 1) return

        val name = metadata.getStringOrNull("name")?: return zptout.putError("Invalid mod detected (${jarFile.name})!")
        val id = metadata.getStringOrNull("id")?: return zptout.putError("Invalid mod detected ($name)!")
        val entryPoint = metadata.getStringOrNull("entrypoint")?: return zptout.putError("Invalid mod detected ($name)!")
        val version = metadata.getStringOrNull("version")?: return zptout.putError("Invalid mod detected ($name)!")

        val mod = ModMetadata(
            schemaVersion = schemaVersion,
            name = name,
            id = id,
            entryPoint = entryPoint,
            version = version,
            authors = metadata.getStringArray("authors"),
            description = metadata.getStringOrNull("description") ?: "",
            dependencies = metadata.getObjectOrEmpty("dependencies").entrySet()
                .associate { [modId, ver] -> modId to ver.asString },
            environment = metadata.getStringOrNull("environment") ?: "*",
            license = metadata.getStringOrNull("license") ?: "All Rights Reserved",
            icon = metadata.getStringOrNull("icon"),
            entanglements = metadata.getStringArray("entanglements"),
            jarFile = jarFile
        )

        ZptGlobals.modMetadatas.add(mod)
    }


    @JvmStatic
    fun addFabricMetadata(metadata: ModMetadata) {
        val modFile = metadata.jarFile
        if (!modFile.exists()) return

        val tempJar = File(modFile.parentFile, "${modFile.name}.tmp")

        val shouldReplace = ZipFile(modFile).use<ZipFile, Boolean> { zip ->
            if (zip.getEntry("fabric.mod.json") != null) return@use false

            val root = JsonObject().apply {
                addProperty("schemaVersion", 1)
                addProperty("id", "zpt_" + metadata.id)
                addProperty("version", metadata.version)
                addProperty("name", metadata.name)
                addProperty("description", metadata.description)
                addProperty("environment", metadata.environment)
                addProperty("license", metadata.license)

                if (metadata.authors.isNotEmpty()) {
                    add("authors", JsonArray().apply {
                        metadata.authors.forEach { add(it) }
                    })
                }

                if (metadata.dependencies.isNotEmpty()) {
                    add("depends", JsonObject().apply {
                        metadata.dependencies.forEach { [depId, ver] ->
                            if (depId == "zeptonite") return@forEach
                            addProperty("zpt_$depId", ver)
                        }
                    })
                }

                metadata.icon?.takeIf { it.isNotBlank() }?.let { iconPath ->
                    addProperty("icon", iconPath.removePrefix("/"))
                }
            }

            val fabricJson = GsonBuilder()
                .setPrettyPrinting()
                .create()
                .toJson(root)
                .toByteArray(Charsets.UTF_8)

            val seenEntries = HashSet<String>()

            ZipOutputStream(tempJar.outputStream().buffered()).use { zout ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (!seenEntries.add(entry.name)) continue

                    zout.putNextEntry(ZipEntry(entry.name))
                    if (!entry.isDirectory) {
                        zip.getInputStream(entry).use { it.copyTo(zout) }
                    }
                    zout.closeEntry()
                }

                zout.putNextEntry(ZipEntry("fabric.mod.json"))
                zout.write(fabricJson)
                zout.closeEntry()
            }

            true
        }

        if (shouldReplace) {
            Files.move(
                tempJar.toPath(),
                modFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }
    }
}