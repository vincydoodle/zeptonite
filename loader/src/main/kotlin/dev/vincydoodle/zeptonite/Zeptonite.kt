package dev.vincydoodle.zeptonite

import dev.vincydoodle.zeptonite.ZptGlobals.withFabric
import dev.vincydoodle.zeptonite.ZptGlobals.put
import dev.vincydoodle.zeptonite.ZptGlobals.zptout
import dev.vincydoodle.zeptonite.injections.fabricKnotInjection
import dev.vincydoodle.zeptonite.injections.titleScreenInjection
import dev.vincydoodle.zeptonite.manipulators.BlockManipulator
import dev.vincydoodle.zeptonite.manipulators.ResourceManipulator
import java.io.File
import java.net.URL

object Zeptonite {

    @JvmStatic
    fun main(args: Array<String>) {
        zptout.put("Scanning classes")
        val urls: Array<URL> = System.getProperty("java.class.path")
            .split(File.pathSeparator)
            .filter { it.isNotBlank() }
            .map { File(it).toURI().toURL() }
            .toTypedArray()

        zptout.put("Initializing Entanglement engine")
        val entanglement: Entanglement = Entanglement(urls, ClassLoader.getPlatformClassLoader())
        Thread.currentThread().contextClassLoader = entanglement

        // Register mods and manipulators
        zptout.put("Registering mods")
        Manipulators.register(
            ResourceManipulator("zeptonite", "Testy Testy"),
            titleScreenInjection
        )

        // Check for fabric
        withFabric = entanglement.findResource("net/fabricmc/loader/impl/launch/knot/KnotClient.class") != null
        System.setProperty("zeptonite.modloader", withFabric.toString())

        val mainClassPath: String = if (withFabric) {
            zptout.put("Fabric present, entangling with KnotClient")
            Manipulators.register(fabricKnotInjection)
            "net.fabricmc.loader.impl.launch.knot.KnotClient"
        } else  {
            zptout.put("Entangling with Minecraft")
            "net.minecraft.client.main.Main"
        }

        // Test block
        Manipulators.register(BlockManipulator("zeptonite", "cool_block", "dev.vincydoodle.zeptonite.manipulators.CoolBlockProperties"))

        // Acually boot minecraft
        val mainClass: Class<*> = entanglement.loadClass(mainClassPath)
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