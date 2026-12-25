package dev.vincydoodle.zeptonite

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.vincydoodle.zeptonite.ZptGlobals.putError
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import java.io.File
import java.io.IOException
import java.nio.file.Path
import java.util.jar.JarFile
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
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject ?: JsonObject()

    data class ModMetadata(
        val schemaVersion: Int,
        val name: String,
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

        val schemaVersion = metadata.get("schema_version")?.takeIf { it.isJsonPrimitive }?.asInt ?: 1
        if (schemaVersion != 1) return

        val name = metadata.getStringOrNull("name")
            ?: return zptout.putError("Invalid mod detected (${jarFile.name})!")
        val entryPoint = metadata.getStringOrNull("entrypoint")
            ?: return zptout.putError("Invalid mod detected ($name)!")
        val version = metadata.getStringOrNull("version")
            ?: return zptout.putError("Invalid mod detected ($name)!")

        val mod = ModMetadata(
            schemaVersion = schemaVersion,
            name = name,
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
    fun addFabricMetadata(modFile: File) {
        java.util.zip.ZipFile(modFile).use { zip ->
            if (zip.getEntry("fabric.mod.json") != null) return
        }

        val tempJar = File(modFile.parentFile, "${modFile.name}.tmp")
        val fabricJson = """
        {
          "schemaVersion": 1,
          "id": "${"zpt_" + modFile.nameWithoutExtension
            .lowercase()
            .replace(Regex("[^a-z0-9_-]"), "_")
        }",
          "version": "1.0.0",
          "name": "Zeptonite Mod",
          "description": "Loaded via Zeptonite",
          "custom": {
            "modmenu": {
              "badges": ["library"]
            }
          }
        }
    """.trimIndent().toByteArray(Charsets.UTF_8)

        java.util.zip.ZipInputStream(modFile.inputStream().buffered()).use { zin ->
            java.util.zip.ZipOutputStream(tempJar.outputStream().buffered()).use { zout ->
                var entry = zin.nextEntry
                while (entry != null) {
                    zout.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    zin.copyTo(zout)
                    zout.closeEntry()
                    entry = zin.nextEntry
                }
                zout.putNextEntry(java.util.zip.ZipEntry("fabric.mod.json"))
                zout.write(fabricJson)
                zout.closeEntry()
            }
        }

        tempJar.copyTo(modFile, overwrite = true)
        tempJar.delete()
    }
}