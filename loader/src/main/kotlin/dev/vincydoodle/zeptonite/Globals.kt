package dev.vincydoodle.zeptonite

import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import java.net.URLClassLoader


object ZptGlobals {

    // Logging
    @JvmStatic val zptout: PrintStream = PrintStream(FileOutputStream(FileDescriptor.out))
    @JvmStatic val coloredText: Boolean = System.getProperty("zeptonite.color") == "true" || System.console() != null
    @JvmStatic fun PrintStream.put(msg: String) = if (coloredText) println("\u001B[96m[Zeptonite(INFO)]: $msg\u001B[0m") else println("[Zeptonite(INFO)]: $msg")
    @JvmStatic fun PrintStream.putDebug(msg: String) = if (coloredText) println("\u001B[36m[Zeptonite(DEBUG)]: $msg\u001B[0m") else println("[Zeptonite(DEBUG)]: $msg")
    @JvmStatic fun PrintStream.putWarn(msg: String) = if (coloredText) println("\u001b[33m[Zeptonite(WARN)]: $msg\u001B[0m") else println("[Zeptonite(WARN)]: $msg")
    @JvmStatic fun PrintStream.putError(msg: String) = if (coloredText) println("\u001B[1;91m[Zeptonite(ERROR)]: $msg\u001B[0m") else println("[Zeptonite(ERROR)]: $msg")
    @JvmStatic fun PrintStream.injectInfo(thing: String) = zptout.putDebug("Injecting $thing")
    @JvmStatic fun PrintStream.findClassError(notFoundClass: String) = zptout.putError("Could not find class $notFoundClass")

    // Global Values and Variables
    const val VERSION: String = "0.1a"
    @JvmStatic lateinit var entanglementEngine: EntanglementEngine
    @JvmStatic val blockPropertiesMap: MutableMap<String, String> = mutableMapOf()
    @JvmStatic val blockClassesMap: MutableMap<String, String> = mutableMapOf()
    @JvmStatic var withFabric: Boolean = false // 0 for vanilla Minecraft, 1 for Fabric, 2 for NeoForge
    @JvmStatic val modFiles: MutableList<File> = mutableListOf()
    @JvmStatic val modMetadatas: MutableList<ModDetection.ModMetadata> = mutableListOf()
}