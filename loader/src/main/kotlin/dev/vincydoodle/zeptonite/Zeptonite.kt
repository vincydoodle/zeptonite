package dev.vincydoodle.zeptonite

import dev.vincydoodle.zeptonite.ModDetection.findZeptoniteMods
import dev.vincydoodle.zeptonite.ModDetection.readModMetadata
import dev.vincydoodle.zeptonite.ZptGlobals.entanglementEngine
import dev.vincydoodle.zeptonite.ZptGlobals.modClassLoader
import dev.vincydoodle.zeptonite.ZptGlobals.modFiles
import dev.vincydoodle.zeptonite.ZptGlobals.modMetadatas
import dev.vincydoodle.zeptonite.ZptGlobals.withFabric
import dev.vincydoodle.zeptonite.ZptGlobals.put
import dev.vincydoodle.zeptonite.ZptGlobals.putDebug
import dev.vincydoodle.zeptonite.ZptGlobals.putWarn
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import dev.vincydoodle.zeptonite.injections.fabricKnotInjection
import dev.vincydoodle.zeptonite.injections.titleScreenInjection
import dev.vincydoodle.zeptonite.api.scanBlockProperties
import java.io.File
import java.net.URL
import java.net.URLClassLoader
import java.nio.file.Path
import java.nio.file.Paths

object Zeptonite {
    @JvmStatic
    fun main(args: Array<String>) {
        zptout.put("Scanning classes")
        val urls: Array<URL> = System.getProperty("java.class.path")
            .split(File.pathSeparator)
            .filter { it.isNotBlank() }
            .map { File(it).toURI().toURL() }
            .toTypedArray()

        zptout.put("Initializing EntanglementEngine")
        entanglementEngine = EntanglementEngine(urls, ClassLoader.getPlatformClassLoader())
        Thread.currentThread().contextClassLoader = entanglementEngine

        zptout.put("Scanning for mod files")
        val modsDir: Path = run {
            val argGameDir = args.indexOf("--gameDir")
                .takeIf { it != -1 && it + 1 < args.size }
                ?.let { args[it + 1] }

            val baseDir = argGameDir?: System.getProperty("gameDir")

            if (baseDir.isNullOrEmpty()) {
                Paths.get("mods").toAbsolutePath()
            } else {
                Paths.get(baseDir, "mods").toAbsolutePath()
            }
        }
        findZeptoniteMods(modsDir).forEach {
            modFiles.add(it)
        }
        if (modFiles.isEmpty()) {
            zptout.putWarn("No mods detected")
        } else {
            modFiles.forEach {
                readModMetadata(it)
            }
            if (modMetadatas.isEmpty()) {
                zptout.putWarn("No valid mods detected")
            }
        }

        // Register mods and manipulators
        zptout.put("Registering ${modFiles.size} mod" + if (modFiles.size > 1) "s" else "")
        modClassLoader = URLClassLoader(
            modMetadatas.map { it.jarFile.toURI().toURL() }.toTypedArray(),
            entanglementEngine
        )
        scanBlockProperties(
            modFiles + System.getProperty("java.class.path")
            .split(File.pathSeparator)
            .filter { it.isNotBlank() && !it.contains("minecraftdata") }
            .map { File(it) }
        )

        Manipulators.register(titleScreenInjection)

        modMetadatas.forEach { data ->
            val modClass = Class.forName(data.entryPoint, true, modClassLoader)

            modClass.fields.find { field -> field.name == "INSTANCE" }?.get(null)
                ?: modClass.getDeclaredConstructor().newInstance()
        }

        // Check for fabric
        withFabric = entanglementEngine.findResource("net/fabricmc/loader/impl/launch/knot/KnotClient.class") != null
        System.setProperty("zeptonite.modloader", withFabric.toString())

        val mainClassPath: String = if (withFabric) {
            zptout.put("Fabric present, entangling with KnotClient")
            Manipulators.register(fabricKnotInjection)
            "net.fabricmc.loader.impl.launch.knot.KnotClient"
        } else  {
            zptout.put("Entangling with Minecraft")
            "net.minecraft.client.main.Main"
        }

        // Acually boot minecraft
        val mainClass: Class<*> = entanglementEngine.loadClass(mainClassPath)
        val mainMethod = mainClass.getMethod("main", Array<String>::class.java)
        zptout.put("Initialized Zeptonite")
        zptout.put("Booting Minecraft")
        try {
            mainMethod.invoke(null, args)
        } catch (e: java.lang.reflect.InvocationTargetException) {
            e.targetException.printStackTrace(zptout)
            throw e
        }
    }
}