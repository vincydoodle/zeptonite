package dev.vincydoodle.zeptonite

import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream


object ZptGlobals {

    // Logging
    @JvmStatic val zptout: PrintStream = PrintStream(FileOutputStream(FileDescriptor.out))
    @JvmStatic fun PrintStream.put(msg: String) = if (System.getProperty("zeptonite.color") == "true" || System.console() != null) println("\u001B[96m[Zeptonite(INFO)]: $msg\u001B[0m") else println("[Zeptonite(INFO)]: $msg")
    @JvmStatic fun PrintStream.putDebug(msg: String) = if (System.getProperty("zeptonite.color") == "true" || System.console() != null) println("\u001B[36m[Zeptonite(DEBUG)]: $msg\u001B[0m") else println("[Zeptonite(DEBUG)]: $msg")
    @JvmStatic fun PrintStream.putError(msg: String) = if (System.getProperty("zeptonite.color") == "true" || System.console() != null) println("\u001B[1;91m[Zeptonite(ERROR)]: $msg\u001B[0m") else println("[Zeptonite(ERROR)]: $msg")
    @JvmStatic fun PrintStream.injectInfo(thing: String) = zptout.put("Injecting $thing")
    @JvmStatic fun PrintStream.findClassError(notFoundClass: String) = zptout.putError("Could not find class $notFoundClass")

    // Global Values and Variables
    const val VERSION: String = "0.1a"
    // 0 for vanilla Minecraft, 1 for Fabric, 2 for NeoForge
    @JvmStatic var withFabric: Boolean = false
}